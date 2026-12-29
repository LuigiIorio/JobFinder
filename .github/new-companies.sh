#!/usr/bin/env bash
# Opens the pull request with the new companies, or brings the one still open up to date: one at a time, always on the branch
# new-companies. It never touches main. $1 is the folder written by FindCompanies and keep-choices.sh.
set -euo pipefail

found=$1
branch=new-companies
repository="repos/$GITHUB_REPOSITORY"
settings="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY/settings/actions"

cat "$found/summary.md" >> "$GITHUB_STEP_SUMMARY"
number=$(gh api "$repository/pulls?state=open&base=main&head=${GITHUB_REPOSITORY%%/*}:$branch" --jq '.[0].number // empty')

# In red, also when the rest goes well: GitHub sends an email only for that
result=0
if [ -s "$found/stopped.txt" ]; then
  while read -r line || [ -n "$line" ]; do echo "::error title=Not looked at::$line"; done < "$found/stopped.txt"
  result=1
  if [ -n "$number" ]; then
    echo "::warning title=New companies::Pull request $number stays as it is: this search is not complete, and could have less"
    exit 1
  fi
fi

git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
git checkout -B "$branch"
if compgen -G "$found/migration/V*.sql" > /dev/null; then
  cp "$found"/migration/V*.sql collection/src/main/resources/db/migration/
fi
cp "$found/README.md" README.md # the number of companies
cp "$found/companies.csv" infra/companies.csv # with the choices already written in the open pull request
git add collection/src/main/resources/db/migration README.md infra/companies.csv

if git diff --cached --quiet; then
  echo "::notice title=New companies::None this time"
  # What it proposed is in JobFinder by now, or was left out
  if [ -n "$number" ]; then gh api -X PATCH "$repository/pulls/$number" -f state=closed --jq .html_url; fi
  exit "$result"
fi
git commit -m "$(cat "$found/title.txt")"

if ! git push --force-with-lease="$branch:$(cat "$found/branch.txt")" origin "$branch"; then
  echo "::error title=The branch $branch was not touched::Somebody wrote on it during the search. Run it again, and what they wrote is kept"
  exit 1
fi

if [ -n "$number" ]; then
  gh api -X PATCH "$repository/pulls/$number" -F "title=@$found/title.txt" -F "body=@$found/summary.md" --jq .html_url
elif ! gh api "$repository/pulls" -f base=main -f head="$branch" -F "title=@$found/title.txt" -F "body=@$found/summary.md" --jq .html_url; then
  echo "::error title=The branch $branch is ready, the pull request is not::Tick 'Allow GitHub Actions to create and approve pull requests' in $settings"
  exit 1
fi

# What GitHub Actions pushes does not start the tests on its own
gh workflow run ci.yml --ref "$branch"
exit "$result"
