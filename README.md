# namma kovai – Discover Coimbatore

A city guide for Coimbatore: food, stays, places to visit, shopping, education, training, healthcare, entertainment, sports, services, transport, areas and events.

**Status:** in development. The website has all 16 pages of the site map from the Coimbatore city guide research (December 2026): 11 sections, 24 areas, events, an About page and a Suggest page. Visitors can search, filter, sign up, review and suggest corrections. Favourites, caching and the admin dashboard are next.

| Part | Technology |
|---|---|
| Website | React 19, TypeScript, Vite, Tailwind CSS, React Router, TanStack Query, Axios |
| Fonts | Metropolis (the font the research chose), Inter as fallback, Anek Tamil for Tamil text. All three are free and served from our own site, so no font request goes to Google |
| Backend | Java 21, Spring Boot 4.2, Spring Data JPA, Flyway |
| Database | PostgreSQL 17 |
| Cache | Redis 8 |
| Security | Spring Security, JWT access tokens, rotating refresh tokens, BCrypt |
| Photos | Thumbnailator (shrinks and turns uploaded photos) |
| API docs | OpenAPI / Swagger UI |
| Tests | JUnit, AssertJ, Testcontainers; Vitest and Testing Library for the website |

## Run it

You need Java 21, Node.js 22 or newer, and Docker Desktop (running). Commands are for PowerShell, from the project folder.

1. Create your settings file, then open `.env` and fill in the two passwords and `JWT_SECRET` (the file explains how):

   ```powershell
   Copy-Item .env.example .env
   ```

2. Start PostgreSQL and Redis:

   ```powershell
   docker compose up -d --wait
   ```

