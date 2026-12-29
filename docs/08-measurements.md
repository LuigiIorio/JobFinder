# How the numbers in the README were measured

What was tried, when, and what each number does not prove. The README rounds most of them. The programs used for it are not in the repository.

## 5,596 searches (29 December 2026)

- **What was compared.** A separate program, written from the [filter rules](02-requirements.md#filter-logic) without using the code of the site, worked out which jobs each search must show.
  Then its answers were compared with the ones of the live site: 3,838 open ads.
- **Which searches.** 3 without filters (all, last 24 hours, last 7 days), 169 with one value alone, 1,647 pairs of different filters, 3,618 pairs of a place and a language,
  159 big ones with 3 to 6 filters. In 3,675 of them the right answer is "no jobs".
- **Result.** The number of jobs was right in all 5,596, no wrong job was shown, and no job was missing in the 4,602 searches read up to the last page.
  In the others the total and the first 25 jobs were checked.
- **What was wrong.** A second number, "N more jobs don't say the city", was 2 to 5 too low in 831 searches, always because of the same 6 ads. It was corrected on the same day.
- **When.** Between 17:05 and 18:19, with no download of ads in the middle, at 3 requests a second at most.
- **What it does not prove.** It starts from the facts that the site shows for each ad: it says that the filters use them well, not that the facts are right. For that there are the 100 ads below.

## 93 ads out of 100 (29 December 2026)

- **Which ads.** 100 open ads of 100 different companies in 23 countries, from the three job boards: 24 junior, 34 mid, 42 senior.
- **How.** Four AI assistants read each ad in full without seeing the answers of the app. Where their answer and the one of the app were different, the ad was read again.
- **Result.** 88 right. 5 doubtful, because the ad itself is not clear. 7 with a clear mistake, almost always only one: the place, the languages, the work mode or "must already live there".
  So 93 had no clear mistake. Level, years and contract had none in any ad.
- **What it does not prove.** 100 ads are a sample: on the whole site the ads with a mistake can be between 3% and 14%. The assistants are Claude, like the AI of the app,
  so a mistake that both make is not seen. An older check, with other rules, is in the [scope](03-v1-scope.md#quality-check-the-rules-28-december-2026).

## 4,000+ requests during eight updates (until 29 December 2026)

- **How.** During eight real updates the live site was called every few seconds or less: more than 4,000 requests, all answered.
- **Why it works.** The new version starts next to the old one, opens its own pages to warm up, and only then gets the visitors.
- **What it does not prove.** Eight updates that went well. The return to the old version when a new one does not start was not tried ([AWS](../infra/README.md#what-was-checked-and-what-was-not)).

## The others

- **From 2,500 dollars to 30:** the 2,500 are an estimate, never paid: about 108,000 ads at 0.023 dollars each, the price of an ad read alone. The 30 are what the first reading of all
  the developer ads really cost: 2,867 ads, most of them in batches at half price ([data model](04-domain-model.md#rules)).
- **3% of the ads:** those 2,867, out of the about 108,000 of one download.
- **30 hours:** from the first commit to the first version online, by the dates of the commits.
- **7 minutes for 100,000+ ads:** the time of a whole download online. Tried on a PC with the same processor and memory it took 8 ([scope](03-v1-scope.md#job-boards-and-companies-decisions-28-december-2026)).
- **From 3.9 seconds to 0.4:** the home page with 2,000 made-up jobs, all together and then 25 at a time ([requirements](02-requirements.md)).
