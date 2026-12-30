# Requirements (v1)

## User stories
- R1 Filters: five, always in sight in one row: where, level, languages I speak, work mode, relocation. One rule for all: if I choose something I see only the jobs that say it. See "Filter logic". Filters for agencies, freelance and on-call are not planned.
- R2 Preferences: **not planned** (28 December 2026). It was an order of the postings by preferences (tech stack, hybrid/remote, product company). The newest come first, for everybody.
- R3 Quick summary: every job in the list is a low card: title, company, place, and one line with level, years, languages, work mode and the label of the relocation. At least 6 fit in a window.
  What the ad does not say is not on the card, and neither are the technologies: both are in the ad next to it (R14).
- R4 One place: I search all the allowed countries in one place, software developer roles only. Allowed countries: where an EU citizen needs no visa (the EU, Norway, Iceland, Liechtenstein, Switzerland). Not the UK. The only mandatory filter is location.
- R5 New only: I can see only the postings that are new in the last 7 days or 24 hours. What "new" means: see "New only (R5)".
- R6 Applied/hidden: I can mark a posting as applied or hide it, so it never comes back in the list. An ad has three states and no others: available, Applied, Hidden. Marking needs a login, applying does not: see "Applied and hidden (R6)".
- R7 Original link: every ad links to the original one on the company's careers site. Without a login the link is "Apply", with a login there is "Original ad" too (R6). If that link does not open the ad, it goes to the page of the ad on the job board
  (Squarepoint Capital, Form3 and Upsun, found on 28 December 2026 by checking all the 154 companies).
- R8 Needs review: a posting that the app cannot judge is not shown: its place or its role is not clear, or its analysis failed 3 times. The separate list for these postings is **not planned** (28 December 2026).
  Accepted downside: a good job among them is not on the site. In the trial it was 1 posting out of 100, with no place at all.
- R9 How JobFinder works: as a user I can open a page that explains the app in the simplest words possible, linked at the top of every page. See "How JobFinder works (R9)".
- R10 Location filter: for each search I choose one or more countries, or one or more cities, or all the allowed countries (R4). Countries and cities are never mixed in the same search. See "Location filter (R10)".
- R11 Freshness label: every posting shows when the app last checked that it is still on the company's job board, in days, never hours ("Checked today", "Checked 3 days ago"). It is green when the last scheduled sync of that company (07:00 or 19:00) worked, or when it was checked today anyway. It is a warning (orange) when that sync did not work and today nobody could check it. So before 07:00 "Checked yesterday" is still green: nothing is late. Why: old or closed postings are a real problem on other job sites, so freshness is a reason to use this app. "Checked", not "updated": the company did not change the posting.
- R12 Waiting postings: a new posting is not shown until it is analyzed, because the filters cannot work without the analysis. After a download it takes one or two hours. The number of the waiting ones is not on the site.
- R13 Changed postings: when the text of an analyzed posting changes, the posting stays visible with its old facts and a warning ("The company has changed this ad, and the AI has not read the new text yet") until it is analyzed again. The user can check the original ad with one click (R7).
- R14 The ad: one block, the same next to the list and on a page of its own (/postings/...). See "The ad (R14)".
- R15 Contact: as a visitor I can open a "Contact" page, linked at the top of every page, with the email, LinkedIn and GitHub of who made the app (me).
  The page is /contact.
