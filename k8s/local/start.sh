#!/usr/bin/env bash
# Starts JobFinder on Kubernetes, on this computer and for free: http://localhost:8090. It needs Java 25, Docker, kind and kubectl.
# Run it again to update the services with the code of now. To delete everything: kind delete cluster --name jobfinder
set -euo pipefail
cd "$(dirname "$0")/../.."
# Always this cluster, whatever kubectl is using for something else
k() { kubectl --context kind-jobfinder --namespace jobfinder "$@"; }

# Things that do not wait for each other go together. If one of them fails, everything stops
wait_all() { local job; for job in $(jobs -p); do wait "$job"; done; }

echo '== The jars and the cluster'
./mvnw -B -q -T 1C -DskipTests package &
grep -qx jobfinder <<< "$(kind get clusters 2> /dev/null)" || kind create cluster --config k8s/local/kind.yaml --wait 3m &
wait_all

echo '== The images of the three services'
for service in site reading collection; do
  docker build --quiet --provenance=false --build-arg "SERVICE=$service" --tag "jobfinder-$service:local" . &
done

wait_all
kind load docker-image --name jobfinder jobfinder-site:local jobfinder-reading:local jobfinder-collection:local
k create namespace jobfinder --dry-run=client -o yaml | k apply -f -

# Made up here, once, and kept only in the cluster: they are in no file
if ! k get secret passwords > /dev/null 2>&1; then
  k create secret generic passwords --from-literal="site-database=$(openssl rand -hex 24)" --from-literal="reading-database=$(openssl rand -hex 24)" \
    --from-literal="collection-database=$(openssl rand -hex 24)" --from-literal="admin=$(openssl rand -hex 24)"
fi

echo '== PostgreSQL and Kafka'
k create configmap create-databases --from-file=infra/create-databases.sql --dry-run=client -o yaml | k apply -f -
k apply -f k8s/postgres.yaml -f k8s/kafka.yaml
k rollout status statefulset/postgres --timeout=5m &
k rollout status statefulset/kafka --timeout=5m &
wait_all

echo '== The site and the reading'
running=$(k get deployment site reading --ignore-not-found -o name)
k apply -f k8s/site.yaml -f k8s/reading.yaml -f k8s/local/made-up-claude.yaml
# The name of the images does not change, so Kubernetes does not see that they are new
if [ -n "$running" ]; then k rollout restart $running; fi

# Online the collection downloads about 2,080 companies. Here two are enough: more would only be a useless load on the job boards.
# So it first only prepares its tables, with its clock off, and all the companies are switched off except two
echo '== The collection, with two companies'
k patch --local -f k8s/collection.yaml -p '{"spec": {"suspend": true}}' -o yaml | k apply -f -
k delete job prepare-tables --ignore-not-found
k create job prepare-tables --from=cronjob/collection --dry-run=client -o yaml \
  | k set env --local -f - JOBFINDER_SYNC_AUTOMATIC=false -o yaml | k apply -f -
k wait --for=condition=complete job/prepare-tables --timeout=5m
k exec -i statefulset/postgres -- psql -q -v ON_ERROR_STOP=1 -U jobfinder jobfinder_collection <<'SQL'
UPDATE company SET switched_off_at = CASE WHEN ats_type = 'GREENHOUSE' AND board_slug IN ('helsing', 'nebius') THEN NULL ELSE now() END;
SQL
k apply -f k8s/collection.yaml

for service in made-up-claude reading site; do k rollout status "deployment/$service" --timeout=5m; done
echo 'JobFinder is on http://localhost:8090'
