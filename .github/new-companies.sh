#!/usr/bin/env bash
# Opens the pull request with the new companies, or brings the one still open up to date: one at a time, always on the branch
# new-companies. It never touches main. $1 is the folder written by FindCompanies.
set -euo pipefail

found=$1
branch=new-companies
repository="repos/$GITHUB_REPOSITORY"
settings="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY/settings/actions"

# Said at the end, and in red: the companies that were found are good all the same
say_what_stopped() {
  if [ -s "$found/stopped.txt" ]; then
    while read -r line || [ -n "$line" ]; do echo "::error title=Not looked at::$line"; done < "$found/stopped.txt"
    return 1
  fi
}

cat "$found/summary.md" >> "$GITHUB_STEP_SUMMARY"
if ! compgen -G "$found/migration/V*.sql" > /dev/null; then
  echo "::notice title=New companies::None this week"
  say_what_stopped
  exit
fi

git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
git checkout -B "$branch"
cp "$found"/migration/V*.sql collection/src/main/resources/db/migration/
cp "$found/companies.csv" infra/companies.csv # with the choices already written in the open pull request
git add collection/src/main/resources/db/migration infra/companies.csv
git commit -m "$(cat "$found/title.txt")"
git push --force origin "$branch"

number=$(gh api "$repository/pulls?state=open&base=main&head=${GITHUB_REPOSITORY%%/*}:$branch" --jq '.[0].number // empty')
if [ -n "$number" ]; then
  gh api -X PATCH "$repository/pulls/$number" -F "title=@$found/title.txt" -F "body=@$found/summary.md" --jq .html_url
elif ! gh api "$repository/pulls" -f base=main -f head="$branch" -F "title=@$found/title.txt" -F "body=@$found/summary.md" --jq .html_url; then
  echo "::error title=The branch $branch is ready, the pull request is not::Tick 'Allow GitHub Actions to create and approve pull requests' in $settings"
  exit 1
fi

# What GitHub Actions pushes does not start the tests on its own
gh workflow run ci.yml --ref "$branch"
say_what_stopped