- R19 First look: who opens the site understands in 10 seconds what it does, and feels calm: no negative words and no big words. See "First look (R19)".
- R20 One card for each job: many companies publish one ad for each place. The same job is one card, and its places are in the ad. See "The same job in many places (R20)".
- R21 List and ad: the list on the left, the ad on the right, on a computer. 25 jobs in a page, the newest first (with a city, first the ones there). See "The list (R21)".
- R22 Computer first: people use the site from a computer. On a phone it must only not break: there is the list, and a job opens its own page.
- R23 Feedback: "Feedback" at the top of every page, and "Something wrong? Tell me" at the bottom of every page and of every ad, open a short form: "What happened, or what would you like?" and, only for who wants an answer, the email. The page the visitor came from is saved on its own. See "Feedback (R23)".
- R16 Only allowed places: the site never names a place outside the allowed countries, in the list, on the posting page and in the filters.
  An ad for "London, Montreal, Singapore, Warsaw" says only "Warsaw (Poland)". The ad says that other places were left out, without naming them, and hides the quoted sentences that name them.
  The text and the title of the ad stay whole, and so do the facts read by Claude: the places are left out only when they are shown.
  A town that the app does not know, in an ad that is also for other countries, is left out too: its country is shown anyway.
- R17 Login: I can log in with Google or GitHub, only to save my jobs and my filters. Without a login the whole site works as before. See "Login (R17)".
- R18 Privacy: a page in simple words says what is saved, why and for how long, linked at the bottom of every page. On the page of the account one button deletes everything.
- R24 Light or dark: a small button at the top right of every page switches between light and dark. If I never touch it the site follows my device. If I use it, the browser remembers my choice, without a login. See "Light or dark (R24)".
- R25 Lists for search engines: a list with an address of its own, that a search engine can show. For example /jobs/berlin. See "Lists for search engines (R25)".

## Filter logic
New rules of 28 December 2026. They take the place of the three modes (strict, weak, off) and of the filter on the years.

**One rule: if I choose something, I see only the jobs that say it.** If I choose nothing in a filter, it hides nothing.
Why: "If the ad doesn't say it" was a second question for each filter, and nobody understood it. Who asks for remote jobs wants jobs that say they are remote.
A good job whose ad says nothing is not lost: above the list one line says how many there are and what they don't say ("34 more jobs don't say the work mode. Show them").
A click adds them at the end of the list, under their own title. They are not in the number at the top, and new filters start again without them.
A job that says something else (hybrid, when I ask for remote) is not among them. The same holds for a city, when the ad names only the country.
An ad that contradicts itself is shown with both answers ("The ad is not clear", below): nobody knows which one is right, and a good job must not be lost.


| Filter | Choices | Which jobs I see |
|---|---|---|
| Where | all countries, some countries, some cities | see "Location filter (R10)" |
| Level | junior, mid, senior | the ones with one of these levels, so "Mid or Senior" is there with both. The level always counts, whatever the years say |
| Languages I speak | 27 languages | the ones for which my languages are enough |
| Work mode | remote, hybrid, office | the ones that say it, in the text or in the form of the job board |
| Relocation | one button, "Relocation welcome" | only the ones with that label: see "Relocation" |

- The list changes as soon as I choose, without a button. The choices are saved in the browser, or in the account after a login (R17).
- The filters are also in the address, so each tab keeps its own, and a link sent to somebody opens the same list. The saved ones are the last chosen in any tab, for who opens the site without them.
  Why: with one cookie for all the tabs, a choice in the second one changed the jobs of the first at the next click, without saying it.
- "Last 7 days" stays as it is when a filter changes.
- Rejected jobs are not shown at all: the app never shows a job to say "this is not for you because...".
- The filters saved before the change still work. The years and the mode of the location are ignored. Relocation: strict is the button "Relocation welcome", weak means nothing. A level or a language whose filter was off stays off.

### Relocation
Decided on 30 December 2026. There were two choices in a menu, and nobody understood the difference.
- Two labels, in the list and in the ad. In the ad the sentence that says it is under the label.
  - "Relocation welcome": the ad talks about moving there, or about a visa ("We support relocation to Paris", "Based in Berlin or ready to relocate").
  - "Must already live there": the ad says it ("You must be based in France").
- "Work from anywhere" and "we hire globally" are not "Relocation welcome". They say where one can work, not that the company welcomes who moves.
  Until then they were together: 645 jobs had "Open to relocation", and most of them said only that.
