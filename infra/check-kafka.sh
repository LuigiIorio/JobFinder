#!/bin/sh
# Tries the Confluent key, inside the Kafka container that save-service-keys.ps1 starts: creates the three topics of the app,
# then writes a message in a third one and reads it back. If a permission is missing it stops here, not when the app is online.
# The address, the key and the secret arrive on the standard input, one per line: this way they are not in any command.
set -eu
umask 077
IFS= read -r address; IFS= read -r key; IFS= read -r secret
strip() { printf '%s' "$1" | tr -d '\r'; }
address=$(strip "$address")
cat > /tmp/client.properties <<END
bootstrap.servers=$address
security.protocol=${KAFKA_PROTOCOL:-SASL_SSL}
sasl.mechanism=PLAIN
sasl.jaas.config=org.apache.kafka.common.security.plain.PlainLoginModule required username="$(strip "$key")" password="$(strip "$secret")";
default.api.timeout.ms=30000
request.timeout.ms=15000
max.block.ms=30000
END
bin=/opt/kafka/bin
try() {
  what=$1; shift
  if ! "$@" > /tmp/out 2>&1; then
    echo "NOT OK: $what"
    grep -iE "exception|error|denied|authoriz" /tmp/out | head -3
    exit 1
  fi
  echo "ok: $what"
}

# The same settings as KafkaConfiguration
for topic in jobfinder.companies jobfinder.postings jobfinder.readings jobfinder.check; do
  try "topic $topic" $bin/kafka-topics.sh --bootstrap-server "$address" --command-config /tmp/client.properties \
    --create --if-not-exists --topic "$topic" --partitions 1 --config cleanup.policy=compact
done
sent="check $(date +%s)"
echo "check|$sent" > /tmp/message
write() { $bin/kafka-console-producer.sh --bootstrap-server "$address" --producer.config /tmp/client.properties \
  --topic jobfinder.check --property parse.key=true --property key.separator='|' < /tmp/message 2>&1 | tee /tmp/written; ! grep -qi "exception\|error" /tmp/written; }
try "write a message" write
# A group of its own every time: it reads from the beginning
read_back() { $bin/kafka-console-consumer.sh --bootstrap-server "$address" --consumer.config /tmp/client.properties \
  --topic jobfinder.check --group "jobfinder.check-$(date +%s)" --from-beginning --timeout-ms 20000 2>&1 | tee /tmp/read; grep -q "$sent" /tmp/read; }
try "read it back" read_back
