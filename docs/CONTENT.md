# Where the places and photos come from

The rule for everything here: **no invented facts**. No ratings, prices, opening hours or fees that nobody checked, and every place names its source. Who made the photos and the map data, and under which licence, is in [CREDITS.md](../CREDITS.md).

| Source | What it gave us | File |
|---|---|---|
| City guide research, December 2026 | 384 places and 10 events | `scripts/directory/directory.json` |
| OpenStreetMap | 689 places at first, and new ones every week | `scripts/directory/osm-places.json`, package `osm` |
| Wikipedia and Wikimedia Commons | 13 landmarks, photos of real places | `scripts/real-places/places.json` |
| Wikimedia Commons | 321 example photos | `scripts/photos/example-photos.json` |

The scripts log in as the administrator from `.env` and use the normal admin API, so every change passes the same checks and is in the change log. With `--dry-run` they only show what they would do.

While you write code, there are also nine made-up places whose names start with "Sample" (`backend/src/main/resources/db/dev-data`). They are never loaded in the tests or on a server.

## Example photos

`scripts/photos/example-photos.json` lists 321 photos from Wikimedia Commons (CC0, CC BY, CC BY-SA or public domain only): dishes, rooms, classrooms, clinics, buses, temples, and real photos of 16 Coimbatore neighbourhoods. To download them again (for example after adding one to the list):

```powershell
cd scripts/photos
npm install
npm run get
```

The script asks Commons for each photo's licence and photographer, shrinks it to 800 px wide WebP (the home page photo also gets a 1920 px copy), drops the camera metadata, and writes the credits to `frontend/src/content/example-photos.json`. It only downloads photos it does not have yet, so it is safe to run again.

## Real places and photos

`scripts/real-places/places.json` lists 13 real places in and around Coimbatore (temples, lakes, waterfalls, museums, a mall). Every fact comes from the place's Wikipedia article, which is saved as its source. Map positions come from Wikipedia or Wikidata.

`import.mjs` adds them through the normal admin API, so every photo is re-encoded and every change is in the audit log. For each photo it asks Wikimedia Commons for the licence and the photographer. It only uses photos under CC0, CC BY, CC BY-SA or public domain, and it shows the credit under every photo. Running it twice is safe. `--hide-samples` archives the made-up "Sample" places to visit.

## City directory

`scripts/directory/directory.json` holds 384 places and 10 events from the Coimbatore city guide research (snapshot 17 December 2026), including 12 non-veg restaurants found on District, Swiggy, EazyDiner and Yappe, and 13 landmarks with Commons photos. `scripts/directory/osm-places.json` adds 689 more from OpenStreetMap (© OpenStreetMap contributors, ODbL): banks, schools, hospitals, pharmacies, police stations and the like, each linked to its map entry. `import.mjs` adds them as **Needs verification**, without hours, prices, phone numbers or ratings, because the research says not to publish those unchecked. It stops before changing anything if the files name a category, area or cuisine the database does not have, or the same place twice. Running it twice is safe. `--refresh` also updates places already in the database when their name, description, website, area, address, map pin, source, veg type or cuisines changed in the file; an entry marked `"refresh": true` is always updated.

**Chains.** Each branch of a chain is its own listing with the chain's exact name, so the place page can list the other branches. KFC's 16 branches come from KFC India's own store list (read 21 December 2026) and are marked **Platform-confirmed**. Domino's, Pizza Hut, McDonald's, Subway, Starbucks, Cafe Coffee Day and Wow! Momo branches come from OpenStreetMap, which does not have every branch; their official store finders could not be read without a browser. The old one-line entries ("at several branches") became each chain's first branch, keeping their web address. Burger King stays a single entry: no branch in Coimbatore has a pin on OpenStreetMap.

**Menus.** Food pages have a *See the menu on Google* button. We do not copy menus: they belong to the restaurant and change often, and Google's terms do not allow copying its data, while the Places API has no menu items.

**Staying up to date.** The website reads everything from the API, so an event or place an admin adds (or a suggestion an admin approves) shows up at once. Open pages fetch again when you come back to the tab, and event lists every five minutes. Events leave the upcoming list by themselves the day after they end.

