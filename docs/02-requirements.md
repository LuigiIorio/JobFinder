# Requirements (v1)

## User stories
- R1 Filters: as a user I set filters (location, years of experience from a minimum to a maximum, level, languages, relocation/residence). Location, years and relocation have a mode (strict, weak, off) that decides which postings I see: see "Filter logic". Filters for agencies, freelance and on-call are not planned.
- R2 Preferences: **not planned** (28 December 2026). It was an order of the postings by preferences (tech stack, hybrid/remote, product company). The newest come first, for everybody.
- R3 Quick summary: for every posting I see a short card with years required, languages, tech stack, work mode, relocation/residence, contract type, and the verdict with its reason.
  Tech stack on the card: the first 6 technologies, in the order in which they appear in the ad, plus "+N" if there are more. The posting page (R14) shows all of them.
- R4 One place: I search all the allowed countries in one place, software developer roles only. Allowed countries: where an EU citizen needs no visa (the EU, Norway, Iceland, Liechtenstein, Switzerland). Not the UK. The only mandatory filter is location.
- R5 New only: I can see only the postings that are new in the last 24 hours or 7 days. What "new" means: see "New only (R5)".
- R6 Applied/hidden: I can mark a posting as applied or hide it, so it never comes back in the list. An ad has three states and no others: available, Applied, Hidden. Marking needs a login, applying does not: see "Applied and hidden (R6)".
- R7 Original link: every posting links to the original ad on the company's careers site. Without a login the link is "Apply", with a login there is "Original ad" too (R6). If that link does not open the ad, it goes to the page of the ad on the job board
  (Squarepoint Capital, Form3 and Upsun, found on 28 December 2026 by checking all the 154 companies).
- R8 Needs review: a posting that the app cannot judge is not shown: its place or its role is not clear, or its analysis failed 3 times. The separate list for these postings is **not planned** (28 December 2026).
  Accepted downside: a good job among them is not on the site. In the trial it was 1 posting out of 100, with no place at all.