- One button, "Relocation welcome", shows only the jobs with that label. The label, the button and the page /jobs/relocation ask the same rule (`Moving`), so they always show the same ads.
- The rule reads the sentence already saved with the ad, each time the list is read. Nothing is saved again, so a change of the rule holds at once for all the ads, and going back to the version before too.
- No label if the help is perhaps not for this job ("for certain roles we can help with relocation"), if the ad says no ("we are unable to sponsor visas"),
  if Claude guessed it (there is no sentence to show), or if the sentence names a place outside our countries (it is never shown, and the help could be only for there).
  Accepted downside: some ads that offer help have only a guess saved, and lose the label. They are in the line "jobs don't say if you can relocate".
- An ad that offers a visa and wants people based in the country is "Relocation welcome": who needs a visa does not live there yet.
- Who had saved "Only jobs open to relocation" finds the button on. "Hide jobs for people already living there" alone means nothing now: the label says it, and no job is hidden.
- Rejected: a menu "I live in". It would ask everybody a question to take away 4 jobs of 100, and some ads say it only as a wish.

### Years and level
- Years: a fact, copied from the ad. They are always in the table of the ad, also when the ad does not say them ("Years: Not stated"). There is no filter on them.
- Level (junior, mid, senior): estimated by Claude from responsibilities, years and title together, and shown with its explanation. "Lead the team" or "design the architecture" means senior even without a number.
  The title alone counts little, because the names of the internal levels mislead ("Engineer III" is often senior). If the ad does not say the level and there are only the years: 0-2 is junior (so "2+ years" is junior), 3-5 is mid, more is senior.
- Two levels, "Junior or Mid" or "Mid or Senior", only when a person who reads the whole ad would have the same doubt, and only next to each other. Work that is clearly for a senior stays Senior,
  also if the ad asks for 3 years. Why: one level alone hid the job from half of the people it could be for. Too many doubts would make the filter useless: in the trial they are 27 ads of 200.
  A title that names both, like "Mid/Senior Backend Engineer", always counts for both: the company says it (30 December 2026).
- Why the level and not the years: half of the ads do not say the years (51 of the 97 in the trial), and all of them have a level.
  With all the old ads read (29 December 2026): 1,065 jobs of 2,384 do not say the years (45%), and 37 have no level.
  Until 28 December 2026 there was a filter on the years too, and they won over the level. Two filters on the same question were hard to explain.
  Accepted downside: the level is an estimate, and it can be wrong for an ad that says the years. Both are on the card, so I can see when they do not agree.

### Languages: what the data says
- What an ad asks for:
  1. If the ad asks for one or more languages, all the mandatory ones count. If a sentence asks for the CV or the application in a language, that one counts too.
  2. If the ad does not ask for any language, the language is the one the ad is written in, English included. It is estimated, and the ad says so.
  3. The languages that are only nice to have do not count.
  4. If an ad in French, German or Spanish asks only for English, and never speaks of its own language, that one counts too (30 December 2026). Who writes "Anglais courant" in an ad in French takes French
     for granted, and who speaks only English cannot do the job. The ad says why: "The ad asks for English and is written in French."

  Why: a company that wants another language usually writes it. Of the 97 ads of the trial 71 say nothing about languages, and none of them asks for another one anywhere.
  Accepted downside: an ad in English that forgets to say that it wants German passes for who speaks only English.
- An ad that asks for German and English is hidden to who speaks only English: all the languages are needed.
- An ad that accepts one or the other ("English or German", "Ukrainian/Russian") is shown to who speaks one of them. In "German/English, both fluent" all of them are needed.
  The choice is read in the sentence copied from the ad, when it names the languages in English. Otherwise all of them are needed.
- In sight there are only English, German, French, Spanish, Italian and Dutch. The others are in the menu "More languages", with a search.
  A chosen language is always in sight.

