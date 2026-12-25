// Adds the real places from places.json to namma kovai, each with photos from Wikimedia Commons.
//
//   node scripts/real-places/import.mjs                 add the places that are not there yet
//   node scripts/real-places/import.mjs --dry-run       only show what is missing; change nothing
//   node scripts/real-places/import.mjs --hide-samples  also archive the made-up "Sample ..." places to visit
//
// The backend must be running. The script logs in as the admin from .env (ADMIN_EMAIL and
// ADMIN_PASSWORD) and uses the normal admin API, so every photo is re-encoded and every change
// lands in the audit log, exactly as if an admin had done it by hand.
//
// For every photo it asks Commons for the licence and the photographer, and it skips photos whose
// licence is not CC0, CC BY, CC BY-SA or public domain. Running it twice is safe: places that are
// already there are skipped.

import { readFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { allPlacesForAdmin, askCommons, call, download, logIn, uploadPhoto, why } from "../lib/admin-api.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const hideSamples = process.argv.includes("--hide-samples");
const dryRun = process.argv.includes("--dry-run");

async function addPlace(place, { token, categoryIds, photoFacts }) {
  const categoryId = categoryIds.get(place.category);
  if (!categoryId) throw new Error(`unknown category "${place.category}"`);

  // Fetch every photo first, so that a network problem does not leave a half-made place behind.
  const photos = [];
  for (const [index, wanted] of place.photos.entries()) {
    const facts = photoFacts.get(wanted.file);
    if (facts?.problem) {
      console.log(`    skipped photo "${wanted.file}": ${facts.problem}`);
      continue;
    }
    photos.push({ ...wanted, ...facts, sortOrder: index * 10, bytes: await download(facts) });
  }
  if (photos.length === 0) throw new Error("none of its photos can be used");

  const created = await call("POST", "/api/v1/admin/destinations", {
    token,
    json: {
      slug: place.slug,
      hiddenGem: place.hiddenGem,
      entryFeeNote: null,
      details: {
        categoryId,
        name: place.name,
        shortDescription: place.shortDescription,
        description: place.description,
        address: place.address ?? null,
        area: place.area ?? null,
        latitude: place.latitude,
        longitude: place.longitude,
        phone: null,
        websiteUrl: null,
        source: place.source,
        verifiedOn: null,
      },
    },
  });
  if (created.status !== 201) throw new Error(`could not be created (${why(created)})`);
  const id = created.data.id;

  for (const photo of photos) {
    try {
      await uploadPhoto(token, id, photo);
    } catch (error) {
      throw new Error(`${error.message}. The place stays a draft.`);
    }
    console.log(`    photo: ${photo.file} (${photo.author}, ${photo.licence})`);
  }

  const published = await call("POST", `/api/v1/admin/places/${id}/publish`, { token });
  if (published.status !== 200) throw new Error(`could not be published (${why(published)})`);
}

async function hideSamplePlaces(token) {
  const result = await call("GET", "/api/v1/destinations?q=sample&size=50");
  const samples = (result.data?.items ?? []).filter((place) => place.slug.startsWith("sample-"));
  for (const place of samples) {
    const archived = await call("POST", `/api/v1/admin/places/${place.id}/archive`, { token });
    console.log(archived.status === 200 ? `  archived ${place.name}` : `  could not archive ${place.name} (${why(archived)})`);
  }
  if (samples.length === 0) console.log("  no sample places to visit are showing");
}

/* ---------- main ---------- */

async function main() {
  const { places } = JSON.parse(await readFile(path.join(here, "places.json"), "utf8"));
  const token = await logIn();
  const categories = (await call("GET", "/api/v1/categories?kind=DESTINATION")).data ?? [];
  const categoryIds = new Map(categories.map((category) => [category.slug, category.id]));
  const existing = await allPlacesForAdmin(token);

  const todo = places.filter((place) => {
    const row = existing.get(place.slug);
    if (!row) return true;
    const note = row.status === "ACTIVE" ? "already there"
      : row.status === "DRAFT" ? "is a draft from an earlier run: check its photos in Swagger, then publish it"
      : "was archived: restore it in Swagger if you want it back";
    console.log(`- ${place.name}: ${note}`);
    return false;
  });

  if (dryRun) {
    for (const place of todo) console.log(`+ ${place.name}: would be added`);
    console.log(`\nDry run: ${todo.length} of ${places.length} places are not there yet. Nothing was changed.`);
    return;
  }

  const photoFacts = await askCommons(todo.flatMap((place) => place.photos.map((photo) => photo.file)));
  let added = 0;
  for (const place of todo) {
    console.log(`+ ${place.name}`);
    try {
      await addPlace(place, { token, categoryIds, photoFacts });
      added++;
    } catch (error) {
      console.log(`    NOT ADDED: ${error.message}`);
    }
  }
  console.log(`\nAdded ${added} of ${todo.length} new places (${places.length - todo.length} were there already).`);

  if (hideSamples) {
    console.log("\nHiding the made-up sample places to visit:");
    await hideSamplePlaces(token);
  }
  if (added < todo.length) process.exitCode = 1;
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
