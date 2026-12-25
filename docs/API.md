# The API

Every address starts with `/api/v1`. While the backend runs on your computer, http://localhost:8080/swagger-ui.html shows them all with their fields and a "Try it out" button. On a server that page is switched off.

## How it answers

**Lists** come in pages. `page` starts at 0, `size` is at most 50:

```json
{ "items": [ ... ], "page": 0, "size": 12, "totalItems": 553, "totalPages": 47 }
```

**Mistakes** always look the same ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457), `application/problem+json`). `errors` is only there when fields are wrong, and `requestId` finds the request in the log:

```json
{
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are not valid.",
  "errors": [ { "field": "email", "message": "must be a valid e-mail address" } ],
  "requestId": "632dd10c-d9d1-4cd7-96eb-62d17b45cb4f"
}
```

| Status | Meaning |
|---|---|
| 400 | Something in the request is not valid |
| 401 | Log in first, or the access token has expired |
| 403 | Logged in, but not allowed |
| 404 | It does not exist, or it is not published |
| 409 | It clashes with something: a second review of the same place, or somebody else saved first |
| 413 | Too large |
| 429 | Too many requests. The `Retry-After` header says how many seconds to wait |

**`null` means "we do not know"**, for example `"averageRating": null` or `"latitude": null`. It never means zero.

## Logging in

| Request | What it does | Who |
|---|---|---|
| `POST /auth/register` | Create a citizen account and log in | Everyone |
| `POST /auth/login` | Log in | Everyone |
| `POST /auth/refresh` | Get a new access token | Anyone with a valid refresh cookie |
| `POST /auth/logout` | Log out this browser | Everyone |
| `GET`, `PATCH /users/me` | Show or edit my profile | Logged in |
| `PUT /users/me/password` | Change my password and log out other devices | Logged in |

