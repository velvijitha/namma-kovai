# namma kovai

**A guide to Coimbatore:** where to eat, what to see, where to study, and what is on this week. *Namma Kovai* is Tamil for "our Coimbatore".

![The home page: "Where to today, Kovai?" next to the city seen from Marudhamalai](docs/images/home.jpg)

It lists 2,673 real places in 11 sections and 24 neighbourhoods, from Kongu messes to engineering colleges and bus stands. You can search, filter, sign up, save places, write reviews and suggest corrections. Administrators run everything from their own pages.

What makes it different from most city guides: **it says what it does not know.** No invented ratings, no guessed opening hours. Every place names its source and shows whether anybody has checked it.

| | |
|---|---|
| ![Food, only non-veg places](docs/images/food.jpg) | ![Colleges and schools](docs/images/education.jpg) |
| Food, filtered to non-veg places | Colleges & Schools |
| ![Search results](docs/images/search.jpg) | ![The administrators' overview](docs/images/admin.jpg) |
| "biryani peelamedu": each word may be in another field | The administrators' overview |

![Three pages on a phone](docs/images/phone.jpg)

## What is worth a look in the code

- **Search in plain PostgreSQL**: forgives dots, accents, plurals and typing mistakes, sorts by distance. [`PlaceSearch.java`](backend/src/main/java/com/nammakovai/place/PlaceSearch.java)
- **Logins that notice a stolen cookie**, without logging out people who just have two tabs open. [`SessionService.java`](backend/src/main/java/com/nammakovai/auth/SessionService.java)
- **A cache that never needs cleaning** and may fail without anybody noticing. [`PublicCache.java`](backend/src/main/java/com/nammakovai/common/cache/PublicCache.java)
- **Rules the database enforces itself**: no "verified" without a source, no edits in the change log. [`V1__init_schema.sql`](backend/src/main/resources/db/migration/V1__init_schema.sql)
- **It keeps itself up to date**: every Sunday it asks OpenStreetMap what is new and sorts it in. [`osm/`](backend/src/main/java/com/nammakovai/osm)
- **A test that tries every address** of the API without a login, so no lock is forgotten. [`OpenAddressesTests.java`](backend/src/test/java/com/nammakovai/security/OpenAddressesTests.java)

[How it is built](docs/ARCHITECTURE.md) explains the parts and the reasons.

## Built with

| Part | Technology |
|---|---|
| Website | React 19, TypeScript, Vite, Tailwind CSS, React Router, TanStack Query, Axios |
| Backend | Java 21, Spring Boot 4.2, Spring Security, Spring Data JPA, Flyway |
| Data | PostgreSQL 17; Redis 8 for the cache and the login limits |
| On a server | Docker Compose, Nginx (also gets and renews the HTTPS certificate) |
| Tests | JUnit, AssertJ, Testcontainers; Vitest and Testing Library |

## Run it

You need [Docker Desktop](https://www.docker.com/products/docker-desktop/) (running), Java 21 and Node.js 22 or newer. Commands are for PowerShell, from the project folder.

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

4. Start the website, in a second terminal:

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

   Open **http://localhost:5173**. So far it shows nine made-up places whose names start with "Sample".

5. Add the real places, once, in a third terminal. The backend must be running. The first script also downloads photos, slowly, because Wikimedia Commons asks for that:

   ```powershell
   node scripts/real-places/import.mjs --hide-samples
   node scripts/directory/import.mjs --hide-samples
   ```

   This adds about 1,080 places. The rest arrives with the weekly map check; to start it now, log in as the administrator and open **Admin > Map check**.

In VS Code, pressing **F5** does steps 2 and 3 together, with the debugger attached. **Terminal > Run Task...** has tasks for the website, the tests and the import.

| Address | What it shows |
|---|---|
| http://localhost:5173 | The website |
| http://localhost:5173/admin | The administrators' pages, with the account from `.env` |
| http://localhost:8080/swagger-ui.html | Every API address, with a "Try it out" button |
| http://localhost:8080/actuator/health | Whether the app, database and Redis are healthy |

## Test it

Docker Desktop must be running. The backend tests use their own throwaway containers, never your development database:

```powershell
cd backend
.\mvnw.cmd test
```

The website tests take about half a minute and need no backend:

```powershell
cd frontend
npm test
```

All 253 backend tests and 109 website tests pass, on Windows and on Linux. They run about 96% of the backend's lines and 78% of the website's. To see which lines no test runs:

| In | Command | Then open |
|---|---|---|
| `backend` | `.\mvnw.cmd -Pcoverage test` | `target/site/jacoco/index.html` |
| `frontend` | `npm run coverage` | `coverage/index.html` |

On GitHub, [`tests.yml`](.github/workflows/tests.yml) runs all tests after every push and starts the whole site once in Docker.

## Read more

| Document | What it answers |
|---|---|
| [How it is built](docs/ARCHITECTURE.md) | Which parts are there, how do they work together, and why like this? |
| [The database](docs/database/ER_DIAGRAM.md) | Which tables are there, with diagrams |
| [The API](docs/API.md) | Which addresses are there, who may use them, what do they answer? |
| [The website](docs/WEBSITE.md) | What can each page do, and how does it behave? |
| [Security](docs/SECURITY_DESIGN.md) | What could go wrong, and what stops it? |
| [Where the content comes from](docs/CONTENT.md) | Places, photos, chains and the weekly map check |
| [Put it online](docs/DEPLOYMENT.md) | The same site on a server, with HTTPS and backups |

It is not on a public server yet.

## Licence and credits

The code is under the [MIT licence](LICENSE): use it, change it, share it, and keep the copyright notice in it. It does not cover the work of others:

Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), ODbL. Photos from Wikimedia Commons, each with its photographer and licence. Details are in [CREDITS.md](CREDITS.md).
