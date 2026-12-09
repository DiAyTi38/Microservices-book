#!/bin/sh
# Runs automatically ONLY on the very first container initialization (empty data volume).
# Creates 5 isolated logical databases and 5 dedicated service roles (Database-per-service).
set -eu

create_service_db() {
  db_name="$1"
  db_user="$2"
  db_pass="$3"

  echo "[init-dbs] Ensuring role '${db_user}' and database '${db_name}'..."
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    DO \$\$
    BEGIN
      IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = '${db_user}') THEN
        CREATE ROLE ${db_user} LOGIN PASSWORD '${db_pass}';
      END IF;
    END
    \$\$;
EOSQL

  if ! psql -tAc "SELECT 1 FROM pg_database WHERE datname='${db_name}'" --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" | grep -q 1; then
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
      -c "CREATE DATABASE \"${db_name}\" OWNER \"${db_user}\" ENCODING 'UTF8';"
  fi

  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "${db_name}" <<-EOSQL
    REVOKE ALL ON SCHEMA public FROM PUBLIC;
    GRANT ALL ON SCHEMA public TO "${db_user}";
EOSQL
}

create_service_db "$IDENTITY_DB_NAME"     "$IDENTITY_DB_USER"     "$IDENTITY_DB_PASS"
create_service_db "$CATALOG_DB_NAME"      "$CATALOG_DB_USER"      "$CATALOG_DB_PASS"
create_service_db "$BORROWING_DB_NAME"    "$BORROWING_DB_USER"    "$BORROWING_DB_PASS"
create_service_db "$FINE_DB_NAME"         "$FINE_DB_USER"         "$FINE_DB_PASS"
create_service_db "$NOTIFICATION_DB_NAME" "$NOTIFICATION_DB_USER" "$NOTIFICATION_DB_PASS"

echo "[init-dbs] All 5 Pandora Library databases initialized successfully."
