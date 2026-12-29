#!/usr/bin/env bash
# Brings into infra/companies.csv the choices written in the open pull request with the new companies, so that nobody writes them
# twice. Company by company: main can have changed the same file in the meantime. $1 is the folder for the next steps.
set -euo pipefail

out=$1
branch=origin/new-companies
file=infra/companies.csv
mkdir -p "$out"

# Which version of the branch was read: new-companies.sh does not overwrite a newer one. Empty: there is no branch
git rev-parse --verify --quiet "$branch" > "$out/branch.txt" || true

open=$(gh api "repos/$GITHUB_REPOSITORY/pulls?state=open&base=main&head=$GITHUB_REPOSITORY_OWNER:new-companies" --jq length)
if [ "$open" = 0 ] || [ ! -s "$out/branch.txt" ]; then exit; fi

before=$(mktemp) there=$(mktemp) merged=$(mktemp)
git show "$(git merge-base HEAD "$branch"):$file" > "$before"
git show "$branch:$file" > "$there"
# What is new or changed there takes the place of the line about the same company here, or goes at the end
awk -F, '
  { sub(/\r$/, ""); company = tolower($1 "," $2) }
  FILENAME == ARGV[1] { old[$0]; next }
  FILENAME == ARGV[2] { if (!($0 in old) && $0 !~ /^#/ && NF > 2) { if (!(company in choice)) order[++n] = company; choice[company] = $0 } next }
  company in choice { print choice[company]; delete choice[company]; next }
  { print }
  END { for (i = 1; i <= n; i++) if (order[i] in choice) print choice[order[i]] }
' "$before" "$there" "$file" > "$merged"
cp "$merged" "$file"
