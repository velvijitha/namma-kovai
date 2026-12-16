# Namma Kovai – Discover Coimbatore

A city-discovery platform for Coimbatore: places to visit, food, events and hackathons.

**Status:** in development. The backend foundation and user accounts are done; places and restaurants are next.

| Part | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Spring Data JPA, Flyway |
| Database | PostgreSQL 17 |
| Cache | Redis 8 |
| Security | Spring Security, JWT access tokens, rotating refresh tokens, BCrypt |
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
| http://localhost:8080/api/v1/categories | The first real endpoint |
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
| `/api/v1/admin/**` | Administration (from Phase 5 on) | Administrators |

- **Access token:** a signed JWT, valid for 15 minutes, sent as `Authorization: Bearer ...`.
- **Refresh token:** valid for 7 days, works once, kept in an HttpOnly cookie. The database stores only its hash. If a used token shows up again later, all sessions of that user end.
- **First administrator:** created at startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD` if none exists. Nobody can sign up as one.

To try protected requests in Swagger UI, log in, copy the `accessToken` and paste it under **Authorize**.

## Test it

Docker Desktop must be running. The tests use their own throwaway containers, never your development database.

```powershell
cd backend
.\mvnw.cmd test
```

## Documentation

- [Database design and ER diagrams](docs/database/ER_DIAGRAM.md)
