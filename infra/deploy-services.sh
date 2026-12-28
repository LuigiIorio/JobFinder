#!/usr/bin/env bash
# Creates or updates the reading and the collection on AWS (5-services.yaml). To run after every change to that file: a new version
# of the code goes online on its own with GitHub Actions, without this script.
#   deploy-services.sh        the first time the clock of the collection is off, so that move-data.sh comes first. Then it stays as it is
#   deploy-services.sh --on   turns the clock on: from now on the ads are collected
#   deploy-services.sh --off  turns it off
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
cd "$(dirname "$0")"
clock=()
case "${1:-}" in
  --on|--off) clock=("Clock=${1#--}"); shift ;;
esac

# Without them the services would not start
saved=$(aws ssm describe-parameters --query 'Parameters[].Name' --output text)
for name in reading-db-password collection-db-password kafka-address kafka-key kafka-secret; do
  grep -qw -- "/jobfinder/$name" <<< "$saved" || { echo "/jobfinder/$name is missing: run infra/save-service-keys.ps1 first" >&2; exit 1; }
done

# The version now online. GitHub changes it without telling CloudFormation: without this, an update would bring back an old one.
# The first time: the last one published by GitHub for this service, tagged <service>-<commit>
image_of() {
  local task image tag
  task=$(aws ecs list-task-definitions --family-prefix "jobfinder-$1" --status ACTIVE --sort DESC --query 'taskDefinitionArns[0]' --output text)
  if [ "$task" != "None" ]; then
    aws ecs describe-task-definition --task-definition "$task" --query 'taskDefinition.containerDefinitions[0].image' --output text
    return
  fi
  tag=$(aws ecr describe-images --repository-name jobfinder --filter tagStatus=TAGGED \
    --query "sort_by(imageDetails[?starts_with(imageTags[0], \`$1-\`)], &imagePushedAt)[-1].imageTags[0]" --output text)
  [ "$tag" != "None" ] || { echo "No version of the $1 published yet: run the CI workflow on GitHub first" >&2; return 1; }
  echo "$(aws ecr describe-repositories --repository-names jobfinder --query 'repositories[0].repositoryUri' --output text):$tag"
}
reading=$(image_of reading)
collection=$(image_of collection)

printf 'Reading:    %s\nCollection: %s\n' "$reading" "$collection"
aws cloudformation deploy --stack-name jobfinder-services --template-file 5-services.yaml \
  --no-fail-on-empty-changeset --parameter-overrides "ReadingImage=$reading" "CollectionImage=$collection" "${clock[@]}" "$@"
aws cloudformation describe-stacks --stack-name jobfinder-services --query "Stacks[0].StackStatus" --output text