- **Access token:** a signed JWT, valid for 15 minutes, sent as `Authorization: Bearer ...`.
- **Refresh token:** valid for 7 days, kept in an HttpOnly cookie. The database stores only its hash. Each refresh exchanges it for the next token of the same login. Sent again within 30 seconds (several tabs at once, or a page reload that cut off the answer), it gets that same next token again. Sent again later, it must have been copied: that login ends, for the browser and the thief alike, while the user's other devices stay logged in.
- **First administrator:** created at startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD` if none exists. Nobody can sign up as one.

To try protected requests in Swagger UI, log in, copy the `accessToken` and paste it under **Authorize**.

## For everyone

| Request | What it does |
|---|---|
| `GET /places` | List and search places of every kind; filters and orders are below |
| `GET /places/did-you-mean?q=anapoorna` | Correct typing mistakes in a search |
| `GET /places/filter-options?section=FOOD` | Which price levels, and how many reviewed places, a section has |
| `GET /places/{slug}` | One place with all details |
| `GET /places/{placeId}/reviews` | Its reviews, newest first |
| `GET /destinations`, `/restaurants` | Only places to visit, only places to eat |
| `GET /events`, `/events/{slug}` | Events and hackathons. `when` is `UPCOMING` or `PAST` |
| `GET /areas`, `/areas/{slug}` | The neighbourhoods |
| `GET /categories`, `/cuisines` | The kinds of places and events, and the cuisines |

### Filters of `GET /places`

All are optional and work together, for example `/places?section=FOOD&area=peelamedu&q=biryani`.

| Parameter | Values |
|---|---|
| `section` | `FOOD`, `STAYS`, `VISIT`, `SHOPPING`, `EDUCATION`, `CAREERS`, `HEALTH`, `ENTERTAINMENT`, `SPORTS`, `SERVICES`, `TRANSPORT` |
| `category`, `area`, `cuisine` | A `slug` from `/categories`, `/areas` or `/cuisines` |
| `scope` | `CITY` or `DISTRICT` (a day trip) |
| `hiddenGem` | `true` |
| `veg` | `PURE_VEG` or `VEG_AND_NON_VEG` |
| `q` | Words to search for. Every word must be found, but each may be in another field |
| `maxPrice`, `minRating` | 1 to 4, and 1 to 5 |
| `lat` + `lng` + `within` | Around a point, in kilometres |
| `sort` | `SUGGESTED` (the usual one), `NAME`, `NEWEST`, `RATING`, `NEAREST` (needs `lat` and `lng`) |

How it works inside:

- **Search:** "biryani peelamedu" finds a biryani place in Peelamedu. Dots, accents and plurals do not matter ("rs puram" finds R.S. Puram). PostgreSQL keeps a tidied copy of each name in `places.search_words`, with a trigram index, so it need not read every place. The query is in `PlaceSearch.java`; the functions it uses are in migration V7.
- **Typing mistakes:** when little is found, the website asks `/did-you-mean`. It only suggests words that places here really use, so "anapoorna" becomes "annapoorna".
- **Near me:** *Nearest to me* asks the browser for the location. It is rounded to about 100 m, sent only to our own backend, and never stored or put in the page's address. Browsers allow this only on `https` addresses and on `localhost`. Distances are straight lines.
- **Cache:** `PublicCache.java` keeps finished answers in Redis for ten minutes: lists, place pages, categories, areas, cuisines and events. Never searches, locations, or anything about one user. Every change by an admin, a review or the weekly map check clears it, so visitors see changes at once. A change made directly in the database can stay unseen for up to ten minutes; `docker exec namma-kovai-redis redis-cli DEL namma-kovai:version` clears the cache by hand. When Redis is down, the website works without it.

## For members

| Request | What it does |
|---|---|
| `POST /places/{placeId}/reviews` | Review a place, once per user |
| `PUT`, `DELETE /reviews/{id}` | Change or delete my review |
| `GET /users/me/reviews` | My reviews |
| `GET /users/me/favourites`, `/users/me/favourites/ids` | My saved places, last saved first (or only their IDs) |
| `PUT`, `DELETE /users/me/favourites/{placeId}` | Save a place or remove it |
| `GET`, `DELETE /users/me/recently-viewed` | The places I opened, last opened first; or forget them all |
| `POST /users/me/recently-viewed/{placeId}` | Remember that I opened a place |
| `GET /users/me/recommendations` | Places I may like, each with the reason |
| `GET`, `POST`, `DELETE /users/me/searches` | My last searches; remember one; forget them all |
| `POST /submissions` | Suggest a correction, a new place or an event |
| `GET /submissions/mine` | What became of my suggestions |

**Picked for you:** `RecommendationService.java` compares places by category, cuisine and area with the ones a member saved, opened or reviewed well. It starts at three such places, shows one branch per chain, and says why each place was picked.

**Last searches** are only kept for members, only when something was found, and at most 30 of them. Clearing them really deletes them.

## For administrators

Every other user gets 403 here, and every change is in the change log.

| Request | What it does |
|---|---|
| `GET /admin/overview` | What waits, totals, how complete each section is, most opened and saved places |
| `GET /admin/places`, `/admin/places/{id}` | All places, drafts and archived ones too. Filters: `q`, `status`, `section`, `verification` |
| `POST /admin/destinations`, `/admin/restaurants`, `/admin/listings` | Add a place (starts as a draft) |
| `PUT /admin/destinations/{id}`, `/admin/restaurants/{id}`, `/admin/listings/{id}` | Edit it; needs the `version` you opened |
| `POST /admin/places/{id}/publish`, `/admin/places/{id}/archive`, `/admin/places/{id}/restore` | Change who can see it |
| `PUT`, `DELETE /admin/places/{id}/opening-hours` | Set or remove opening hours |
| `GET`, `POST /admin/places/{placeId}/images` | The photos of a place; upload one |
| `PUT`, `DELETE /admin/images/{id}` | Change a photo's description and credit, or delete it |
| `POST /admin/images/{id}/cover` | Make it the first photo |
| `GET`, `POST /admin/events` | All events; add one |
| `GET`, `PUT /admin/events/{id}` | Open or edit an event |
| `POST /admin/events/{id}/publish`, `/admin/events/{id}/postpone`, `/admin/events/{id}/cancel`, `/admin/events/{id}/archive`, `/admin/events/{id}/restore` | Change its status |
| `GET /admin/reviews` | All reviews, hidden ones too |
| `POST /admin/reviews/{id}/hide`, `/admin/reviews/{id}/unhide` | Moderate a review |
| `GET /admin/submissions`, `/admin/submissions/{id}` | Suggestions from visitors |
| `POST /admin/submissions/{id}/approve`, `/admin/submissions/{id}/reject` | Answer one. Approving does not change the page by itself |
| `GET`, `POST /admin/osm-sync/runs` | The last 10 map checks; start one now (409 if one is running) |
| `GET /admin/audit-logs` | Who changed what |

- **Honest data:** a place needs a source before it can be published. Opening hours need a source and a date, otherwise the API returns `null` and the page must say "Hours not verified". Ratings come only from our own users.
- **Photos:** JPEG or PNG, at most 10 MB and 25 megapixels. Every photo needs a description, a credit and a licence. The backend redraws it in two sizes, which also removes the GPS position that phones store. Files are kept in `backend/uploads/` (not in Git).
- **Change log:** each admin change is saved together with a before and after copy, in the same transaction.
