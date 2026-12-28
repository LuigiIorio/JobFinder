#!/usr/bin/env bash
# Creates the databases of the reading and of the collection on the machine that is already on, each with a user that sees only its own.
# To run once, after save-service-passwords.sh. A second run changes nothing, except the two passwords: it sets the saved ones again.
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
cd "$(dirname "$0")"
. ./run-next-to-the-database.sh

echo "Running: about a minute"
run_next_to_the_database create-databases create-databases.sql 'PGPASSWORD=$SITE_PASSWORD psql --no-psqlrc -v ON_ERROR_STOP=1' \
  "PGHOST=$database" PGUSER=jobfinder PGDATABASE=jobfinder PGSSLMODE=require
echo "The two databases are ready"
