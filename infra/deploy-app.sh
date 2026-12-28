#!/usr/bin/env bash
# Creates or updates the app on AWS (4-app.yaml). To run after every change to that file: a new version of the code
# goes online on its own with GitHub Actions, without this script.
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
cd "$(dirname "$0")"

# Without the keys of the login and of Kafka the new copy would not start
keys=$(aws ssm describe-parameters --query 'Parameters[].Name' --output text)
for key in google-client-id google-client-secret github-client-id github-client-secret; do
  grep -qw "/jobfinder/$key" <<< "$keys" || { echo "/jobfinder/$key is missing: run infra/save-login-keys.ps1 first" >&2; exit 1; }
done
for key in kafka-password kafka-certificate; do
  grep -qw "/jobfinder/$key" <<< "$keys" || { echo "/jobfinder/$key is missing: run infra/save-service-passwords.sh first" >&2; exit 1; }
done

# GitHub changes the version without telling CloudFormation, so the version now online must be passed again:
# otherwise this update would bring back an old one
task=$(aws ecs describe-services --cluster jobfinder --services jobfinder \
  --query 'services[?status==`ACTIVE`].taskDefinition | [0]' --output text)
if [ "$task" != "None" ]; then
  image=$(aws ecs describe-task-definition --task-definition "$task" \
    --query 'taskDefinition.containerDefinitions[0].image' --output text)
else
  # First time: the last version published by GitHub
  tag=$(aws ecr describe-images --repository-name jobfinder --filter tagStatus=TAGGED \
    --query 'sort_by(imageDetails[?!starts_with(imageTags[0], `database-copy`) && !starts_with(imageTags[0], `reading-`) && !starts_with(imageTags[0], `collection-`)], &imagePushedAt)[-1].imageTags[0]' --output text)
  [ "$tag" != "None" ] || { echo "No version published yet: run the CI workflow on GitHub first" >&2; exit 1; }
  image="$(aws ecr describe-repositories --repository-names jobfinder --query 'repositories[0].repositoryUri' --output text):$tag"
fi

echo "Version: $image"
aws cloudformation deploy --stack-name jobfinder-app --template-file 4-app.yaml \
  --no-fail-on-empty-changeset --parameter-overrides "Image=$image" "$@"
aws cloudformation describe-stacks --stack-name jobfinder-app --query "Stacks[0].StackStatus" --output text
