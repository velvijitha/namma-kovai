# Put it online

For writing code, only the database and Redis run in Docker. On a server, **everything** does: one command starts the same site on any computer that has Docker. It lives in the folder `deploy`.

```
visitor ──► web (Nginx + the finished website) ──► backend (Java) ──► postgres
                                                              └────► redis
                                          backup (once a day) ──► postgres, photos
```

| Container | Its job | What it may not do |
|---|---|---|
| `web` | Hands out the website and the photos, passes `/api` on to the backend, does HTTPS | See the database or Redis, change a photo |
| `backend` | The Java program from `backend/Dockerfile` | Be reached from outside; only `web` can |
| `postgres` | All data, on a volume that survives updates | Be reached from outside, or reach the internet |
| `redis` | The cache and the counters against password guessing | The same |
| `backup` | Saves the database and new photos to `deploy/backups` every day | The same |

No program in them has root's full rights, every container has a memory limit, and all but PostgreSQL run on a disk they cannot change.

## Try it on this computer

All commands start in the project folder.

1. Create the settings file and fill in the empty lines (the file explains each one). Skip this if `deploy/.env` already exists:

   ```powershell
   Copy-Item deploy/.env.example deploy/.env
   ```

2. Pack the places, events and photos of your own database into `deploy/content`. No accounts, reviews or e-mail addresses go along. The development database must be running:

   ```powershell
   node scripts/content/export.mjs
   ```

3. Build and start. The first time takes several minutes, later about one:

   ```powershell
   cd deploy
   docker compose up -d --build --wait
   ```

4. Fill it, once:

   ```powershell
   docker compose exec backup sh site.sh fill
   docker compose restart redis
   ```

5. Open **http://localhost:8088** and check it from outside:

   ```powershell
   node check.mjs
   ```

It has its own database, so nothing you do there touches the one you develop with. `docker compose down` stops it and keeps the data. Until you do, it starts together with Docker Desktop and uses about 500 MB of memory.

## On a server

You need a Linux server with [Docker](https://docs.docker.com/engine/install/ubuntu/) (4 GB of memory is comfortable: running takes about 500 MB, building the images much more), a domain, and this project on GitHub (or copied to the server in another way).

1. At your domain provider, add an **A record** that points to the server's IPv4 address. Do not add an AAAA (IPv6) record: Docker would then show every IPv6 visitor to us under one and the same address, and they would share one limit for password tries.
2. In the server's firewall, open the ports 80 and 443 (and 22 for yourself).
3. On the server, get the project and create the settings:

   ```bash
   git clone <address of the repository> namma-kovai
   cd namma-kovai/deploy
   cp .env.example .env
   chmod 600 .env
   nano .env
   ```

   Use new passwords, not those of your laptop. Remove the `#` before `COMPOSE_FILE` and `DOMAIN`, and write your domain there.

4. From your laptop, send the places and photos (Git does not hold them):

   ```powershell
   scp -r deploy/content <user>@<server>:namma-kovai/deploy/
   ```

5. On the server, start and fill it:

   ```bash
   docker compose up -d --build --wait
   docker compose exec backup sh site.sh fill
   docker compose restart redis
   ```

   Nginx gets the HTTPS certificate by itself within a minute, and renews it long before it ends. If the site does not open, `docker compose logs web | grep acme` says why; most often the domain does not point to the server yet. Try calmly: after 5 failed tries in an hour, Let's Encrypt makes you wait.

6. Log in as the administrator, then empty `ADMIN_EMAIL` and `ADMIN_PASSWORD` in `.env` and run `docker compose up -d` again.
7. From your laptop, check it as a visitor sees it:

   ```powershell
   node deploy/check.mjs https://your-domain
   ```

## Everyday jobs

All in the folder `deploy`:

| Job | Command |
|---|---|
| Is everything healthy? | `docker compose ps` |
| Watch the logs | `docker compose logs -f web backend` |
| Update to the newest version | `git pull`, then `docker compose up -d --build --wait` |
| Did the daily backup work? (a failed one says so and tries again after an hour) | `docker compose logs --tail 5 backup` |
| Save now, before something risky | `docker compose exec backup sh site.sh backup` |
| Show the saved databases | `docker compose exec backup sh site.sh list` |
| Bring one back | `docker compose exec backup sh site.sh restore <name>`, then `docker compose restart redis backend` |
| Stop, keep the data | `docker compose down` |

- **During an update** the pages stay open, apart from a few seconds. For about half a minute, lists and logins answer "Please try again in a minute".
- **Never add `-v`** to `docker compose down`: that deletes the database and the photos.
- **Backups** are kept for 14 days (`BACKUP_KEEP_DAYS`). They contain e-mail addresses, and they are on the same disk as the site. Copy `deploy/backups` to another place now and then; on Linux it belongs to root, so use `sudo`.
- **Restoring** is all or nothing: a damaged backup changes nothing, and the present state is saved first. For a move to a new server, copy `deploy/backups` there, start the site and restore; `fill` is not needed.
- The visitor log of Nginx leaves out what people searched for, because "near me" searches contain where they are.

## What it costs

Checked on 23 December 2026. Prices change, so look again before you choose.

| What | Cost and limits |
|---|---|
| Docker, Nginx, PostgreSQL, Redis | Free on a server |
| HTTPS certificate from Let's Encrypt | Free. [Limits](https://letsencrypt.org/docs/rate-limits/): 5 certificates a week for the same name, 5 failed tries an hour. That is why the certificate is kept on a volume |
| Server, paid | For example DigitalOcean: [$12 a month for 2 GB, $24 for 4 GB](https://www.digitalocean.com/pricing/droplets) |
| Server, free | Oracle Cloud [Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm): 2 ARM processors, 12 GB of memory, 200 GB of disk. Oracle may take back a server that is hardly used for 7 days, and free ones are often sold out |
| Domain | A yearly fee that depends on the ending. The [GitHub Student Developer Pack](https://education.github.com/pack/offers) lists one `.me` domain free for a year; after that it costs the normal price |
