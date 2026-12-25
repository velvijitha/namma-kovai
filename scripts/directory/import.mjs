// Adds the city directory: restaurants, hotels, places to visit, shops, colleges and schools,
// hospitals, banks, police stations, bus stands and events. It reads two files:
//
//   directory.json    our own research (December 2026)
//   osm-places.json   places picked from OpenStreetMap, under OpenStreetMap's own licence (ODbL)
//
//   node scripts/directory/import.mjs                 add what is missing, update the older places
//   node scripts/directory/import.mjs --refresh       also copy the text, area, cuisines and veg mark
//                                                     from the files onto places already on the site
//                                                     (this replaces what an admin typed there)
//   node scripts/directory/import.mjs --dry-run       only check the file against the backend; change nothing
//   node scripts/directory/import.mjs --hide-samples  also archive every made-up "Sample ..." place
//
// An entry with "refresh": true is always brought in line with the file, even without --refresh.
// That is how the old one-line entries of chains (for example "KFC, at several branches") became
// their first real branch without changing their web address.
//
// The backend must be running (see the README). Like scripts/real-places/import.mjs it logs in as
// the admin from .env and uses the normal admin API, so the backend validates everything and every
// change lands in the audit log.
//
// Every entry is published with the label "Needs verification": the research found the name, the
// kind of place and the area, nothing more. The exception is an entry with "verification":
// "PLATFORM_CONFIRMED", such as the KFC branches, which come from the brand's own store list. Running the script twice is safe: entries whose web
// address (slug) already exists are left alone.

import { readFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
  allForAdmin, allPlacesForAdmin, askCommons, call, download, logIn, uploadPhoto, why,
} from "../lib/admin-api.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const dryRun = process.argv.includes("--dry-run");
const hideSamples = process.argv.includes("--hide-samples");
const refresh = process.argv.includes("--refresh");
const FILES = ["directory.json", "osm-places.json"];
const ENDPOINT = { DESTINATION: "destinations", RESTAURANT: "restaurants", LISTING: "listings" };

/** Ids for the slugs in the file. A missing one is a mistake in the file, so it stops the script. */
async function lookups() {
  const get = async (url) => {
    const result = await call("GET", url);
    if (result.status !== 200) throw new Error(`Cannot read ${url} (${why(result)}).`);
    return result.data;
  };
  const categories = new Map((await get("/api/v1/categories")).map((c) => [`${c.kind}:${c.slug}`, c.id]));
  const cuisines = new Map((await get("/api/v1/cuisines")).map((c) => [c.slug, c.id]));
  const areas = new Map((await get("/api/v1/areas")).map((a) => [a.slug, a.id]));
  return { categories, cuisines, areas };
}

function checkFile(file, ids) {
  const problems = [];
  const need = (map, key, what) => {
    if (key != null && !map.has(key)) problems.push(`${what} "${key}" does not exist`);
  };
  for (const place of file.places) {
    need(ids.categories, `${place.kind}:${place.category}`, `${place.name}: category`);
    need(ids.areas, place.areaSlug, `${place.name}: area`);
    for (const cuisine of place.cuisines ?? []) need(ids.cuisines, cuisine, `${place.name}: cuisine`);
  }
  for (const update of file.updates) {
    if (update.category) need(ids.categories, `DESTINATION:${update.category}`, `${update.slug}: category`);
    need(ids.areas, update.areaSlug, `${update.slug}: area`);
  }
  for (const event of file.events) need(ids.categories, `EVENT:${event.category}`, `${event.title}: category`);
  return problems;
}

function placeRequest(place, ids) {
  const details = {
    categoryId: ids.categories.get(`${place.kind}:${place.category}`),
    name: place.name,
    shortDescription: place.shortDescription,
    description: place.description,
    address: place.address ?? null,
    area: place.area,
    areaId: place.areaSlug ? ids.areas.get(place.areaSlug) : null,
    latitude: place.latitude ?? null,
    longitude: place.longitude ?? null,
    scope: place.scope,
    websiteUrl: place.websiteUrl ?? null,
    source: place.source,
    verification: place.verification ?? "NEEDS_VERIFICATION",
    verifiedOn: place.verifiedOn ?? null,
  };
  const request = { slug: place.slug, details };
  if (place.kind === "DESTINATION") Object.assign(request, { hiddenGem: place.hiddenGem ?? false, entryFeeNote: null });
  if (place.kind === "RESTAURANT") {
    Object.assign(request, {
      priceLevel: null,
      vegType: place.vegType,
      cuisineIds: (place.cuisines ?? []).map((slug) => ids.cuisines.get(slug)),
    });
  }
  return request;
}

