#!/usr/bin/env bash
# Checks JobFinder on Kubernetes, after start.sh: the site answers, also while one of its copies stops and during an update.
# With --ad also the way of an ad: job board, collection, Kafka, reading (with the made-up Claude), Kafka, site.
set -euo pipefail
k() { kubectl --context kind-jobfinder --namespace jobfinder "$@"; }
site=http://localhost:8090
work=$(mktemp -d)
trap 'kill $(jobs -p) 2> /dev/null || true; rm -rf "$work"' EXIT
fail() { echo "NOT OK: $1"; exit 1; }

# Tries something every 2 seconds, for 2 minutes at most
wait_for() { for _ in $(seq 60); do if "$@"; then return; fi; sleep 2; done; return 1; }

# Asks for the home page about 5 times a second while something happens, and wants every answer to be good
while_visiting() {
  local what=$1 answers all good
  shift
  answers=$(mktemp -p "$work")
  touch "$work/visiting"
  while [ -e "$work/visiting" ]; do
    # Without an answer curl says 000. On Windows it adds a \r
    { curl -s -o /dev/null -m 5 -w '%{http_code}\n' "$site/" || true; } | tr -d '\r' >> "$answers"
    sleep 0.2
  done &
  local visitor=$!
  "$@"
  sleep 3
  rm "$work/visiting" # the request that is still open finishes, and counts
  wait "$visitor"
  all=$(wc -l < "$answers")
  good=$(grep -c '^200$' "$answers" || true)
  echo "$what: $good good answers out of $all"
  if [ "$good" -ne "$all" ] || [ "$all" -lt 10 ]; then
    sort "$answers" | uniq -c
    fail "$what: some visitors got no page"
  fi
}

stop_one_copy() {
  # Not one that is already stopping after an update
  local alive='{{range .items}}{{if not .metadata.deletionTimestamp}}{{.metadata.name}} {{end}}{{end}}'
  local copies
  read -r -a copies <<< "$(k get pods -l app=site -o go-template="$alive")"
  k delete pod "${copies[0]}"
  k rollout status deployment/site --timeout=5m
}
update() {
  k rollout restart deployment/site
  k rollout status deployment/site --timeout=5m
}

# The way of an ad
ad() {
  job="by-hand-$(date +%s)"
  k create job "$job" --from=cronjob/collection
  k wait --for=condition=complete "job/$job" --timeout=10m
  k logs "job/$job" | grep -E 'Sync finished|Collection finished'
  has_jobs() { [[ "$(curl -fsS "$site/jobs")" == *'"title"'* ]]; }
  wait_for has_jobs || fail 'no ad arrived at the site'
  echo 'The ads arrived at the site'

  # The reading has no door outside the cluster, so the command starts from inside
  password=$(k get secret passwords -o jsonpath='{.data.admin}' | base64 -d)
  k exec deployment/made-up-claude -- wget -qO- --post-data= --header="Authorization: Basic $(printf 'admin:%s' "$password" | base64 -w0)" \
    'http://reading:8080/analysis?limit=5'; echo
  ad_on_the_home() { [[ "$(curl -fsS "$site/")" =~ /postings/[0-9]+ ]]; }
  wait_for ad_on_the_home || fail 'no ad on the home page'
  echo 'An ad read by the made-up Claude is on the home page'
}

[[ "$(curl -fsS -m 20 "$site/")" == *JobFinder* ]] || fail 'the site does not answer'
[ "$(k get deployment site -o jsonpath='{.status.readyReplicas}')" = 2 ] || fail 'the site does not have two copies'
echo 'The site answers, with two copies'
# It does not touch the site, so it goes on together with the rest
if [ "${1:-}" = --ad ]; then ad & ad=$!; fi
while_visiting 'One copy stopped' stop_one_copy
while_visiting 'Update' update

if [ -n "${ad:-}" ]; then wait "$ad"; fi
echo OK
