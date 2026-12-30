#!/usr/bin/env bash
# Moves the ads to the databases of the collection and of the reading, with everything Claude already read, so nothing is paid twice.
# To run once, on the day of the launch: after deploy-services.sh, before "deploy-services.sh --on". Nothing is deleted from the site.
#   move-data.sh           online
#   move-data.sh --local   on my PC, in the database of compose.yaml: infra/README.md says what to do before
set -euo pipefail
cd "$(dirname "$0")"

if [ "${1:-}" = "--local" ]; then
  database="${DATABASE_CONTAINER:-jobfinder-postgres-1}"
  docker exec -i -e SITE=postgresql://jobfinder@/jobfinder -e COLLECTION=postgresql://jobfinder@/jobfinder_collection \
    -e READING=postgresql://jobfinder@/jobfinder_reading "$database" bash -s < move-data-inside.sh
  exit
fi

export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
. ./run-next-to-the-database.sh

# The collection creates its tables at its first start, and at this one it syncs nothing. The reading is already on
echo "The collection prepares its tables: about a minute"
stopped=$(aws ecs run-task --cluster jobfinder --launch-type FARGATE --task-definition jobfinder-collection --network-configuration "$network" \
  --overrides '{"containerOverrides": [{"name": "collection", "environment": [{"name": "JOBFINDER_SYNC_AUTOMATIC", "value": "false"}]}]}' \
  --query 'tasks[0].taskArn' --output text)
finished "$stopped" || { echo "It did not work: read the log group /jobfinder/collection" >&2; exit 1; }

echo "Moving the data: about a minute"
run_next_to_the_database move-data move-data-inside.sh bash \
  "SITE=host=$database user=jobfinder dbname=jobfinder sslmode=require" \
  "COLLECTION=host=$database user=jobfinder_collection dbname=jobfinder_collection sslmode=require" \
  "READING=host=$database user=jobfinder_reading dbname=jobfinder_reading sslmode=require"
