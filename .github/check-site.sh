#!/usr/bin/env bash
# Opens the main pages of the site: home, lists, a filter, a city, an ad. It changes nothing, and does not count as a visit.
#   bash .github/check-site.sh https://jobfinderfordevs.com
# A page can fail for a moment, so it tries five times: one time with every page right is enough. If not, it prints what is wrong.
set -euo pipefail

site=$1
page=$(mktemp)
trap 'rm -f "$page"' EXIT

# Opens an address, and looks for something in the page. A page that breaks halfway answers 200 all the same, but without its end
has() {
  local status
  status=$(curl -s -m 20 -o "$page" -w '%{http_code}' "$site$1") || true
  if [ "$status" != 200 ]; then problem="$1 answers $status"; return 1; fi
  if ! grep -q '</html>' "$page"; then problem="$1 stops halfway"; return 1; fi
  if ! grep -qE "$2" "$page"; then problem="$1 has no $2"; return 1; fi
}

every_page_works() {
  local ad='/postings/[0-9]+' first
  has / "$ad" || return 1
  first=$(grep -oE -m 1 "$ad" "$page" | head -n 1)
  has /jobs /jobs/berlin && has '/?where=EVERYWHERE&levels=JUNIOR' "$ad" && has /jobs/berlin "$ad" && has "$first" "$first/original"
}

for try in 1 2 3 4 5; do
  if every_page_works; then exit; fi
  echo "Try $try: $problem" >&2
  if [ "$try" -lt 5 ]; then sleep "${PAUSE:-10}"; fi
done
echo "$problem"
exit 1
