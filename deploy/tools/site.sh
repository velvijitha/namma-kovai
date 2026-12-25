#!/bin/sh
# Backups, and the first filling of the site. Runs inside the container "backup":
#   docker compose exec backup sh site.sh help
set -eu
umask 077 # backups contain e-mail addresses, so only their owner may read them

DATABASES=/backups/database
PHOTOS=/backups/photos
UPLOADS=/data/uploads

say() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*"; }
fail() { echo "$*" >&2; exit 1; }

backup() {
    mkdir -p "$DATABASES" "$PHOTOS"
    name="$(date '+%Y-%m-%d_%H%M%S').dump"
    # Under another name until it is complete, so a half-written file never looks like a backup.
    pg_dump --format=custom --file="$DATABASES/$name.part"
    pg_restore --list "$DATABASES/$name.part" > /dev/null
    mv "$DATABASES/$name.part" "$DATABASES/$name"
    # A photo never changes, so only new ones are copied.
    find "$UPLOADS" -type f -name '*.jpg' | while read -r photo; do
        [ -e "$PHOTOS/${photo##*/}" ] || { cp "$photo" "$PHOTOS/${photo##*/}.part"; mv "$PHOTOS/${photo##*/}.part" "$PHOTOS/${photo##*/}"; }
    done
    say "Saved database/$name ($(du -h "$DATABASES/$name" | cut -f1)) and $(ls "$PHOTOS" | wc -l) photo files."
}

daily() {
    while true; do
        # When the server restarts, all containers start at once: give the database two minutes.
        tries=0
        until pg_isready -q || [ "$tries" -ge 60 ]; do tries=$((tries + 1)); sleep 2; done
        # A failed backup must not end the loop: leave a line in the log and try again.
        # It runs as a program of its own, because the shell ignores errors inside an "if".
        if sh /tools/site.sh backup; then
            find "$DATABASES" -name '*.dump' -mtime "+${KEEP_DAYS:-14}" -delete
            find "$DATABASES" "$PHOTOS" -name '*.part' -mmin +60 -delete
            sleep 86400
        else
            say "THE BACKUP FAILED. The reason is in the lines above. Next try in an hour."
            sleep 3600
        fi
    done
}

put_photos() { # $1 = folder to copy from
    find "$1" -type f -name '*.jpg' | while read -r photo; do
        target="$UPLOADS/${photo##*/}"
        [ -e "$target" ] || cp "$photo" "$target"
        chmod 644 "$target"
        chown 10001 "$target" # the backend's user
    done
}

restore() {
    file="$DATABASES/${1:-}"
    [ -n "${1:-}" ] && [ -f "$file" ] || { echo "Which one? For example: sh site.sh restore <name>"; list; exit 1; }
    pg_restore --list "$file" > /dev/null || fail "This file is damaged. Nothing was changed."
    say "First a backup of how it is now, in case this was a mistake."
    backup
    # All or nothing: if one step fails, the database stays as it was.
    pg_restore --clean --if-exists --no-owner --single-transaction --exit-on-error --dbname="$PGDATABASE" "$file"
    [ ! -d "$PHOTOS" ] || put_photos "$PHOTOS"
    say "Restored $1. Now run: docker compose restart redis backend"
}

fill() {
    [ -f /content/content.sql.gz ] || fail "deploy/content is empty. Make it on your laptop: node scripts/content/export.mjs"
    places="$(psql -At -c 'SELECT count(*) FROM places')"
    [ "$places" = 0 ] || fail "This site already has $places places. Nothing was changed."
    gunzip -c /content/content.sql.gz | psql --quiet --single-transaction -v ON_ERROR_STOP=1 > /dev/null
    put_photos /content/photos
    say "Added $(psql -At -c 'SELECT count(*) FROM places') places, $(psql -At -c 'SELECT count(*) FROM events') events and $(psql -At -c 'SELECT count(*) FROM place_images') photos. Now run: docker compose restart redis"
}

list() { ls -lh "$DATABASES" 2>/dev/null | awk '/\.dump$/ {print $9, $5}'; }

case "${1:-help}" in
    daily) daily ;;
    backup) backup ;;
    restore) restore "${2:-}" ;;
    fill) fill ;;
    list) list ;;
    *) cat <<'HELP'
backup          save the database and new photos now
list            show the saved databases
restore <name>  bring one back (after saving the present state)
fill            put the places, events and photos of deploy/content into an empty site
HELP
    ;;
esac
