# The database online cannot be reached from my PC. The scripts that need it use this file: it runs a script in a container
# that lives only for that, in the same network as the app. The passwords go straight from the protected store to the container.
export_of() { aws cloudformation list-exports --query "Exports[?Name=='$1'].Value | [0]" --output text; }
account=$(aws sts get-caller-identity --query Account --output text)
database=$(export_of jobfinder-database-host)
network="awsvpcConfiguration={subnets=[$(export_of jobfinder-public-subnets)],securityGroups=[$(export_of jobfinder-app-firewall)],assignPublicIp=ENABLED}"

# Waits for the end, and says if it went well
finished() {
  aws ecs wait tasks-stopped --cluster jobfinder --tasks "$1"
  [ "$(aws ecs describe-tasks --cluster jobfinder --tasks "$1" --query 'tasks[0].containers[0].exitCode' --output text)" = "0" ]
}

# run_next_to_the_database <name> <file> <command that reads the file> [NAME=value...]
run_next_to_the_database() {
  local name=$1 script environment task run result=0 password secrets=""
  script=$(base64 -w0 "$2")
  local command=$3
  shift 3
  environment="{\"name\": \"SCRIPT\", \"value\": \"$script\"}"
  for pair in "$@"; do environment+=", {\"name\": \"${pair%%=*}\", \"value\": \"${pair#*=}\"}"; done
  for password in SITE:db READING:reading-db COLLECTION:collection-db; do
    secrets+="${secrets:+, }{\"name\": \"${password%%:*}_PASSWORD\", \"valueFrom\": \"arn:aws:ssm:$AWS_REGION:$account:parameter/jobfinder/${password#*:}-password\"}"
  done
  task=$(aws ecs register-task-definition --family "jobfinder-$name" --requires-compatibilities FARGATE \
    --network-mode awsvpc --cpu 256 --memory 512 --runtime-platform cpuArchitecture=ARM64,operatingSystemFamily=LINUX \
    --execution-role-arn "arn:aws:iam::$account:role/jobfinder-execution" \
    --container-definitions "[{\"name\": \"script\", \"image\": \"public.ecr.aws/docker/library/postgres:18.7\", \"essential\": true,
      \"command\": [\"bash\", \"-c\", \"echo \$SCRIPT | base64 -d | $command\"], \"environment\": [$environment], \"secrets\": [$secrets],
      \"logConfiguration\": {\"logDriver\": \"awslogs\", \"options\": {\"awslogs-group\": \"/jobfinder/app\", \"awslogs-region\": \"$AWS_REGION\",
        \"awslogs-stream-prefix\": \"$name\"}}}]" \
    --query taskDefinition.taskDefinitionArn --output text)
  run=$(aws ecs run-task --cluster jobfinder --launch-type FARGATE --task-definition "$task" --network-configuration "$network" \
    --query 'tasks[0].taskArn' --output text)
  finished "$run" || result=1
  aws ecs deregister-task-definition --task-definition "$task" --query taskDefinition.status --output text > /dev/null
  aws logs filter-log-events --log-group-name /jobfinder/app --log-stream-names "$name/script/${run##*/}" --query 'events[].message' --output text || true
  [ $result = 0 ] || { echo "It did not work: read the log group /jobfinder/app, stream $name" >&2; return 1; }
}