- R9 How JobFinder works: as a user I can open a page that explains the app in the simplest words possible, linked at the top of every page. See "How JobFinder works (R9)".
- R10 Location filter: for each search I choose one or more countries, or one or more cities, or all the allowed countries (R4). Countries and cities are never mixed in the same search. See "Location filter (R10)".
- R11 Freshness label: every posting shows when the app last checked that it is still on the company's job board, in days, never hours ("Checked today", "Checked 3 days ago"). It is green when the last scheduled sync of that company (07:00 or 19:00) worked, and a warning when it did not. So before 07:00 "Checked yesterday" is still green: nothing is late. Why: old or closed postings are a real problem on other job sites, so freshness is a reason to use this app. "Checked", not "updated": the company did not change the posting.
- R12 Waiting postings: a new posting is not shown until it is analyzed, because the filters cannot work without the analysis. The home page has a "Beta" label, and "How JobFinder works" explains it. The number of the waiting ones is not on the site.
- R13 Changed postings: when the text of an analyzed posting changes, the posting stays visible with its old verdict and a warning ("The text of this ad has changed, and the new one is not analyzed yet") until it is analyzed again. The user can check the original ad with one click (R7).
- R14 Posting page: when I click a posting, the first thing I see is a table with one row per filter: what I asked for, what the posting says, and where that comes from (see "Where a fact comes from"). So I understand at once why the posting matched. If the posting does not say it and the filter is weak, the row says so. The text of the ad comes after the table. The list keeps only the short card (R3), without sentences or explanations.
  This page and the home page are being redesigned ([roadmap](06-roadmap.md#v1-what-is-missing)). Decided so far: one table of the facts, the same for everybody, with the text under it. The comparison with my filters stays.
- R15 Contact: as a visitor I can open a "Contact" page, linked at the top of every page, with the email, LinkedIn and GitHub of who made the app (me).
  It must be online before the post on LinkedIn, so whoever arrives from there can reach me. The page is /contact.
- R19 First look: who opens the site understands in 10 seconds what it does and that it is real. See "First look (R19)".
- R20 One card for each job: many companies publish one ad for each place. The same job is one card, with a row for each place. See "The same job in many places (R20)".
- R21 List in pages: the jobs are shown 25 at a time, the newest first. If I open a job and go back, I find the same page, the same filters and the same point. See "The list (R21)".
- R16 Only allowed places: the site never names a place outside the allowed countries, in the list, on the posting page and in the filters.
  An ad for "London, Montreal, Singapore, Warsaw" says only "Warsaw (Poland)". The posting page says that other places were left out, without naming them, and hides the quoted sentences that name them.
  The text and the title of the ad stay whole, and so do the facts read by Claude: the places are left out only when they are shown.
  A town that the app does not know, in an ad that is also for other countries, is left out too: its country is shown anyway.
- R17 Login: I can log in with Google or GitHub, only to save my jobs and my filters. Without a login the whole site works as before. See "Login (R17)".
- R18 Privacy: a page in simple words says what is saved, why and for how long, linked at the bottom of every page. On the page of the account one button deletes everything.

## Filter logic
Every fact extracted from a posting has three states:
- YES: the posting states it (e.g. "0-2 years", "EU candidates welcome")
- NO: the posting states the opposite (e.g. "5+ years", "must live in NL")
- UNKNOWN: the posting does not say, or the extraction is not confident

### Where a fact comes from
Every fact that has its own filter (place, years, level, languages, relocation) is shown with its origin, always one short sentence.
Work mode and contract type are shown without it: they have no filter of their own, they are only information on the card.
If the text does not say the work mode but the job board does, the page of the job says that it comes from there.
The work mode still counts in one case: when I choose a city, the location filter looks at whether the job is remote (R10).
- Stated: the posting says it. The app shows the sentence copied from the ad (e.g. 2 years: "2+ years of experience with Java"), after checking that it really is there.
- Inferred: the posting does not say it directly. The app shows Claude's explanation (e.g. senior: leads the team and designs the architecture), marked as inferred, because it can be wrong.
- Not stated: UNKNOWN, with no sentence and no explanation.

### Filter modes
Location, years and relocation have three modes. For the level and the languages I only choose what I want ("Years and level" and "Languages: who sees what").
On the pages the modes have other words, because nobody knows what "weak" means: strict is "Hide jobs that don't say it", weak is "Show also jobs that don't say it",
off is "Don't filter". The filters in use say "At most 3 years" (strict) or "At most 3 years, or not stated" (weak). Here and in the code the short names stay.

| Mode   | YES  | NO       | UNKNOWN                               |
|--------|------|----------|---------------------------------------|
| Strict | pass | rejected | hidden, and the page says how many    |
| Weak   | pass | rejected | pass                                  |
| Off    | pass | pass     | pass                                  |

Years and level are two separate facts:
- Years: a fact, shown with the sentence copied from the ad. The main filter is a range, from a minimum to a maximum, both optional.
  If the ad gives no number, the years are UNKNOWN.
- Level (junior, mid, senior): always inferred by Claude from responsibilities, years and title together, and shown with its explanation. "Lead the team" or "design the architecture" means senior even without a number. The title alone counts little, because the names of the internal levels mislead ("Engineer III" is often senior). If the ad does not say the level and there are only the years: 0-2 is junior (so "2+ years" is junior), 3-5 is mid, more is senior.

### Years and level (decided)
- For the level I only choose junior, mid and senior, and I see the ads with one of them. No level chosen: the filter is off.
  Why no mode: Claude always estimates the level (100 ads out of 100 so far), so strict and weak gave the same result.
  In the rare case where the level is missing, the ad is shown.
- The level is a filter (e.g. junior and mid). When I also filter by years, it counts only for the ads that do not say the years:
  if the years are there, they decide.
  Example: an ad that asks for "2+ years" but is read as SENIOR passes with "max 3 years".
  Why a filter: half of the ads do not say the years (51 of the 97 in the trial, 37 of them senior), and the level is the only way to judge them.
  Why the years win: they are a fact copied from the ad, the level is an estimate that changes. Mozilla has the same ad in 7 countries:
  read SENIOR 3 times and MID 4 times, while the years are always 4.
  The level is always on the card, so I can see when it does not agree with the years.
  Rejected: a level filter on all the ads (an estimate would hide ads whose years are right) and no level filter (all the seniors that
  do not say the years would stay: 37 of the 65 jobs shown with "max 3 years").
  What follows: with the years in strict mode the level has nothing to do, because the ads without years are already hidden.
- Without a filter on the years (off, or no years chosen) the level counts for all the ads.
  Why: otherwise nothing would judge an ad that says "8+ years", and it would pass even with "junior".
- The years are a range, not only a maximum. The minimum is optional and empty at the start. Today I need the maximum,
  and as a mid developer I will use the minimum too, to leave out the roles that are too junior.

### What strict does when the ad does not say it (decided)
- The posting is hidden, and the page says how many are hidden and for which filter ("51 do not say the years of experience").
  Why: I never lose postings without knowing it.
  Rejected: moving them to "needs review" (with one strict filter it would get 51 postings, and it would mix "the ad does not say it"
  with "the app cannot tell") and hiding them without a word.
- Only the postings that miss nothing but this information are counted: one that another filter rejects is not. So the number says what
  I can get back with weak. A posting that misses two facts counts for both filters, and once in the total.

### Languages: what the data says
- Of the 97 postings, 71 say nothing about languages. I searched their texts: none of them asks for another language anywhere.
- The rule (28 December 2026):
  1. If the ad asks for one or more languages, all the mandatory ones count. If a sentence asks for the CV or the application in a language, that one counts too.
  2. If the ad does not ask for any language, the language is the one the ad is written in, English included. It is inferred, with the explanation, and the page
     of the job says so.
  3. The languages that are only nice to have do not count.

  Why: a company that wants another language usually writes it, and with the filter on strict the ads where English is enough disappeared (71 of 97).
  Rejected: "an ad written in English does not ask for English", the rule until then. It is true to the letter, but it hid good ads.
  Accepted downside: an ad in English that forgets to say that it wants German passes for who speaks only English.
- What follows: after an ad is read with this rule it always has a language, stated or inferred, so the filter needs no mode.
  The ads read before keep their old answer until they are read again.

### Languages: who sees what
- I only choose the languages I speak, and I see the ads for which they are enough. No language chosen: the filter is off.
  Why no mode: an ad always has a language, stated or inferred, so strict and weak gave the same result. Off is the same as choosing none.
- In sight there are only English, German, French, Spanish, Italian and Dutch. The others are in the menu "More languages", with a search.
  A chosen language is always in sight. Why: 27 languages in a row are hard to read, and most people need only the first ones.
- An ad that asks for German and English is hidden to who speaks only English: all the languages are needed.
- An ad that accepts one or the other ("English or German") is shown to who speaks one of them.
  The choice is read in the sentence copied from the ad, when it names the languages in English. Otherwise all of them are needed.
- An inferred language counts like a stated one.
- In the rare case where the language is not stated, the ad is shown.

### Modes at the start
Location strict, years weak, relocation off. A filter without a value (no years, no level, no languages)
hides nothing. Relocation has no value to choose, so it is off until I turn it on: it depends on where I live.

Rejected postings are not shown at all: the app never shows a posting to say "this is not for you because...". The reason of a verdict (R3) is for the postings I do see.

Every filter with a mode starts with the one set by the app, and the user can switch it to any of the three (location has no off).
Filters saved when the level and the languages had a mode still have it. If it was off the filter stays off, otherwise it is ignored.
The filters are saved in the browser of the visitor, or in the account after a login (R17).

## Location filter (R10)
- With a country: every job that can be done from there, so also the ones open to the whole EU. Strict and weak change nothing.
- With a city, always shown: the ads that name it, and the remote jobs that can be done from its country or from the whole EU,
  because I can do them living there.
- Strict and weak decide only for the ads that are not remote (or do not say it) and name the country but no city: "Spain", in an office,
  could be Madrid or Barcelona. Strict hides them and says how many, weak shows them. The same holds for "Europe" when the job is not remote.
  Location starts in strict mode.
  Why: 47 of the 97 postings name no city, and 40 of them are remote. A filter that looks only for the name of the city would lose
  almost all the remote jobs (Madrid: 1 job instead of 17).
  Rejected: always showing the ads with only the country (the office may be far away) and moving them to "needs review" (one more list to check).
- Location is the only mandatory filter, so it has no off mode: "All countries" is the widest choice, with the countries named under it.
- One posting can list several cities: one of mine is enough.
- The same city can have different names (e.g. Munich / München): the analysis saves the English name, so the filter compares only that.
- The cities I can choose are a fixed list in the code, with their country: the app must know that Madrid is in Spain to find the remote jobs.
- If the location is unclear the posting is saved, the analysis looks for the place in the full text, and if it is still unclear the
  posting is not shown (R8), whatever the filters are.
- Lever also sends the country code and the work mode (remote, hybrid, onsite) as separate fields. The country code is used
  to filter the places during the sync (rule in 04-domain-model.md), but it is not saved. The work mode is saved, and used only when
  the text of the ad does not say it ([rule](04-domain-model.md#rules)).

## How JobFinder works (R9)
One page, as easy to understand as possible, with as few words as possible: short sentences, no technical words, an example instead
of a definition. If a sentence can go without losing anything, it goes.
It takes the place of the page "How filters work", which explains only the filters. It is linked at the top of every page.
At the top, as long as the app is in beta: a "Beta" label and one line that says it openly:
"New jobs are collected every day, but for now they wait to be read, so you do not see them yet."
The label is there while the automatic reading is off. With the three services it has its own setting in the site (jobfinder.beta): to change by hand when the automatic reading (jobfinder.analysis.automatic, in the reading) is turned on.
What it says, in this order:
1. Where the jobs come from: directly from the job pages of the companies, not from other job sites. Only developer jobs, only in the
   countries where an EU citizen needs no visa.
2. How often they are updated: every day at 07:00 and 19:00 (Berlin). New jobs are added, closed ones disappear. What "Checked today" means (R11).
3. What the AI does: it reads each ad once and takes out the facts (years, level, languages, place...). Stated, inferred and not stated.
4. What the AI can get wrong, said openly: the level is an estimate, and the same ad can be read as mid or as senior; an ad that contradicts
   itself can be misread. So every fact that has its own filter shows where it comes from, and the original ad is one click away.
5. How the filters work: one line, then a table with one row for each filter that has a mode, then the level and the languages in a few points. For strict, weak and off it says what happens to the ad
   and why, with a real example. The rules of each filter that are on the page today become part of the table, or go.

The line and the table:

An ad that matches your filters is shown. An ad that says the opposite is hidden. For location, years and relocation you also choose what happens to the ads that do not say it.

| Filter | Example | Hide jobs that don't say it (strict) | Show also jobs that don't say it (weak) | Don't filter (off) |
|---|---|---|---|---|
| Location | You choose Madrid. The ad says only "Spain", in an office | Hidden: it could be Barcelona | Shown: it could be Madrid | Choose "All countries" |
| Years | You choose at most 3. The ad does not say the years | Hidden: it could ask for 8 | Shown: it could ask for 2 | Shown, even if the ad asks for 8 |
| Relocation | You would move there. The ad does not say if you can | Hidden: it could want somebody who already lives there | Shown: it could be fine | Shown, even if the ad wants somebody who already lives there |

The points on the level and the languages: choose none to see all the jobs; choose junior and you see the jobs that the AI estimates as junior;
choose the languages you speak and you see the jobs for which they are enough; "English and German" needs both, "English or German"
only one; if the ad does not ask for a language, the AI takes the one it is written in.

An ad with no level or no language at all is shown. It is so rare that the page does not talk about it.

Two more notes: with Madrid you also see the remote jobs you can do from Spain, and if you choose the years too, the level counts only
for the ads that do not say the years.

What the page says must be true on the day it is online: if a rule changes (times, filters, known mistakes), the page changes with it.
The times of the updates and the Beta label are read from the settings, so they cannot be wrong. The rest is text, to change by hand.

## First look (R19)
- Under the title: "AI reads every job ad in full, so you only see the ones that really match you."
- Then how much the app works: "12,000+ openings from 150+ tech companies, scanned twice a day". The numbers come from the last sync of each company,
  rounded down, so they never say more than the truth. Before the first sync there is no line.
- Then how many jobs are shown, and "Beta". Not how many wait to be read: who does not know the app reads it as unfinished work.
- The cards show only what the ad says. "Not stated" is on the page of the job, where the visitor looks for the details.
- The page of a job compares the ad with the filters only if there are filters. Without them it has two columns: the fact, and the sentence of the ad that says it.
- "Last 24 hours" is hidden while the new jobs are not read on their own, because it would always be empty.
- At the bottom of every page: who made it and the link to the code.
- A wrong address or an error has a page of the site, which needs neither the database nor the login.
- A shared link has a title, a description and a picture.

## The same job in many places (R20)
- Now it holds for the ads of one job board. With the new job boards, the same job found on two of them will be one card too ([roadmap](06-roadmap.md#v1-what-is-missing)).
- Same job: same company, same title and at least half of the technologies in common. The title alone is not enough: MongoDB has four different jobs called "Senior Software Engineer".
- The card shows what is the same everywhere. Each row has the place, what is different there (for example "Hybrid"), the original ad, Apply and Hide.
- The level is one for the whole job, because it is an estimate and it can change from one ad to the other: the most frequent, and the highest if two are equally frequent.
  The filter and the page of each ad use the same one.
- Apply and Hide are for one place only. The other places stay in the list, so no job is lost.
- If the ads name the same places ("Spain, Portugal or Greece" in all three), the row has the place of the job board.
- The filters look at each ad, and the card has only the places that pass. The numbers count the jobs, not the ads: a job in 8 places counts once.
- My jobs and the page of a job are still about one ad.

## The list (R21)
- 25 jobs in a page. The number at the top still counts all of them.
- The page is in the address (`/?days=7&page=3`), and nothing about it is kept by the site. So "back" returns to the same point, and a link can be shared.
  Rejected: a button "Show more" that adds jobs to the same page. After going back the list would start again from the first 25.
- A page that does not exist any more opens the last one. New filters start again from the first page.
- After Apply, Hide or Undo the list opens at the page that has that job.
- Why it was needed: with 2,000 made-up jobs, one page with all of them took 3.9 seconds on a machine as small as the one online, and 13 on my PC. With 25 it takes 0.4 and 0.1.
  Part of it was a check that Spring made on every link of the page, now off (`spring.web.resources.chain.enabled`).
- The list looks at its own width, not at the screen, so it can also be a column next to the open ad.

## Login (R17)
- Only Google and GitHub. JobFinder has no passwords.
- The same verified email on Google and GitHub is the same account. On GitHub only the main email counts, and only if it is verified.
  Without a verified email the login is refused, and the page says why.
- The login lasts 30 days from the last visit, also through the updates of the site. The logout and the deletion of the account hold at once on every device.
- Filters: an account without filters takes the ones of the browser at the login. After that the account always wins, on every device.
  After the logout the browser has the filters it had before.
- Without the keys of Google and GitHub there is no login: "Apply" is only a link to the ad, and "Hide" is not shown.
- If Google or GitHub do not answer, or the visitor cancels, the page says that nothing was saved, and the rest of the site works.
- Two accounts with different emails cannot be joined.

## Applied and hidden (R6)
- "Apply" opens the original ad in a new tab. Nobody needs a login for it.
  - With a login the same click also marks the job as applied. In the list one line stays in its place: "Marked as applied. Did not apply?" with "Undo".
  - Without a login it saves nothing. "Log in to keep track of your applications" is written once, at the top of the list and of the page of a job.
- "Original ad" opens the ad without marking it. It is there only with a login: without one it would do the same as "Apply". Exception: a closed job has no "Apply", so there it stays for everybody.
- "Hide" needs a login. Who clicks it without one reads why next to the button, and can log in from there. After the login the job is already hidden, and the list is where it was.
  Why: before, the click opened the login page at once, without a reason.
- A marked job leaves the list. The line with "Undo" stays until the next page.
- "My jobs" has the two lists, Applied and Hidden, with the closed jobs too, and "Undo" on each one. The hidden jobs that are still open have "Apply" too.
- One state for each job, and no others will come ("interview" or "rejected"): the app helps to find the jobs, it does not follow the applications. Applied takes the place of Hidden. An applied job has no "Apply" and no "Hide", only "Undo": hiding it would lose the date of the application.
- Only that ad is marked. The other ads of the same company with the same title stay in the list: after an application they say
  "You applied to a similar job here", with the date. After a "Hide" they say nothing.

## New only (R5)
Decided: "new" means found recently by the app (first_seen_at), in the last 24 hours or 7 days.
Why: 274 open postings have a published date of more than a year ago, because companies reuse old ads. With the published date
those jobs would never look new, and I would lose them.
Exception: for a company just added to the list the published date counts. Its first sync finds all its postings on the same day,
so otherwise they would all look new.
Rejected: the published date for everybody (it loses the reused ads).
The card shows the published date, and also the day the app found the job when that is the date that counts.
