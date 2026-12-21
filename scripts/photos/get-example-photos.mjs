// Downloads the example photos listed in example-photos.json from Wikimedia Commons and saves a
// small WebP copy of each one in frontend/public/photos. The website shows these on listings that
// have no photo of their own, always marked "Example photo", with the photographer's credit.
//
//   cd scripts/photos
//   npm install            (once: installs sharp, which resizes the photos)
//   npm run get            (downloads only the photos that are not there yet)
//
// For every photo it asks Commons for the licence and the photographer, and it refuses any photo
// that is not CC0, CC BY, CC BY-SA or public domain. The credits are written to
// frontend/src/content/example-photos.json, which the website reads.
import { existsSync } from "node:fs";
import { mkdir, readFile, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import sharp from "sharp";
import { askCommons, download } from "../lib/admin-api.mjs";

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, "../..");
const photoDir = path.join(root, "frontend/public/photos");
const creditFile = path.join(root, "frontend/src/content/example-photos.json");

/** Cards are at most about 400 px wide, so 800 px is sharp on high-density screens too. */
const CARD_WIDTH = 800;

async function main() {
  const list = JSON.parse(await readFile(path.join(here, "example-photos.json"), "utf8"));
  const credits = existsSync(creditFile) ? JSON.parse(await readFile(creditFile, "utf8")) : {};
  await mkdir(photoDir, { recursive: true });

  const missing = list.filter((photo) => !credits[photo.id] || !existsSync(path.join(photoDir, `${photo.id}.webp`)));
  console.log(`${list.length} photos in the list, ${missing.length} to download.`);

  // Commons makes ready-sized copies in fixed steps; 960 px is the step just above our card size.
  const groups = [
    { width: 960, photos: missing.filter((photo) => !photo.width) },
    { width: 1920, photos: missing.filter((photo) => photo.width) },
  ];
  let failures = 0;
  for (const group of groups) {
    if (group.photos.length === 0) continue;
    const facts = await askCommons(group.photos.map((photo) => photo.file), { width: group.width });
    for (const photo of group.photos) {
      const fact = facts.get(photo.file);
      if (!fact || fact.problem) {
        failures++;
        console.log(`  ${photo.id}: SKIPPED: "${photo.file}" ${fact?.problem ?? "was not found"}`);
        continue;
      }
      try {
        const bytes = Buffer.from(await download(fact));
        // sharp drops the camera metadata (location, device) unless asked to keep it.
        const image = sharp(bytes).rotate().resize({ width: photo.width ?? CARD_WIDTH, withoutEnlargement: true });
        const info = await image.webp({ quality: 72 }).toFile(path.join(photoDir, `${photo.id}.webp`));
        if (info.width > CARD_WIDTH) {
          await smallCopy(photo.id);
        }
        credits[photo.id] = {
          alt: photo.alt,
          author: photo.credit ?? fact.author,
          licence: fact.licence,
          source: fact.page,
          width: info.width,
          height: info.height,
        };
        console.log(`  ${photo.id}: ${fact.author}, ${fact.licence}`);
      } catch (error) {
        failures++;
        console.log(`  ${photo.id}: FAILED: ${error.message}`);
      }
      // Saved after every photo, so stopping halfway loses nothing.
      await writeFile(creditFile, JSON.stringify(sorted(credits), null, 1) + "\n");
    }
  }
  // Some photographers write a whole note in the author field; the list can give the name to show instead.
  for (const photo of list) {
    if (photo.credit && credits[photo.id]) {
      credits[photo.id].author = photo.credit;
    }
  }
  // Wide photos downloaded before small copies existed get one now, from the file we already have.
  for (const photo of list) {
    if (credits[photo.id]?.width > CARD_WIDTH && !existsSync(smallFile(photo.id))) {
      await smallCopy(photo.id);
    }
  }
  // Photos taken off the list are removed from the credits too.
  const wanted = new Set(list.map((photo) => photo.id));
  for (const id of Object.keys(credits)) if (!wanted.has(id)) delete credits[id];
  await writeFile(creditFile, JSON.stringify(sorted(credits), null, 1) + "\n");
  console.log(failures === 0 ? "Done." : `Done, but ${failures} photos are missing. Run it again later.`);
  process.exitCode = failures === 0 ? 0 : 1;
}

/**
 * Wide photos (the home page's opening photo) also get an 800 px copy, which phones load instead
 * of the full 1920 px file.
 */
function smallFile(id) {
  return path.join(photoDir, `${id}-small.webp`);
}

async function smallCopy(id) {
  await sharp(path.join(photoDir, `${id}.webp`)).resize({ width: CARD_WIDTH }).webp({ quality: 72 }).toFile(smallFile(id));
}

function sorted(object) {
  return Object.fromEntries(Object.entries(object).sort(([a], [b]) => a.localeCompare(b, "en", { numeric: true })));
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
