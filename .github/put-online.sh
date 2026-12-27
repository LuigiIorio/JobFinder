#!/usr/bin/env bash
# Starts the version in $IMAGE next to the old one. AWS stops the old one only when the new one is ready.
set -euo pipefail

service=$(aws ecs describe-services --cluster jobfinder --services jobfinder --query 'services[?status==`ACTIVE`] | [0]' --output json)
if [ "$service" = "null" ]; then
  echo "The app is not on AWS yet: the version is published, infra/deploy-app.sh starts it"
  exit 0
fi

# The same settings as now, with the new image. The deleted fields are the ones AWS adds on its own
aws ecs describe-task-definition --task-definition "$(jq -r .taskDefinition <<< "$service")" --query taskDefinition --output json |
  jq --arg image "$IMAGE" '.containerDefinitions[0].image = $image
    | del(.taskDefinitionArn, .revision, .status, .requiresAttributes, .compatibilities, .registeredAt, .registeredBy, .deregisteredAt)' > task.json
new=$(aws ecs register-task-definition --cli-input-json file://task.json --query taskDefinition.taskDefinitionArn --output text)
aws ecs update-service --cluster jobfinder --service jobfinder --task-definition "$new" --output text > /dev/null
aws ecs wait services-stable --cluster jobfinder --services jobfinder

# If the new version does not start, AWS goes back to the old one: the job must say so
online=$(aws ecs describe-services --cluster jobfinder --services jobfinder --query 'services[0].taskDefinition' --output text)
if [ "$online" != "$new" ]; then
  echo "::error::The new version did not start. The old one is still online"
  exit 1
fi
echo "Online: $IMAGE"