async function addPlace(place, { token, ids, photoFacts }) {
  let photo = null;
  if (place.photo) {
    const facts = photoFacts.get(place.photo.file);
    if (facts?.problem) {
      console.log(`    no photo: "${place.photo.file}" ${facts.problem}`);
    } else {
      photo = { ...place.photo, ...facts, bytes: await download(facts) };
    }
  }
  const created = await call("POST", `/api/v1/admin/${ENDPOINT[place.kind]}`, { token, json: placeRequest(place, ids) });
  if (created.status !== 201) throw new Error(`could not be created (${why(created)})`);
  const id = created.data.id;
  if (photo) {
    await uploadPhoto(token, id, photo);
    console.log(`    photo: ${photo.file} (${photo.author}, ${photo.licence})`);
  }
  const published = await call("POST", `/api/v1/admin/places/${id}/publish`, { token });
  if (published.status !== 200) throw new Error(`was saved as a draft but not published (${why(published)})`);
}

/** Brings a place that is already on the site back in line with the file. Unchanged places are not touched. */
async function refreshPlace(place, row, { token, ids }) {
  const answer = await call("GET", `/api/v1/admin/places/${row.id}`, { token });
  if (answer.status !== 200) throw new Error(`cannot be read (${why(answer)})`);
  const current = answer.data;
  const wanted = placeRequest(place, ids);
  const details = {
    ...current.details,
    name: wanted.details.name,
    shortDescription: wanted.details.shortDescription,
    description: wanted.details.description ?? current.details.description,
    websiteUrl: wanted.details.websiteUrl ?? current.details.websiteUrl,
    area: wanted.details.area,
    areaId: wanted.details.areaId,
    address: wanted.details.address ?? current.details.address,
    latitude: wanted.details.latitude ?? current.details.latitude,
    longitude: wanted.details.longitude ?? current.details.longitude,
    source: wanted.details.source,
    verification: wanted.details.verification,
    verifiedOn: wanted.details.verifiedOn ?? current.details.verifiedOn,
  };
  const request = { slug: current.slug, details, version: current.version };
  let changed = JSON.stringify(details) !== JSON.stringify(current.details);
  if (place.kind === "DESTINATION") {
    Object.assign(request, { hiddenGem: current.destination.hiddenGem, entryFeeNote: current.destination.entryFeeNote });
  }
  if (place.kind === "RESTAURANT") {
    const cuisineIds = [...wanted.cuisineIds].sort((a, b) => a - b);
    const before = (current.restaurant.cuisines ?? []).map((cuisine) => cuisine.id).sort((a, b) => a - b);
    changed ||= current.restaurant.vegType !== wanted.vegType || cuisineIds.join() !== before.join();
    Object.assign(request, { priceLevel: current.restaurant.priceLevel, vegType: wanted.vegType, cuisineIds });
  }
  if (!changed) return false;
  const saved = await call("PUT", `/api/v1/admin/${ENDPOINT[place.kind]}/${row.id}`, { token, json: request });
  if (saved.status !== 200) throw new Error(`could not be saved (${why(saved)})`);
  return true;
}

/** "https://commons.wikimedia.org/wiki/File:Lisieux_Gate.jpg" -> "Lisieux Gate.jpg" */
function commonsFileOf(sourceUrl) {
  const name = decodeURIComponent((sourceUrl ?? "").split("/File:")[1] ?? "");
  return name.replaceAll("_", " ");
}

/**
 * Which photos of the file are still to be added. The first photo of a place goes in only while the
 * place has none (or only our extra ones, when the first could not be downloaded last time), so a
 * photo an admin chose is never pushed aside. An entry with "extra": true (a library, a classroom,
 * a sports ground) is added after the others, once.
 */
