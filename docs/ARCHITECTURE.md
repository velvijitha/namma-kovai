# How namma kovai is built

This page explains the parts, how a request travels through them, and why things were done this way and not another. For the tables see [the database design](database/ER_DIAGRAM.md), for the addresses see [the API](API.md).

## The parts

```mermaid
flowchart LR
    visitor([Visitor's browser])
    subgraph server [One server, or your laptop]
        web["web<br/>Nginx + the finished website"]
        backend["backend<br/>Spring Boot, Java 21"]
        postgres[("PostgreSQL<br/>all data")]
        redis[("Redis<br/>cache and counters")]
        photos[/"photo folder"/]
        backup["backup<br/>once a day"]
    end
    osm([OpenStreetMap])

    visitor -->|HTTPS| web
    web -->|/api| backend
    web -->|/media| photos
    backend --> postgres
    backend --> redis
    backend --> photos
    backend -->|every Sunday| osm
    backup --> postgres
    backup --> photos
```

While you write code, Vite's development server takes the place of Nginx, and only PostgreSQL and Redis run in Docker. Both send `/api` and `/media` on to the backend, so for the browser everything comes from one address. That is why the login cookie works without any CORS setup.

It is **one backend, not many small services**. One person can understand, test and run it, and one database transaction can cover a change and its entry in the change log. The packages are cut by topic, so a part could still be split off later.

## What happens when you open "Food"

1. The browser gets `index.html` and the code of that one page. Every page is its own file, so nobody downloads the admin pages.
2. The page asks `GET /api/v1/places?section=FOOD`. TanStack Query remembers the answer, so going back shows the list at once.
3. In the backend, the request passes a chain of filters: it gets a request number, its size is checked, it is counted against the request limit, and Spring Security checks who may open the address.
4. `PlaceController` checks the parameters and asks `PlaceService`.
5. `PublicCache` looks in Redis. If the finished answer is there, that is it.
6. If not, `PlaceSearch` finds the IDs of the page in one SQL query, and a second one loads those places. The answer goes into Redis for ten minutes.

If something goes wrong, `GlobalExceptionHandler` turns it into one common error format, and the same request number is in the answer and in the log.

## The backend's packages

Everything about one topic is in one package: the address (`...Controller`), the rules (`...Service`), the database access (`...Repository`) and the JSON shapes (`dto`).

| Package | What is in it |
|---|---|
| `place` | Places of every kind, search, opening hours, photos of places |
| `event`, `area`, `category` | Events and hackathons, the 24 areas, the kinds of places |
| `review`, `submission` | Reviews and their moderation, suggestions from visitors |
| `myplaces` | Saved places, places opened last, last searches, "Picked for you" |
| `auth`, `user`, `security` | Accounts, login sessions, tokens, rate limits, who may do what |
| `admin`, `audit` | The numbers for the dashboard, the change log |
| `osm` | The weekly check of OpenStreetMap |
| `storage` | Shrinking, turning and saving photos (with the library Thumbnailator) |
| `common` | The cache, the error format, checks used everywhere |

## The website's folders

| Folder in `frontend/src` | What is in it |
|---|---|
| `pages`, `admin` | One file per page, loaded when it is opened |
| `components` | Cards, header, search box, reviews ... |
| `api` | One place that talks to the backend and renews the login |
| `auth` | Who is logged in |
| `content` | Texts and lists that belong to the website: sections, chains, example photos |

## Decisions, and why

### One table for all places

A destination, a restaurant and a hotel share most fields, and all of them have reviews, photos and opening hours. So there is one `places` table and three small tables for what differs. A review points to a place with a real foreign key, whatever kind it is. The database itself makes sure that a place never belongs to two kinds.

### Logging in without `localStorage`

Many tutorials store the login token in `localStorage`, where every script in the page can read it. Here there are two tokens:

- the **access token** lives 15 minutes and only in the memory of the open page;
- the **refresh token** lives 7 days in an HttpOnly cookie that scripts cannot read. It works once: each use exchanges it for the next one. The database only knows its hash. (Passwords are stored with BCrypt, which is slow on purpose.)

If somebody copies the refresh cookie, then sooner or later the thief and the owner send the same used token. The backend notices and ends that login for both. The hard part was honest cases that look like theft: two tabs renewing at the same moment, or a reload that cuts off the answer. So a token that was just used gets *the same* next token for 30 seconds.

### The cache never has to be cleaned

Every key in Redis contains a random version. When an admin changes something, only the version changes. Nobody asks for the old keys any more, and Redis drops them after ten minutes. This is also safe when a visitor reads in the very moment of a change. If Redis is down, everything still works, only slower.

### Search in PostgreSQL, not in another program

A search engine such as Elasticsearch would be one more program to run, feed and keep in step, for a few thousand places. PostgreSQL can do it: a generated column holds each name in a tidied form (no dots, accents or plurals), and a trigram index finds any part of a word quickly. Spelling help comes from the same extension.

### Two people edit the same place

Each place and event has a version number that goes to the admin's form and back. If someone else saved in between, the second save is refused with a message, instead of silently wiping out the first one.

### The change log cannot be edited

Each admin action is saved with a before and after copy in the same transaction as the change: both happen, or neither. Database triggers refuse to change or delete these rows, even for the application.

### Recommendations that can explain themselves

"Picked for you" compares places by category, cuisine and area with the ones a member saved, opened or reviewed well. It needs no other users, so it works on a new website too, and every pick says why it was picked. Hospitals, banks and transport are never used for it, and bars are only picked for members who liked one.

### Not knowing is an answer

A city guide is easy to fill with invented ratings and opening hours. Here the database refuses that where it can: "verified" needs a source, a date and a map pin, opening hours need a source, an event needs a link. A field that nobody has checked is `null`, and the page says "Hours not verified" instead of guessing.

## What is not there yet

- **E-mails.** So there is no "forgot my password" and no check that an e-mail address is real.
- **Several backends.** The login limits already live in Redis, so they would be shared. Photos are in a folder, though, and would need a shared storage first (`ImageStorage` is the only class that would change).
- **Checked data.** Most places come from open lists and are marked "Needs verification" until a person has checked them.
