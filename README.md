# Namma Kovai – Discover Coimbatore

A city-discovery platform for Coimbatore: places to visit, food, events and hackathons.

**Status:** in development. Accounts, places, restaurants, photos, reviews and the admin audit log are done in the backend; events and favourites are next.

| Part | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Spring Data JPA, Flyway |
| Database | PostgreSQL 17 |
| Cache | Redis 8 |
| Security | Spring Security, JWT access tokens, rotating refresh tokens, BCrypt |
| Photos | Thumbnailator (shrinks and turns uploaded photos) |
| API docs | OpenAPI / Swagger UI |
| Tests | JUnit, AssertJ, Testcontainers |

## Run it

You need Java 21 and Docker Desktop (running). Commands are for PowerShell, from the project folder.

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

In VS Code, pressing **F5** does steps 2 and 3 together, with the debugger attached.

| Address | What it shows |
|---|---|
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
- **Refresh token:** valid for 7 days, works once, kept in an HttpOnly cookie. The database stores only its hash. If a used token shows up again later, all sessions of that user end.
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

## Test it

Docker Desktop must be running. The tests use their own throwaway containers, never your development database.

```powershell
cd backend
.\mvnw.cmd test
```

## Documentation

- [Database design and ER diagrams](docs/database/ER_DIAGRAM.md)
