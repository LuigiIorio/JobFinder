#!/usr/bin/env bash
# Puts this version of the three services online. The collection is off most of the time: its clock starts the last version on its own.
# For the site AWS stops the old copy only when the new one is ready.
set -euo pipefail

# Writes the new version of a service on AWS: the same settings as now, with the new image. Prints its number, or nothing if the
# service is not on AWS yet. The deleted fields are the ones AWS adds on its own
register() {
  local now
  now=$(aws ecs describe-task-definition --task-definition "$1" --query taskDefinition --output json 2> /dev/null) || return 0
  jq --arg image "$REPOSITORY:$2" '.containerDefinitions[0].image = $image
      | del(.taskDefinitionArn, .revision, .status, .requiresAttributes, .compatibilities, .registeredAt, .registeredBy, .deregisteredAt)' <<< "$now" > task.json
  aws ecs register-task-definition --cli-input-json file://task.json --query taskDefinition.taskDefinitionArn --output text
}

# Starts the new version of a service that is always on, and waits
start() {
  local service=$1 tag=$2 active new online
  active=$(aws ecs describe-services --cluster jobfinder --services "$service" --query 'length(services[?status==`ACTIVE`])' --output text)
  new=$([ "$active" = 0 ] || register "$service" "$tag")
  if [ -z "$new" ]; then
    echo "$service is not on AWS yet: the version is published, the scripts in infra start it"
    return
  fi
  aws ecs update-service --cluster jobfinder --service "$service" --task-definition "$new" --output text > /dev/null
  aws ecs wait services-stable --cluster jobfinder --services "$service"

  # If the new version does not start, AWS goes back to the old one: the job must say so
  online=$(aws ecs describe-services --cluster jobfinder --services "$service" --query 'services[0].taskDefinition' --output text)
  if [ "$online" != "$new" ]; then
    echo "::error::The new version of $service did not start. The old one is still online"
    return 1
  fi
  echo "Online: $service $tag"
}

# The site first: it understands the new messages before the others send them
start jobfinder "$GITHUB_SHA"
start jobfinder-reading "reading-$GITHUB_SHA"
collection=$(register jobfinder-collection "collection-$GITHUB_SHA")
echo "Collection: ${collection:-not on AWS yet}"
