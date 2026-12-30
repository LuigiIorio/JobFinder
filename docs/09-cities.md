# Cities

How JobFinder knows which city an ad is talking about. Decided on 30 December 2026.
Why: before, only 88 cities could be chosen. 149 open ads (147 jobs, 6 of 100) were in one of 78 other cities, and nobody could find them by their city.

## What the visitor sees
- A field where a city is found while it is written, as "Milan, Italy". Under it stay the 88 main cities, by country.
- Names only in English. A city without an English name keeps its own: Bari, Metzingen. Capital letters and accents do not count.
- The region is there only when two cities of the same country have the same name: "Halle, North Rhine-Westphalia, Germany".
- Only cities with open jobs are proposed. No regions and no "Munich area".
- When none is found, the browser asks the server if the name is right. "Gdynia" is a city without open jobs: "No open jobs in this city."
  "Milano", a region or a mistake: "No city found. Try the English name." Who wrote the right name is never told to change it.
- A saved city without jobs stays in the filters.
- The addresses /jobs/berlin and the saved filters of before still work.

## The rule for the ads
**In doubt, the job is shown.** A city that we do not recognise, or that can be more than one, never hides the job: the job is among the ones that "don't say the city"
([filter logic](02-requirements.md#filter-logic)). And one email, once for each city, tells us that it is not in our list (the table `unknown_city`).

In the ads a city is recognised in every language and alphabet: Milano, Mailand and Μιλάνο are one city, with one number (the one of GeoNames).
The filters compare the numbers. In the addresses and in the saved filters the 88 main cities keep their name, as before ("Berlin"), and the others have their number.
The numbers are worked out from the ads when the services start: no new column in the database.

| In the ad | What it is |
|---|---|
| "Kreuzberg", "2600 Berchem" | The city of the quarter: Berlin, Antwerp |
| "Alcobendas, Madrid" | Alcobendas. The second name is where it is |
| "Bonn, Köln", "Berlin / Munich" | Both |
| "Halle" | The one in Saxony-Anhalt, which is much larger. "Halle (Westf.)" is the other one |
| "Reggio" | In doubt: Reggio Emilia and Reggio Calabria are almost as large |
| "Neustadt" | In doubt: there are many, and none is much larger |
| "Drammen, Viken" | Drammen. Viken is a region, even if a village has this name |
| "Pärnu mnt 139, Tallinn" | Tallinn. The first one is a street |

Choices that can look strange:
- The 19 municipalities of Brussels count as Brussels, and the suburbs that touch Dublin as Dublin. Dún Laoghaire, Swords and Malahide are towns of their own.
- La Défense counts as Paris, because all the ads write "Paris La Défense".
- "Suburb, BigCity" can be in both, when the suburb is a town of its own and the big city is not also the name of its province.

## The list
`common/src/main/resources/city/cities.bin.gz`, 8 MB: about 84,000 cities and towns and 26,000 quarters, with 460,000 names. It is inside the services and in their memory: a search asks nobody.

- Source: [GeoNames](https://www.geonames.org), licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The licence wants the name of the source and a word on our changes:
  they are on the page "How JobFinder works". The names in more languages for the larger cities are from [Wikidata](https://www.wikidata.org), CC0.
- Rejected: asking a service on the internet at each search (slow, with limits, and it would know what the visitors look for), and a table in the database (the list changes only with the code).
- `MakeCityList`, among the tests of `common`, writes it. At its top there are the corrections by hand, each with its reason: wrong inhabitants, two towns under one name, one town that is there twice.

To make it again:
1. In one folder, from https://download.geonames.org/export/dump: `XX.zip` for each of our countries, `cities500.zip` and `alternateNamesV2.zip`.
2. In the same folder `wikidata.tsv`: number of GeoNames, page of Wikidata, language, name. It comes from the property P1566 of Wikidata, for the cities with an English name.
3. Run `MakeCityList` with the folder and the path of the file. It takes less than a minute.
4. Run the tests: `CityFinderTest` and `AdCitiesTest` have about 380 names, with every mistake found until now.

## How it was tried
Agents that had not written the code wrote names of real cities, always new ones, before reading it. Each mistake became a test, and then another agent tried again.
The last one, on 30 December 2026: 417 new cities in 428 lines, written with the same forms as in the real ads. No wrong city. One job was hidden by mistake (Heverlee, a quarter of Leuven: corrected),
and 10 lines were not recognised, all of them still shown. The 1,478 real places of the ads we have read: no wrong city.
The tries before had many difficult names made up on purpose, and in those about 1 of 100 was wrong at the first run.