3. Start the backend. Flyway creates the tables on the first run:

   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run
   ```

4. Start the website, in a second terminal. The first time, install its packages with `npm install`:

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

   Open **http://localhost:5173**. The website sends `/api` and `/media` requests on to the backend, so both seem to come from one address. That is why the login cookie works without any CORS setup.

5. Optional, once: add the real places, then the city directory (the backend must be running). Add `--dry-run` first to see what would change:

   ```powershell
   node scripts/real-places/import.mjs --hide-samples
   node scripts/directory/import.mjs --hide-samples
   ```

In VS Code, pressing **F5** does steps 2 and 3 together, with the debugger attached. **Terminal > Run Task...** has tasks for the website and the import.

| Address | What it shows |
|---|---|
| http://localhost:5173 | The website |
| http://localhost:8080/swagger-ui.html | Every API endpoint, with a "Try it out" button |
| http://localhost:8080/api/v1/destinations | The list of places to visit |
| http://localhost:8080/actuator/health | Whether the app, database and Redis are healthy |

## Accounts and login

| Request | What it does | Who |
|---|---|---|
| `POST /api/v1/auth/register` | Create a citizen account and log in | Everyone |
| `POST /api/v1/auth/login` | Log in | Everyone |
| `POST /api/v1/auth/refresh` | Get a new access token | Anyone with a valid refresh cookie |
| `POST /api/v1/auth/logout` | Log out this browser | Everyone |
| `GET`, `PATCH /api/v1/users/me` | Show or edit my profile | Logged in |
| `PUT /api/v1/users/me/password` | Change my password and log out other devices | Logged in |
| `/api/v1/admin/**` | Administration, see below | Administrators |

- **Access token:** a signed JWT, valid for 15 minutes, sent as `Authorization: Bearer ...`.
- **Refresh token:** valid for 7 days, kept in an HttpOnly cookie. The database stores only its hash. Each refresh exchanges it for the next token of the same login. Sent again within 30 seconds (several tabs at once, or a page reload that cut off the answer), it gets that same next token again. Sent again later, it must have been copied: that login ends, for the browser and the thief alike, while the user's other devices stay logged in.
- **First administrator:** created at startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD` if none exists. Nobody can sign up as one.

To try protected requests in Swagger UI, log in, copy the `accessToken` and paste it under **Authorize**.

## Places, photos and reviews

| Request | What it does | Who |
|---|---|---|
| `GET /api/v1/destinations?category=temples&page=0&size=12` | List destinations (`/restaurants` works the same way) | Everyone |
| `GET /api/v1/places/{slug}` | One place with all details | Everyone |
| `GET /api/v1/places/{id}/reviews` | Reviews, newest first | Everyone |
| `POST /api/v1/places/{id}/reviews` | Review a place, once per user | Logged in |
| `PUT`, `DELETE /api/v1/reviews/{id}` | Change or delete my review | Its author |
| `GET /api/v1/users/me/reviews` | My reviews | Logged in |
| `POST /api/v1/admin/destinations`, `/admin/restaurants` | Add a place (starts as a draft) | Administrators |
| `PUT /api/v1/admin/destinations/{id}`, `/admin/restaurants/{id}` | Edit a place; needs the `version` you opened | Administrators |
| `POST /api/v1/admin/places/{id}/publish`, `/archive`, `/restore` | Change who can see it | Administrators |
| `PUT`, `DELETE /api/v1/admin/places/{id}/opening-hours` | Set or remove opening hours | Administrators |
| `POST /api/v1/admin/places/{id}/images` | Upload a photo | Administrators |
| `POST /api/v1/admin/reviews/{id}/hide`, `/unhide` | Moderate a review | Administrators |
| `GET /api/v1/admin/audit-logs` | Who changed what | Administrators |

- **Honest data:** a place needs a source before it can be published. Opening hours need a source and a date, otherwise the API returns `null` and the page must say "Hours not verified". Ratings come only from our own users.
- **Photos:** JPEG or PNG, at most 10 MB and 25 megapixels. Every photo needs a description, a credit and a licence. The backend redraws it in two sizes, which also removes the GPS position that phones store. Files are kept in `backend/uploads/` (not in Git).
- **Audit log:** each admin change is saved together with a before and after copy, in the same transaction.
- **Sample places:** in development, Flyway adds nine made-up places whose names start with "Sample" (`db/dev-data/`). They are never loaded in tests or production.

## The website

The website lives in `frontend/`. The main tabs are Home, Food, Events, Visit, Stays, Movies and Areas; **More** opens all 16 pages. Each section page has its filters in a column on the left (a row of chips on a phone), kept in the address so a filtered list can be shared, a short guide, and Google Maps searches for kinds we have not listed yet. The Food page can show only **Non-veg** or only **Pure veg** places, marked with the same red triangle and green dot as Indian food packets. Banks, hospitals, transport and other practical sections are a compact list instead of big cards. Headings use Anek Tamil, so Tamil and English look alike; the only accent colour is kovai red.

- **Trust labels:** every listing says Verified, Platform-confirmed or Needs verification, or that it is closed. A listing without a map pin gets a Google Maps search instead of directions.
- **Suggestions:** logged-in visitors can suggest an edit or a new listing or event, with a link we can check. They follow it under Account > My suggestions. Editors approve or reject it through `/api/v1/admin/submissions`.
- **Helplines:** 112, 100, 101, 108, 1077, 1091, 1098, 1930 and 1950, checked on 17 Dec 2026 against coimbatore.nic.in, 112.gov.in and the Election Commission voter portal.
- **Page code on demand:** every page is its own file, downloaded the first time it is opened. This keeps the example photo list (84 KB) out of the first download.

- **Login:** the access token is kept only in memory, never in `localStorage`, so a script injected into the page cannot steal it. After a reload, the HttpOnly refresh cookie gets a new one. When a token expires, the next request gets a new one and is retried once. Several failing requests share one refresh, so the page asks the server only once.
- **Honest pages:** a place with no reviews says "New" instead of a made-up rating. Opening hours appear only after an admin has checked them; otherwise the page says "Hours not verified. Check before visiting." Every place shows its source.
- **Pictures:** a place without a photo of its own shows an **example photo** of the same kind of thing: a plate of biryani for a biryani house, a dentist's chair for a dental clinic. The card says "Example photo", and the place page says "We have no photo of … yet" and credits the photographer. `src/content/pictures.ts` picks the photo from the place's name, cuisines and category; a pure veg place never gets meat, and a place whose menu we do not know gets meat only if its name says so ("… Biryani"). Neighbouring cards get different photos. Every photo is listed on the **Photo credits** page (`/credits`).

### Example photos

`scripts/photos/example-photos.json` lists 321 photos from Wikimedia Commons (CC0, CC BY, CC BY-SA or public domain only): dishes, rooms, classrooms, clinics, buses, temples, and real photos of 16 Coimbatore neighbourhoods. To download them again (for example after adding one to the list):

```powershell
cd scripts/photos
npm install
npm run get
```

The script asks Commons for each photo's licence and photographer, shrinks it to 800 px wide WebP (the home page photo also gets a 1920 px copy), drops the camera metadata, and writes the credits to `frontend/src/content/example-photos.json`. It only downloads photos it does not have yet, so it is safe to run again.

### Real places and photos

`scripts/real-places/places.json` lists 13 real places in and around Coimbatore (temples, lakes, waterfalls, museums, a mall). Every fact comes from the place's Wikipedia article, which is saved as its source. Map positions come from Wikipedia or Wikidata.

`import.mjs` adds them through the normal admin API, so every photo is re-encoded and every change is in the audit log. For each photo it asks Wikimedia Commons for the licence and the photographer. It only uses photos under CC0, CC BY, CC BY-SA or public domain, and it shows the credit under every photo. Running it twice is safe. `--hide-samples` archives the made-up "Sample" places to visit.

### City directory

`scripts/directory/directory.json` holds 374 places and 10 events from the Coimbatore city guide research (snapshot 17 December 2026), including 12 non-veg restaurants found on District, Swiggy, EazyDiner and Yappe, and 13 landmarks with Commons photos. `scripts/directory/osm-places.json` adds 677 more from OpenStreetMap (© OpenStreetMap contributors, ODbL): banks, schools, hospitals, pharmacies, police stations and the like, each linked to its map entry. `import.mjs` adds them as **Needs verification**, without hours, prices, phone numbers or ratings, because the research says not to publish those unchecked. It stops before changing anything if the files name a category, area or cuisine the database does not have, or the same place twice. Running it twice is safe. `--refresh` also updates places already in the database when their description, area, veg type or cuisines changed in the file.

Photos come from Wikimedia Commons, which is free but asks scripts to go slowly: when it answers 429 (too many requests), the scripts wait as long as its Retry-After header says.

## Test it

Docker Desktop must be running. The tests use their own throwaway containers, never your development database.

```powershell
cd backend
.\mvnw.cmd test
```

The website tests run in a few seconds, without the backend:

```powershell
cd frontend
npm test
```

## Documentation

- [Database design and ER diagrams](docs/database/ER_DIAGRAM.md)
