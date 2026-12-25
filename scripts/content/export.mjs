// Packs the places, events and photos of your development database into deploy/content, to fill a
// new site with them. NOT included: accounts, passwords, reviews, saved places, suggestions and
// the change log. Your development database is only read, never changed.
//
// Usage, from the project folder (Docker Desktop must be running):
//   node scripts/content/export.mjs
import { execFileSync } from "node:child_process";
import { copyFileSync, existsSync, mkdirSync, readdirSync, rmSync, statSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { gzipSync } from "node:zlib";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "../..");
const TARGET = join(ROOT, "deploy/content");
const UPLOADS = join(ROOT, "backend/uploads");
const CONTAINER = "namma-kovai-postgres";
const COPY = "namma_kovai_export";

// A new site gets these from Flyway, with the same numbers. We only check that they are the same.
const FROM_FLYWAY = ["areas", "categories", "cuisines"];
const TABLES = ["places", "destinations", "restaurants", "restaurant_cuisines", "listings", "opening_hours", "place_images", "events"];

/** Runs a command inside the database container. The password never leaves it. */
const inDatabase = (command, input) =>
  execFileSync("docker", ["exec", "-i", CONTAINER, "sh", "-c", `set -e; ${command}`], { input, maxBuffer: 1 << 28 });
const sql = (text) => inDatabase(`psql -U "$POSTGRES_USER" -d ${COPY} -At -v ON_ERROR_STOP=1`, text).toString().trim();
const dropCopy = () => inDatabase(`dropdb -U "$POSTGRES_USER" --if-exists ${COPY}`);

try {
  // Work on a copy, so nothing can happen to the real data.
  dropCopy();
  inDatabase(`createdb -U "$POSTGRES_USER" ${COPY}; pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB" | psql -q -U "$POSTGRES_USER" -d ${COPY} -v ON_ERROR_STOP=1 > /dev/null`);

  // "replica" switches the triggers off, so the dates of the last change stay as they are.
  sql(`SET session_replication_role = replica;
       UPDATE places SET created_by = NULL;
       UPDATE events SET created_by = NULL;
       SET session_replication_role = DEFAULT;
       DELETE FROM places WHERE name LIKE 'Sample %' AND status = 'ARCHIVED';`);

  // Places name their area, category and cuisine by number, so the numbers must fit on the new site.
  const check = FROM_FLYWAY.map((table) =>
    `DO $$ BEGIN IF (SELECT md5(string_agg(id || ' ' || slug, ',' ORDER BY id)) FROM ${table}) <> '${
      sql(`SELECT md5(string_agg(id || ' ' || slug, ',' ORDER BY id)) FROM ${table}`)
    }' THEN RAISE EXCEPTION 'The ${table} here differ from the ones on the laptop'; END IF; END $$;\n`).join("");

  const dump = inDatabase(`pg_dump -U "$POSTGRES_USER" --data-only --no-owner ${TABLES.map((table) => `-t ${table}`).join(" ")} ${COPY}`);
  const keys = sql("SELECT storage_key FROM place_images").split("\n").filter(Boolean);
  const files = keys.flatMap((key) => [key, key.replace(".jpg", "-small.jpg")]);
  const missing = files.filter((name) => !existsSync(join(UPLOADS, name)));
  if (missing.length) {
    throw new Error(`${missing.length} photo files are missing in backend/uploads, for example ${missing[0]}`);
  }

  mkdirSync(join(TARGET, "photos"), { recursive: true });
  writeFileSync(join(TARGET, "content.sql.gz"), gzipSync(Buffer.concat([Buffer.from(check), dump]), { level: 9 }));
  for (const old of readdirSync(join(TARGET, "photos"))) {
    if (!files.includes(old)) {
      rmSync(join(TARGET, "photos", old));
    }
  }
  files.forEach((name) => copyFileSync(join(UPLOADS, name), join(TARGET, "photos", name)));

  const size = files.reduce((sum, name) => sum + statSync(join(UPLOADS, name)).size, statSync(join(TARGET, "content.sql.gz")).size);
  console.log(`Packed ${sql("SELECT count(*) FROM places")} places, ${sql("SELECT count(*) FROM events")} events and ${keys.length} photos`
    + ` into deploy/content (${Math.round(size / 1e6)} MB).`);
} finally {
  dropCopy();
}