### Where a fact comes from
Every fact has three states, and the table of the ad (R14) shows which one it is:
- Stated: the ad says it. Under the answer there is the sentence copied from the ad, after checking that it really is there.
- Inferred: the ad does not say it directly. Under the answer there is "Estimated by AI" and Claude's explanation, because it can be wrong.
- Not stated: no answer and no guess.

If the text does not say the work mode but the job board does, the ad says that it comes from there.

### "The ad is not clear"
Decided on 29 December 2026: a wrong fact is worse than no fact. If an ad says two things that cannot both be true, JobFinder does not choose.
- Example: the job page says "Hybrid", and the text says "This is a fully remote role". The table of the ad says "The ad is not clear", and under it what the job page says and what the text says,
  each one with its sentence. In the list there is a yellow label, "Work mode not clear".
- Only for work mode, languages and relocation (which then has no label, and is not among the jobs of its button). Two places are both kept, and two levels are "Mid or Senior".
- Only when a person who reads the whole ad would have the same doubt. If the text explains the word of the job page, there is no doubt: "On site" on the page and "3 days in the office, 2 at home"
  in the text is hybrid. The text weighs more than the job page.
- The job passes the filters of both answers, and the line "jobs don't say the work mode" does not count it.
- In a job with many places the label is on the job if all its ads are not clear, otherwise on the places that are not.
- Rejected: the value of the job page or of the text, always (it is wrong in some ads, and nobody notices), and "Not stated" (it is not true, and the filters would hide the job).

## Location filter (R10)
- With a country: every job that can be done from there, so also the ones open to the whole EU.
- With a city: the ads that name it, and the remote jobs that can be done from its country or from the whole EU,
  because I can do them living there.
