# Namma Kovai – Discover Coimbatore

A city-discovery platform for Coimbatore: places to visit, food, events and hackathons.

**Status:** in development. The backend foundation is done; accounts and login are next.

| Part | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Spring Data JPA, Flyway |
| Database | PostgreSQL 17 |
| Cache | Redis 8 |
| API docs | OpenAPI / Swagger UI |
| Tests | JUnit, AssertJ, Testcontainers |

## Run it

You need Java 21 and Docker Desktop (running). Commands are for PowerShell, from the project folder.

1. Create your settings file, then open `.env` and set your own password:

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

## Test it

Docker Desktop must be running. The tests use their own throwaway containers, never your development database.

```powershell
cd backend
.\mvnw.cmd test
```

## Documentation

- [Database design and ER diagrams](docs/database/ER_DIAGRAM.md)