async function photosToAdd(entries) {
  const wanted = [];
  const pages = new Map();
  for (const entry of entries) {
    if (!pages.has(entry.slug)) pages.set(entry.slug, await call("GET", `/api/v1/places/${entry.slug}`));
    const page = pages.get(entry.slug);
    if (page.status !== 200) continue;
    const shown = page.data.images.map((image) => commonsFileOf(image.sourceUrl));
    const ofPlace = entries.filter((other) => other.slug === entry.slug);
    if (!entry.extra) {
      const extras = ofPlace.filter((other) => other.extra).map((other) => other.file);
      if (shown.every((file) => extras.includes(file))) wanted.push(entry);
    } else if (!shown.includes(entry.file)) {
      wanted.push({ ...entry, sortOrder: 10 + ofPlace.indexOf(entry) });
    }
  }
  return wanted;
}

/** Downloads one photo from Commons and adds it to its place. */
async function addPhoto(entry, { token, existing, photoFacts }) {
  const row = existing.get(entry.slug);
  if (!row) return "not on the site";
  const facts = photoFacts.get(entry.file);
  if (!facts || facts.problem) return `no photo: "${entry.file}" ${facts?.problem ?? "was not found"}`;
  // Some photographers fill the author field with a whole paragraph: "credit" then holds just the name.
  await uploadPhoto(token, row.id, { ...entry, ...facts, author: entry.credit ?? facts.author, bytes: await download(facts) });
  return `${entry.extra ? "extra photo" : "photo"} added (${entry.credit ?? facts.author}, ${facts.licence})`;
}

/** Moves an older place to its new category, scope or area page. Unchanged places are not touched. */
async function updatePlace(update, { token, ids, existing }) {
  const row = existing.get(update.slug);
  if (!row) return "not on the site (run scripts/real-places/import.mjs first)";
  const current = await call("GET", `/api/v1/admin/places/${row.id}`, { token });
  if (current.status !== 200) throw new Error(`cannot be read (${why(current)})`);
  const place = current.data;
  if (place.type !== "DESTINATION") throw new Error(`is a ${place.type}, expected a destination`);
  const details = { ...place.details };
  if (update.category) details.categoryId = ids.categories.get(`DESTINATION:${update.category}`);
  if (update.scope) details.scope = update.scope;
  if (update.areaSlug) details.areaId = ids.areas.get(update.areaSlug);
  if (JSON.stringify(details) === JSON.stringify(place.details)) return "already up to date";
  const saved = await call("PUT", `/api/v1/admin/destinations/${row.id}`, {
    token,
    json: {
      slug: place.slug, details, hiddenGem: place.destination.hiddenGem,
      entryFeeNote: place.destination.entryFeeNote, version: place.version,
    },
  });
  if (saved.status !== 200) throw new Error(`could not be saved (${why(saved)})`);
  return "updated";
}

function eventRequest(event, { ids, existingPlaces }) {
  const venue = event.venueSlug ? existingPlaces.get(event.venueSlug) : null;
  return {
    categoryId: ids.categories.get(`EVENT:${event.category}`),
    title: event.title,
    summary: event.summary,
    description: event.description,
    venuePlaceId: venue?.status === "ACTIVE" ? venue.id : null,
    startDate: event.startDate,
    endDate: event.endDate,
    dateNote: event.dateNote ?? null,
    sourceUrl: event.sourceUrl,
    verification: "NEEDS_VERIFICATION",
  };
}

async function hideSamplePlaces(token, existing) {
  const samples = [...existing.values()].filter((row) => row.slug.startsWith("sample-") && row.status === "ACTIVE");
  for (const place of samples) {
    const archived = await call("POST", `/api/v1/admin/places/${place.id}/archive`, { token });
    console.log(archived.status === 200 ? `  archived ${place.name}` : `  could not archive ${place.name} (${why(archived)})`);
  }
  if (samples.length === 0) console.log("  no sample places are showing");
}

