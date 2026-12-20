#!/bin/sh
set -eu

for database in authdb userdb traveldb paymentdb; do
  echo "Creating database: ${database}"
  psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
    --set ON_ERROR_STOP=1 \
    --command="CREATE DATABASE \"${database}\" OWNER \"${POSTGRES_USER}\";"
done
