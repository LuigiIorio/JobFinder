#!/usr/bin/env bash
# Puts this version of the three services online. The collection is off most of the time: its clock starts the last version on its own.
# For the site AWS stops the old copy only when the new one is ready. Then its pages are opened (check-site.sh): if they do not work,
# the version before comes back and the other two services are not touched.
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

online() { aws ecs describe-services --cluster jobfinder --services "$1" --query 'services[?status==`ACTIVE`].taskDefinition | [0]' --output text; }

# Moves a service to a version, and waits. If the answer is no, $why says the reason: when a version does not start AWS goes back on its own
move() {
  local now
  why="AWS did not answer, or did not finish in time. Look at the service on AWS"
  aws ecs update-service --cluster jobfinder --service "$1" --task-definition "$2" --output text > /dev/null &&
    aws ecs wait services-stable --cluster jobfinder --services "$1" &&
    now=$(online "$1") || return 1
  if [ "$now" != "$2" ]; then why="it did not start, and AWS kept the other version"; return 1; fi
}

# Starts the new version of a service that is always on
start() {
  local service=$1 tag=$2 new
  new=$([ "$(online "$service")" = None ] || register "$service" "$tag")
  if [ -z "$new" ]; then
    echo "$service is not on AWS yet: the version is published, the scripts in infra start it"
    return
  fi
  if ! move "$service" "$new"; then
    echo "::error::The new version of $service is not online: $why"
    return 1
  fi
  echo "Online: $service $tag"
}

# AWS only knows if the new site starts. Here its main pages are opened: if they do not work, the version before comes back
check() { bash "$(dirname "$0")/check-site.sh" "$SITE"; }

result=0
# The site first: it understands the new messages before the others send them
before=$(online jobfinder)
# If something else had already broken the site, the version before is not the cure, and going back could throw away the correction
worked=yes
[ "$before" = None ] || check > /dev/null || worked=no
start jobfinder "$GITHUB_SHA"

if [ "$before" != None ] && ! problem=$(check); then
  if [ "$worked" = no ]; then
    echo "::error::The site does not work: $problem. It did not work before this update either, so the new version stays online"
    result=1
  else
    echo "The site does not work: $problem. Going back to $before"
    if ! move jobfinder "$before"; then
      echo "::error::The new version of the site does not work: $problem. The one before is not back: $why"
    elif ! after=$(check); then
      echo "::error::The site does not work: $problem. The version before is online again, and it does not work either: $after"
    else
      echo "::error::The new version of the site does not work: $problem. The one before is online again, and works"
    fi
    exit 1 # the other two services stay as they were
  fi
fi

start jobfinder-reading "reading-$GITHUB_SHA"
collection=$(register jobfinder-collection "collection-$GITHUB_SHA")
echo "Collection: ${collection:-not on AWS yet}"
exit "$result"