/** Both files as one list. A slug that is in both is a mistake, so it stops the script. */
async function readFiles() {
  const all = { places: [], updates: [], photos: [], events: [] };
  for (const name of FILES) {
    const file = JSON.parse(await readFile(path.join(here, name), "utf8"));
    for (const key of Object.keys(all)) all[key].push(...(file[key] ?? []));
  }
  const twice = all.places.map((place) => place.slug).filter((slug, index, slugs) => slugs.indexOf(slug) !== index);
  if (twice.length > 0) throw new Error(`These slugs are used twice: ${twice.join(", ")}`);
  return all;
}

async function main() {
  const file = await readFiles();
  const token = await logIn();
  const ids = await lookups();
  const problems = checkFile(file, ids);
  if (problems.length > 0) {
    throw new Error(`the files do not match the database:\n  ${problems.join("\n  ")}`);
  }
  let existing = await allPlacesForAdmin(token);
  const todo = file.places.filter((place) => !existing.has(place.slug));
  console.log(`${file.places.length} places in the files, ${todo.length} not on the site yet, `
    + `${file.events.length} events, ${file.updates.length} older places to check.`);
  if (dryRun) {
    console.log("Dry run: the files match the database. Nothing was changed.");
    return;
  }

  let failures = 0;
  const photoFacts = await askCommons(todo.filter((place) => place.photo).map((place) => place.photo.file));
  for (const [index, place] of todo.entries()) {
    console.log(`+ [${index + 1}/${todo.length}] ${place.name}`);
    try {
      await addPlace(place, { token, ids, photoFacts });
    } catch (error) {
      failures++;
      console.log(`    NOT ADDED: ${error.message}`);
    }
  }

  const stale = file.places.filter((entry) => existing.has(entry.slug) && (refresh || entry.refresh));
  if (stale.length > 0) {
    console.log("\nRefreshing places that were already on the site:");
    let changed = 0;
    for (const place of stale) {
      try {
        if (await refreshPlace(place, existing.get(place.slug), { token, ids })) changed++;
      } catch (error) {
        failures++;
        console.log(`  ${place.slug}: NOT UPDATED: ${error.message}`);
      }
    }
    console.log(`  ${changed} changed`);
  }

  existing = await allPlacesForAdmin(token);
  console.log("\nPhotos:");
  const missing = await photosToAdd(file.photos);
  const missingFacts = await askCommons(missing.map((entry) => entry.file));
  for (const entry of missing) {
    try {
      console.log(`  ${entry.slug}: ${await addPhoto(entry, { token, existing, photoFacts: missingFacts })}`);
    } catch (error) {
      failures++;
      console.log(`  ${entry.slug}: NO PHOTO: ${error.message}`);
    }
  }
  if (missing.length === 0) console.log("  nothing to add");

  console.log("\nOlder places:");
  for (const update of file.updates) {
    try {
      console.log(`  ${update.slug}: ${await updatePlace(update, { token, ids, existing })}`);
    } catch (error) {
      failures++;
      console.log(`  ${update.slug}: NOT UPDATED: ${error.message}`);
    }
  }

  console.log("\nEvents:");
  const events = await allForAdmin(token, "/api/v1/admin/events", (row) => row.event.title);
  for (const event of file.events) {
    if (events.has(event.title)) {
      console.log(`- ${event.title}: already there`);
      continue;
    }
    const created = await call("POST", "/api/v1/admin/events", {
      token, json: eventRequest(event, { ids, existingPlaces: existing }),
    });
    const published = created.status === 201
      ? await call("POST", `/api/v1/admin/events/${created.data.id}/publish`, { token }) : created;
    if (published.status === 200) {
      console.log(`+ ${event.title}`);
    } else {
      failures++;
      console.log(`  ${event.title}: NOT ADDED (${why(published)})`);
    }
  }

  if (hideSamples) {
    console.log("\nHiding the made-up sample places:");
    await hideSamplePlaces(token, existing);
  }
  console.log(failures === 0 ? "\nDone." : `\nDone, with ${failures} problems (see NOT ADDED / NOT UPDATED above).`);
  if (failures > 0) process.exitCode = 1;
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