- An ad that is not remote (or does not say it) and names the country but no city is among the ones that "don't say the city" ([filter logic](#filter-logic)): "Spain", in an office, could be Madrid or Barcelona. The same holds for "Europe".
  A city outside our countries does not count: "San Francisco or Europe" does not say which city in Europe.
  Why the remote jobs too: 47 of the 97 postings name no city, and 40 of them are remote. A filter that looks only for the name of the city would lose
  almost all the remote jobs (Madrid: 1 job instead of 17).
- "All countries" is the widest choice, with the countries named under it.
- One posting can list several cities: one of mine is enough.
- The same city can have different names (Munich, München, Monaco di Baviera): the app recognises them all and compares one number for each city. In doubt the job is shown ([cities](09-cities.md)).
- I can choose every city that has open jobs, with a search in English, "Milan, Italy". The main cities stay in a list. The app knows the country of each city, to find the remote jobs.
- If the location is unclear the posting is saved, the analysis looks for the place in the full text, and if it is still unclear the
  posting is not shown (R8), whatever the filters are.
- Lever also sends the country code and the work mode (remote, hybrid, onsite) as separate fields. The country code is used
  to filter the places during the sync (rule in 04-domain-model.md), but it is not saved. The work mode is saved, and used only when
  the text of the ad does not say it ([rule](04-domain-model.md#rules)).

## How JobFinder works (R9)
One page, as easy to understand as possible, with as few words as possible: short sentences, no technical words, an example instead
of a definition. If a sentence can go without losing anything, it goes.
It is linked at the top of every page ("How it works").
At the top, as long as the app is in beta: a "Beta" label and one line: "JobFinder is new. If something looks wrong, tell me: I fix it." It opens "Feedback" (R23).
The label stays after v1 is closed. It has its own setting in the site (`jobfinder.beta`), to turn off by hand.
It speaks to who looks for a job, not to a technical person, and it can be read in about a minute. What it says, in this order:
1. The three promises: "One place", "Filters that work", "No surprises".
2. Why these filters are different, the most important part: for each filter what other sites do and what we do, with a short example. No other site is named.
   Then the one rule: I see only the jobs that say what I chose, and the others are one click away.
3. Where the jobs come from, when we check them, and what an orange date means (R11).
4. What the AI can get wrong, said openly: the sentence of the ad when there is one, "Estimated by AI" and "Not stated". The page also says that a sentence with a place outside our countries is left out (R16).
5. Apply and hide (R6).

What the page says must be true on the day it is online: if a rule changes (times, filters, known mistakes), the page changes with it.
The times of the updates are read from the settings, so they cannot be wrong. The rest is text, to change by hand.

## First look (R19)
- The problem to say: who looks for a developer job visits too many sites, the filters do not work (ask for junior, get senior) and many ads are not clear.
- At the top "JobFinder" is small, on the left, and goes to the home page, with "Beta" next to it. On the right: How it works, Feedback, Contact, Log in (My jobs and Account after a login), then the button for light or dark (R24).
- The big sentence: "Spend your time applying, not scrolling." Under it: "We read developer job ads all over Europe and show you only the ones that fit you."
- Under them an example, not a promise: who arrives must see in 5 seconds that these filters are different. "What other job sites show you": "Software Engineer, Warsaw". "What the ad really asks for": "Senior", "Polish, C1", "Freelance contract".
  It is the ad of RTB House (/postings/1075), but its words are fixed in the page, so they stay when the ad closes. No other site is named.
- All of this is only for the first visit: it goes away with the first filter or with the X, the browser remembers it (cookie `welcome`), and the list goes up.
  An address that has filters does not show it.
  With a menu of the filters open it waits until the menu closes, or the menu would move away from under the mouse.
- Next to the filters, always: "These filters read the whole ad, not just the title. See the difference". Easy to see at the first visit, small after. It opens the part on the filters in How it works.
- After a login the big sentence, the line under it and the example are gone: there are only the bar at the top, the filters and the list. Who has an account knows them already.
- The only number is how many jobs I see. "updated today" is next to it only if it is true: at least 9 jobs out of 10 were checked today.
  Rejected: "12,000+ openings from 150+ tech companies". It is about the app, and the visitor looks for their jobs.
- "Last 24 hours" was hidden until the new jobs were read on their own, because it would always be empty. It has nothing to do with the "Beta" label.
- At the bottom of every page: who made it and the link to the code.
- A wrong address or an error has a page of the site, which needs neither the database nor the login.
- A shared link has a title, a description and a picture.

## Light or dark (R24)
Decided on 29 December 2026. How it is made, and what was rejected: [tech stack](05-tech-stack.md#light-or-dark-the-button-29-december-2026).
- A small button at the top right of every page, also on the pages of the errors. With the light it shows a moon, with the dark a sun: the drawing is what a click gives.
- Who never clicks it sees the site light or dark like their device, as before, and it changes when the device changes.
- A click is remembered by that browser for the next visits, without a login, and it wins over the device. The other open tabs of the site change too.
  It is not in the account: another browser, or the phone, has its own choice.
- A page never opens with the wrong colors and then changes.
- The choice stays in the browser and is never sent to the site. The Privacy page says it (R18).
- Without scripts the button is not there, and the site follows the device.
- With the keyboard it comes after the links, and a screen reader says "Dark theme", on or off.
- On a phone it stays at the top right, on the line of the name, and the links are under it.

## The ad (R14)
- Title, company, place, when it was checked and published, then Apply and Hide. "Found" would be there only without "Published", and every ad has it: so it is not shown.
- The place says "anywhere in the EU" without the other countries of the EU: some ads name twenty. A country outside the EU stays ("anywhere in the EU, Switzerland"),
  and so do the cities with their own country: "Berlin (Germany) or anywhere in the EU".
- "Summary": the facts two by two, one in a line if there is no room, the same for everybody: level, years, programming language, languages, work mode, relocation, contract. Under each answer, small, the sentence it comes from.
- What the ad does not say is together in one line, "Not stated: programming language, work mode, contract". Only the years always keep their place, because almost half of the ads do not say them.
- A fact on which the ad contradicts itself says "The ad is not clear", with both sentences ([the rule](#the-ad-is-not-clear)).
- Programming language: only the ones the candidate must know, with the years if the ad asks for them ("Java, 3+ years", "Java or Kotlin"). A language that is only a plus is not there.
  Example: "Java Software Engineer" at Pure Storage asks for "a modern backend programming language (Java is preferred, Python/Go nice to have)". Java is not required, so by the rule the line says "Not stated: programming language".
  It is only shown: there is no filter on it, and no job is hidden because of it ([the rule](04-domain-model.md)).
- Then the technologies, all of them. Then "Full ad", with the whole text.
- "Summary" and "Full ad" can be closed. The first time they are open, then the browser remembers the choice for every ad (cookie `closed-parts`). Why: the ad was long to scroll.
- Apply and Hide are never inside a part that closes, and they stay at the top while the ad scrolls.
- It is not compared with my filters: the list already has only the jobs that pass. Decided on 28 December 2026, after a first idea to keep the comparison.
- A job in many places has "Apply: choose one of 8 places", closed. Inside there is one row for each place, with its own Apply and Hide. A fact that changes from one place to the other says "Depends on the place", and is on the rows.
- On its own page there is one ad, with its place, and the links to the other places. Above it, "See all the developer jobs in Europe":
  who comes from a link to one ad did not see that there are others.

## The same job in many places (R20)
- It also holds for the same job found on two job boards of the same company: it is there once ([rule](04-domain-model.md#rules)).
- Same job: same company, same title as the visitor sees it (without "(m/f/d)") and at least half of the technologies in common. The title alone is not enough: MongoDB has four different jobs called "Senior Software Engineer".
- The card says "8 places", and what is the same everywhere. The places are in the ad, each one with what is different there, Apply and Hide.
- The level is one for the whole job, because it is an estimate and it can change from one ad to the other: the most frequent, and the highest if two are equally frequent.
  "Mid or Senior" counts as an answer of its own, between Mid and Senior.
  The filter and the page of each ad use the same one.
- Apply and Hide are for one place only. The other places stay in the list, so no job is lost.
- "Hide all" hides with one click all the places I see in the ad, and its Undo brings them all back. The places that my filters leave out are not touched, because I did not see them.
- If the ads name the same places ("Spain, Portugal or Greece" in all three), the place is the one of the job board.
- The filters look at each ad, and the card has only the places that pass. The numbers count the jobs, not the ads: a job in 8 places counts once.
- My jobs and the page of a job are still about one ad.

## The list (R21)
- On the right of each card how old the job is: "Today", "Yesterday", "3 days ago", "2 weeks ago". With the mouse on it, the whole date.
  It counts from the day that gives the order of the list: when the ad was published, or when we found it if it was new for us later. So the ages always go from the newest to the oldest.
- Titles are shown without "(m/f/d)", "(all genders)", "H/F" and the like, with or without brackets. Nothing else is taken away, and the database keeps the title of the company.
  Tried on the 3,835 real titles of 28 December 2026: 339 change. "(human)" stays, because it is a word and not a code.
- On a computer there are two columns, and each one scrolls on its own. The first ad is already open. A click anywhere on a card opens its ad on the right without loading the page again.
- The address changes with the open job (`/?days=7&page=3&job=1234`), and nothing about it is kept by the site. So "back" works, and the link can be sent to somebody:
  it opens the job also if their filters would hide it. A job that is not in the list opens anyway.
- With a city chosen the jobs there come first, the newest before, then the remote ones that name the city, and then the other remote ones. At the top: "308 jobs: 2 in Leuven, 306 remote".
  Why: in a small city almost all the jobs are remote, and by date the two that are there were lost among them. Accepted downside: an ad of some months ago can be the first.
  "There" is in an office, hybrid, or without a work mode in the ad. A remote job counts as remote also if the ad names the city, as in the page of a city (R25).
  It is only higher in the list: in some cities, like Bologna, only remote jobs name the city, and they were lost among 300.
- 25 jobs in a page. The number at the top counts all of them. New filters start again from the first page.
  Rejected: a button "Show more" that adds jobs to the same page. After going back the list would start again from the first 25.
- After Apply or Hide there is one line to undo it where the card was, and the next job is open.
- With the keyboard: Tab goes to the cards, the arrows from one to the other, Enter opens the ad and goes there, Esc goes back to the card.
  A menu of the filters, and the box of "Hide" without a login, closes with Esc and when Tab goes out of it: open, it covers the first jobs of the list.
- In a window narrower than two columns there is only the list, and a card opens the page of the ad.
- The browser keeps the scripts and the styles for a year, and does not ask for them again on every page. Their address has a number made from what is in them
  (`/jobs.js?v=1a2b3c4d`): when a file changes its address changes too, so a page never runs with the scripts of an older version.
- Fast also with many jobs: with 2,000 made-up jobs, one page with all of them took 3.9 seconds on a machine as small as the one online. With 25 it takes 0.4.
  The open jobs are the same for everybody, so they are read from the database once and kept for 30 seconds: a new job can appear 30 seconds later.
  Since 30 December 2026, after the 30 seconds the site only asks the database if something changed (7 ms), and reads the jobs again only then. With few visitors almost each of them
  was the first after 30 seconds, and waited for it: with 2,858 made-up ads the home page took 309 ms and now 36, with 6,973 ads 473 and now 74.
  Rejected: reading them every 20 seconds in the background. It was as fast, but the memory went up to 972 MB of 1,024 also without visitors.
  The jobs chosen by the filters are kept too, for who has no marks: the last 30 lists, for 30 seconds at most, and never after a job changed. To open an ad next to the list
  only its own job is compared with the filters.
- After an update of the site the new copy opens its own pages for a while before it gets visitors, because Java is slow at the start.

## Lists for search engines (R25)
Decided on 29 December 2026: search engines can show about 20 lists. The pages of the single ads stay out of them ([why](03-v1-scope.md#online-decisions-27-december-2026)).
- Which ones: 17 cities (/jobs/berlin), Germany for who speaks only English, junior jobs in English, and the jobs with "Relocation welcome". /jobs has them all, with how many jobs each one has today, and it is linked at the bottom of every page.
- Each page must be useful alone: a clear title, how many jobs there are today, the real list, the filters already chosen. No text written only for search engines.
- It is the list of the home page. With another choice in the filters it becomes the home page, and the title goes away, because it would not be true any more.
- The page of a city has the jobs in an office there, or hybrid. The remote ones are one click away, in the line under the title.
  Why: a remote job is the same for every city of the country. On 29 December 2026 Milan had 349 jobs, and 326 of them were remote. With them the pages of the cities would be copies of each other,
  and [Google calls it spam](https://developers.google.com/search/docs/essentials/spam-policies).
- A city gets a page when it has at least 20 of these jobs: they were 17 on 29 December 2026. A new one is added by hand, in `ListPage` and in `sitemap.xml`.
  With fewer than 10 jobs the page stays, but it asks search engines not to show it.
- The filters saved by the visitor are not used there, and do not change.
- All the other addresses of the list, one for each choice of the filters, tell search engines that the page to keep is the home page.
  Every other page of `sitemap.xml` says its own address: a link can arrive with something added to it, and search engines must not see two pages.
- The home page also says the name of the site as data for search engines (`WebSite` of schema.org), because Google can show the address in place of the name.
  Not the data of a job (`JobPosting`): it goes on the page of one job, and those stay out of search engines.
- No pages by programming language: there is no filter for it.

## Feedback (R23)
- No login: who sees a mistake must be able to say it in ten seconds.
- What is saved: the text (2,000 characters at most), the email if there is one, the page, the date. It is not tied to the account. After 12 months it is deleted.
- Against spam, without paid services and without a CAPTCHA: 5 reports in an hour for each computer, 100 in a day for everybody, and a hidden field that only a program fills in. Over the limit nothing is saved, and the page says so without losing the text.
  The address of the computer stays only in memory, for about an hour. Accepted downside: with 100 false reports in a day the real ones wait until the day after, and the email in Contact still works.
- I read them at `/problem-reports`, with the password of the administrator. An alarm of AWS sends me an email when one arrives, without the text. If many arrive close together there is one email for all of them.

## Errors in the browser
- If a script of the site breaks, or the site answers with an error instead of a script or the style, the browser says it to the site (`errors.js`). It becomes an ERROR in the log, and I get the same email as for an error of the server.
- What is sent: the error, the file, the line and the page without its filters. No cookie is read, no address or browser is written, and nothing goes in the database. The log is kept for 30 days.
- A script lost by the connection of the visitor, or blocked by their browser, is not said: the site is not broken.
- The same error is written once until the site starts again, however many visitors have it. Each copy of the site remembers its own: with two copies the emails can be two.
- At most 20 new ones in a day: anybody can write there.
- Rejected: a service of another company (it would get the address of the visitors, and the privacy page says that there is none).

## Login (R17)
- Only Google and GitHub. JobFinder has no passwords.
- The same verified email on Google and GitHub is the same account. On GitHub only the main email counts, and only if it is verified.
  Without a verified email the login is refused, and the page says why.
- The login lasts 30 days from the last visit, also through the updates of the site. The logout and the deletion of the account hold at once on every device.
- Filters: an account without filters takes the ones of the browser at the login. After that the account always wins, on every device.
  After the logout the browser has the filters it had before.
- After the login the visitor is back on the ad or on the list of the city where they clicked "Log in". From every other page they go to the home page.
  Why: who came from a link to one ad, or from Google to the jobs in Berlin, found all the jobs of Europe in its place.
- Without the keys of Google and GitHub there is no login: "Apply" is only a link to the ad, and "Hide" is not shown.
- If Google or GitHub do not answer, or the visitor cancels, the page says that nothing was saved, and the rest of the site works.
  If they do not answer, or refuse the keys of the site, I get an email: until then nobody can log in. Not for a login that waited too long.
- Two accounts with different emails cannot be joined.

## Applied and hidden (R6)
- "Apply" opens the original ad in a new tab. Nobody needs a login for it.
  - With a login the same click also marks the job as applied. In the list one line stays in its place: "Marked as applied. Did not apply?" with "Undo".
  - Without a login it saves nothing.
- "Original ad" opens the ad without marking it. It is there only with a login: without one it would do the same as "Apply". Exception: a closed job has no "Apply", so there it stays for everybody.
- "Hide" needs a login. Who clicks it without one reads why next to the button, and can log in from there. After the login the job is already hidden, and the list is where it was.
  Why: before, the click opened the login page at once, without a reason.
- A marked job leaves the list. The line with "Undo" stays until the next page.
- "My jobs" has the two lists, Applied and Hidden, with the closed jobs too, and "Undo" on each one. The hidden jobs that are still open have "Apply" too.
- One state for each job, and no others will come ("interview" or "rejected"): the app helps to find the jobs, it does not follow the applications. Applied takes the place of Hidden. An applied job has no "Apply" and no "Hide", only "Undo": hiding it would lose the date of the application.
- Only that ad is marked. The other ads of the same company with the same title stay in the list: after an application they say
  "You applied to a similar job here", with the date. After a "Hide" they say nothing.

## New only (R5)
The choices, from left to right: "All", "Last 7 days", "Last 24 hours". A visit always starts from "All": the choice is only in the address, and it is not saved with the filters.
So it stays when a filter changes, with "back" and in a link sent to somebody, and who opens the site again sees all the jobs.
Decided: "new" means published in the last 7 days or 24 hours. The published date also gives the order of the list and the age on each card.
Why: an ad of 2021 that a company uses again looked like "Yesterday", next to its real date. Nobody trusts a list that does it.
Accepted downside: a job that comes back with its old date is not among the new ones.
Rejected (it was so until 29 December 2026): the day the app found the ad.
