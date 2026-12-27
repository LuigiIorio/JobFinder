#!/usr/bin/env bash
# Copies my local database online, with the postings already read by Claude, so they are not paid twice.
# To run once, after 3-foundation.yaml and before the first start of the app: the database online must be empty.
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
cd "$(dirname "$0")/database-copy"
trap 'rm -f jobfinder.dump' EXIT

# The tables of the quality check stay on my PC: they are only for the development
docker exec jobfinder-postgres-1 pg_dump --username=jobfinder --dbname=jobfinder --format=custom \
  --exclude-table-data=quality_posting --exclude-table-data=model_comparison > jobfinder.dump

export_of() { aws cloudformation list-exports --query "Exports[?Name=='$1'].Value | [0]" --output text; }
repository=$(aws ecr describe-repositories --repository-names jobfinder --query 'repositories[0].repositoryUri' --output text)
account=$(aws sts get-caller-identity --query Account --output text)
tag="database-copy-$(date +%Y%m%d%H%M%S)"

aws ecr get-login-password | docker login --username AWS --password-stdin "${repository%%/*}"
docker build --platform linux/arm64 --provenance=false --tag "$repository:$tag" .
docker push "$repository:$tag"

# A container that lives only for the copy, in the same network as the app
task=$(aws ecs register-task-definition --family jobfinder-database-copy --requires-compatibilities FARGATE \
  --network-mode awsvpc --cpu 256 --memory 512 --runtime-platform cpuArchitecture=ARM64,operatingSystemFamily=LINUX \
  --execution-role-arn "arn:aws:iam::$account:role/jobfinder-execution" \
  --container-definitions "[{\"name\": \"copy\", \"image\": \"$repository:$tag\", \"essential\": true,
    \"environment\": [{\"name\": \"PGHOST\", \"value\": \"$(export_of jobfinder-database-host)\"},
      {\"name\": \"PGUSER\", \"value\": \"jobfinder\"}, {\"name\": \"PGSSLMODE\", \"value\": \"require\"}],
    \"secrets\": [{\"name\": \"PGPASSWORD\", \"valueFrom\": \"arn:aws:ssm:$AWS_REGION:$account:parameter/jobfinder/db-password\"}],
    \"logConfiguration\": {\"logDriver\": \"awslogs\", \"options\": {\"awslogs-group\": \"/jobfinder/app\",
      \"awslogs-region\": \"$AWS_REGION\", \"awslogs-stream-prefix\": \"database-copy\"}}}]" \
  --query taskDefinition.taskDefinitionArn --output text)
run=$(aws ecs run-task --cluster jobfinder --launch-type FARGATE --task-definition "$task" --network-configuration \
  "awsvpcConfiguration={subnets=[$(export_of jobfinder-public-subnets)],securityGroups=[$(export_of jobfinder-app-firewall)],assignPublicIp=ENABLED}" \
  --query 'tasks[0].taskArn' --output text)
aws ecs wait tasks-stopped --cluster jobfinder --tasks "$run"
result=$(aws ecs describe-tasks --cluster jobfinder --tasks "$run" --query 'tasks[0].containers[0].exitCode' --output text)

# The data is in the database now: nothing of the copy stays around
aws ecs deregister-task-definition --task-definition "$task" > /dev/null
aws ecr batch-delete-image --repository-name jobfinder --image-ids "imageTag=$tag" > /dev/null
docker image rm "$repository:$tag" > /dev/null

[ "$result" = "0" ] || { echo "Copy failed ($result): see the log group /jobfinder/app, stream database-copy" >&2; exit 1; }
echo "Database copied"
