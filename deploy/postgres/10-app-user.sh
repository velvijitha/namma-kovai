#!/bin/sh
# Runs once, when the database is created. The app gets a database of its own and a user that may
# do everything in there, but nothing else on the server. The all-powerful user "postgres" loses
# its password: after that it works only from inside this container.
set -e
psql -v ON_ERROR_STOP=1 -v password="$POSTGRES_PASSWORD" --username postgres --dbname postgres <<'SQL'
CREATE ROLE nammakovai LOGIN PASSWORD :'password';
CREATE DATABASE nammakovai OWNER nammakovai;
REVOKE ALL ON DATABASE nammakovai FROM PUBLIC;
ALTER ROLE postgres PASSWORD NULL;
SQL
