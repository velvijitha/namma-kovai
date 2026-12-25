# How the site protects itself and its visitors

The tests for all of this are in `backend/src/test/java/com/nammakovai/security` and `auth`. In December 2026 the running site was also attacked by a script: password guessing, invented addresses, broken and huge requests, tricks with file names. What it found was repaired and attacked again: the second time nothing got through, and no request ended in a server error.

| Danger | What protects us | Where |
|---|---|---|
| Guessing passwords | 10 tries per account and address in 15 minutes, 100 per account in an hour, 200 per address in 15 minutes. Then the answer is `429` with `Retry-After`, even for the right password | `security/RateLimiter`, `security/Limit` |
| Finding out who has an account | Log-in answers the same, and equally slowly, for a wrong password and an unknown e-mail | `auth/AuthService` |
| Easy passwords | At least 10 characters; no digits only, no "Password@2026", no "kovai12345" | `common/validation/PasswordRules` |
| Floods of requests | 1,200 requests a minute per user or address; 50 new accounts an hour per address | `security/RequestLimitFilter` |
| Huge requests | Over 256 KB is refused unread; photos have their own limit | `common/web/BodySizeFilter` |
| Forgotten locks | Every address needs a login unless it is listed as public. A test asks the app for all its addresses and tries each one | `security/SecurityConfig`, `OpenAddressesTests` |
| A foreign script in the page | React shows texts as texts, links must start with http(s), and a Content Security Policy lets the browser run only our own files | `frontend/vite.config.ts` |
| A stolen login | The access token lives in the page's memory for 15 minutes; scripts cannot read the refresh cookie | `api/client.ts`, `auth/SessionService` |
| SQL injection | Every value goes to the database as a parameter, never as part of the SQL text | all repositories |

## The counters

The counters live in Redis, so several backends would share them. If Redis is down, each backend counts in its own memory. Redis stores only a hash of the e-mail and internet address.

## Known holes in libraries

In `frontend`, `npm audit` checks the website's libraries. In December 2026 neither they nor the backend's 123 libraries had a known one (checked with `npm audit` and [osv.dev](https://osv.dev)).

## Good to know

- Signing up does tell whether an e-mail already has an account. Avoiding that needs confirmation e-mails, which the site does not send yet.
- There is no "forgot my password" yet, for the same reason.
- When an account is disabled, its current access token still works for up to 15 minutes.
- On a server, Nginx adds HTTPS and more locks around all this: see [Put it online](DEPLOYMENT.md).
