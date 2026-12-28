#!/usr/bin/env bash
# Makes up what the three services need and saves it in the protected store of AWS (Parameter Store): the passwords of the two new
# databases, the password of Kafka, and the certificate of its server. Nothing is shown. What already exists is not touched.
# From CloudShell, or from the PC with the profile jobfinder.
#   save-service-passwords.sh [domain]
set -euo pipefail
export AWS_REGION="${AWS_REGION:-eu-north-1}" AWS_PAGER=""
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn names such as /jobfinder/app into folders of the PC
server="kafka.${1:-jobfinderfordevs.com}"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
umask 077

existing=$(aws ssm describe-parameters --query 'Parameters[].Name' --output text)
# save <name> <type>: the value is in the file "value", so it is not in any command
save() {
  if grep -qw -- "/jobfinder/$1" <<< "$existing"; then echo "/jobfinder/$1 is already there"; return; fi
  aws ssm put-parameter --name "/jobfinder/$1" --type "$2" --value file://value --output text > /dev/null
  echo "/jobfinder/$1 saved"
}

for name in reading-db-password collection-db-password kafka-password; do
  openssl rand -hex 24 | tr -d '\n' > value
  save "$name" SecureString
done

# The certificate goes to the services, the key only to the server. Together or not at all: one without the other is useless
if grep -qw -- /jobfinder/kafka-certificate <<< "$existing"; then echo "The certificate is already there"; exit; fi
printf '[req]\ndistinguished_name=name\nx509_extensions=more\nprompt=no\n[name]\nCN=%s\n[more]\nsubjectAltName=DNS:%s\n' "$server" "$server" > request
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 3650 -config request -keyout key -out certificate 2> /dev/null
cat key certificate > value
save kafka-server-key SecureString
cp certificate value
save kafka-certificate String
