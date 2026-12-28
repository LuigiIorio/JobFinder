#!/usr/bin/env bash
# Creates the server of Kafka on AWS (6-kafka.yaml). If there is already one, it is deleted and made again from zero: a new version, a broken
# server or a full disk are all solved this way. No ad is lost: at their next check, within an hour, the services send everything again.
# About 5 minutes. The site stays online with the ads it has.
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
cd "$(dirname "$0")"

saved=$(aws ssm describe-parameters --query 'Parameters[].Name' --output text)
for name in kafka-password kafka-server-key kafka-certificate; do
  grep -qw -- "/jobfinder/$name" <<< "$saved" || { echo "/jobfinder/$name is missing: run infra/save-service-passwords.sh first" >&2; exit 1; }
done

if aws cloudformation describe-stacks --stack-name jobfinder-kafka > /dev/null 2>&1; then
  echo "Deleting the old server"
  aws cloudformation delete-stack --stack-name jobfinder-kafka
  aws cloudformation wait stack-delete-complete --stack-name jobfinder-kafka
fi
# If it does not start, the server stays there, so its log can be read
aws cloudformation deploy --stack-name jobfinder-kafka --template-file 6-kafka.yaml --disable-rollback
aws cloudformation describe-stacks --stack-name jobfinder-kafka --query "Stacks[0].StackStatus" --output text