**Colleges, schools, restaurants and cinemas.** 35 colleges and universities, 11 schools, 31 restaurants, cafes and bars and 6 cinemas have a longer description written from their own websites (read 22 and 23 December 2026; three restaurants without a readable website use a news story, named in the text): when they started, who runs them, what they teach and the facilities they list. The website is linked, and the source line says where each fact came from. We leave out fees, admission dates, rankings, grades and results, because they change or need checking. Some sites could not be read (for example Coimbatore Medical College, the PSG medical college, Government Law College), and for others we only found directory sites that disagree with each other; those keep their short text. Cinemas have *Showtimes and tickets* links (BookMyShow, District): films, show times and prices change every day. For PVR, INOX and Cinépolis we only describe the chain, because their pages for each cinema could not be read. Most small messes and cafes have no website of their own, so they keep one line.

**Photos of a place.** `directory.json` lists them under `photos`: the place's `slug`, the file name on Commons and `alt`, what the picture shows. The first photo of a place is only added while the place has none, so a photo an admin chose stays. An entry with `"extra": true` (a library, a classroom, a sports ground) is added after it, once. `credit` replaces the photographer's name when Commons holds a whole paragraph there. Every photo was looked at before it went into the list: pictures of another place, copies from a college website or an advert, and other people's watermarks were left out.

Photos come from Wikimedia Commons, which is free but asks scripts to go slowly: when it answers 429 (too many requests), the scripts wait as long as its Retry-After header says.

## Weekly map check

The backend asks OpenStreetMap (through the free Overpass API) every Sunday at 4 am, India time, for the places it knows inside the Coimbatore box: food, banks, schools, colleges, hospitals, temples, shops, hotels, parks, stations and the like. `backend/src/main/java/com/nammakovai/osm/` does this.

- **New places** are sorted into our categories by their map tags (a college by the words in its name, a hotel by its stars, and so on) and added as **Needs verification**, with the map entry as the source. Only the name, area, address, website and cuisines are copied. Phone numbers and opening hours on the map are never copied.
- **Left out:** names that only say what the place is ("Koil", "Hardware Shop", "Main Canteen"), adverts, places it cannot sort, and anything we already list. Names are compared loosely, so "College of Arts & Science" and "College of Arts and Science", or "Merlis Hotel" and "Merlis Hotel, Coimbatore", count as one place. Another branch of a chain is added if it is more than 300 m from the branches we have. A place without a map pin counts as already listed when the name and area match.
- **Gone from the map:** places we took from the map that are no longer on it are only reported. Nobody's page disappears because of a map edit. If more than a fifth of our map places seem to be missing, the answer is treated as broken and nothing changes.
- Every addition is in the audit log, with "the system" as the person who made it. Each run is saved in the `osm_sync_runs` table.

| Endpoint | What it does | Who |
|---|---|---|
| `GET /api/v1/admin/osm-sync/runs` | The last 10 runs: counts, what was added, what is missing | Administrators |
| `POST /api/v1/admin/osm-sync/runs` | Start a run now (202), or 409 if one is running | Administrators |

Settings are under `app.osm-sync` in `application.yaml`: `cron` (`-` turns it off), `overpass-url`, `timeout`, `retry-pause` and `publish-new` (`false` adds new places as drafts for an admin to publish). Overpass is free, with fair use: one query at a time, and the job waits and tries once more when it is busy. The job only runs while the backend runs, so on a laptop it runs only when the laptop is on; on a server it is truly weekly. The first run on 22 December 2026 added 1,680 places; 58 of them were generic names or duplicates and were archived, which led to the rules above. A second run added 3 more generic names (archived, and now left out). On 23 December 2026 another 34 places that were listed twice under two spellings were archived, and 16 of the entries we kept took over the map pin. On 24 December 2026 five "hotels" turned out to be places to eat: in Tamil Nadu a "hotel" is often a restaurant, and some people tag it that way on the map. One was listed twice and was archived, four are restaurants now, and the check sorts such names correctly. The site now has 2,673 places.
