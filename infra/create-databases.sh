#!/usr/bin/env bash
# Creates the databases of the reading and of the collection on the machine that is already on, each with a user that sees only its own.
# To run once, after save-service-keys.ps1. A second run changes nothing, except the two passwords: it sets the saved ones again.
set -euo pipefail
export AWS_PROFILE="${AWS_PROFILE:-jobfinder}" AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
cd "$(dirname "$0")"

export_of() { aws cloudformation list-exports --query "Exports[?Name=='$1'].Value | [0]" --output text; }
account=$(aws sts get-caller-identity --query Account --output text)
secret_of() { echo "arn:aws:ssm:$AWS_REGION:$account:parameter/jobfinder/$1"; }
# The SQL goes as an environment variable: it has no password inside, psql takes them from the protected store
sql=$(base64 -w0 create-databases.sql)

# The database cannot be reached from my PC: a container that lives only for this, in the same network as the app
task=$(aws ecs register-task-definition --family jobfinder-create-databases --requires-compatibilities FARGATE \
  --network-mode awsvpc --cpu 256 --memory 512 --runtime-platform cpuArchitecture=ARM64,operatingSystemFamily=LINUX \
  --execution-role-arn "arn:aws:iam::$account:role/jobfinder-execution" \
  --container-definitions "[{\"name\": \"sql\", \"image\": \"public.ecr.aws/docker/library/postgres:18.7\", \"essential\": true,
    \"command\": [\"sh\", \"-c\", \"echo \$SQL | base64 -d | psql --no-psqlrc -v ON_ERROR_STOP=1\"],
    \"environment\": [{\"name\": \"PGHOST\", \"value\": \"$(export_of jobfinder-database-host)\"}, {\"name\": \"PGUSER\", \"value\": \"jobfinder\"},
      {\"name\": \"PGDATABASE\", \"value\": \"jobfinder\"}, {\"name\": \"PGSSLMODE\", \"value\": \"require\"}, {\"name\": \"SQL\", \"value\": \"$sql\"}],
    \"secrets\": [{\"name\": \"PGPASSWORD\", \"valueFrom\": \"$(secret_of db-password)\"},
      {\"name\": \"READING_PASSWORD\", \"valueFrom\": \"$(secret_of reading-db-password)\"},
      {\"name\": \"COLLECTION_PASSWORD\", \"valueFrom\": \"$(secret_of collection-db-password)\"}],
    \"logConfiguration\": {\"logDriver\": \"awslogs\", \"options\": {\"awslogs-group\": \"/jobfinder/app\", \"awslogs-region\": \"$AWS_REGION\",
      \"awslogs-stream-prefix\": \"create-databases\"}}}]" \
  --query taskDefinition.taskDefinitionArn --output text)
run=$(aws ecs run-task --cluster jobfinder --launch-type FARGATE --task-definition "$task" --network-configuration \
  "awsvpcConfiguration={subnets=[$(export_of jobfinder-public-subnets)],securityGroups=[$(export_of jobfinder-app-firewall)],assignPublicIp=ENABLED}" \
  --query 'tasks[0].taskArn' --output text)
echo "Running: about a minute"
aws ecs wait tasks-stopped --cluster jobfinder --tasks "$run"
aws ecs deregister-task-definition --task-definition "$task" --query taskDefinition.status --output text > /dev/null
result=$(aws ecs describe-tasks --cluster jobfinder --tasks "$run" --query 'tasks[0].containers[0].exitCode' --output text)
[ "$result" = "0" ] || { echo "It did not work: read the log group /jobfinder/app, stream create-databases" >&2; exit 1; }
echo "The two databases are ready"
