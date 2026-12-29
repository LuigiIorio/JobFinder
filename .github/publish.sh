#!/usr/bin/env bash
# Builds the images of the three services, already compiled, and publishes them on AWS, all with the number of this commit.
set -euo pipefail

account=$(aws sts get-caller-identity --query Account --output text)
repository="$account.dkr.ecr.$AWS_REGION.amazonaws.com/jobfinder"
published() { aws ecr describe-images --repository-name jobfinder --image-ids "imageTag=$1" > /dev/null 2>&1; }
# The site has no prefix: it was the only one for a long time
declare -A tags=([site]="$GITHUB_SHA" [reading]="reading-$GITHUB_SHA" [collection]="collection-$GITHUB_SHA")

aws ecr get-login-password | docker login --username AWS --password-stdin "${repository%%/*}"
for service in site reading collection; do
  tag=${tags[$service]}
  if published "$tag"; then
    echo "The $service of this version is already published"
    continue
  fi
  heap=65
  if [ "$service" = site ]; then heap=50; fi # why: Dockerfile
  docker build --platform linux/arm64 --provenance=false --build-arg "SERVICE=$service" --build-arg "HEAP=$heap" --tag "$repository:$tag" .
  docker push "$repository:$tag"
done
echo "REPOSITORY=$repository" >> "$GITHUB_ENV"
