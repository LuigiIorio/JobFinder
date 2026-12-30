# Tech stack

One line per choice: what we use and why. A new technology is added only when a feature needs it.

## v1

| Part | Technology | Why |
|---|---|---|
| Language | Java 25 | Latest LTS, and the language I already work with |
| Backend | Spring Boot 4 (REST API) | The standard for Java backends in Europe |
| Code structure | Three services in one repository, each a Maven module (`collection`, `reading`, `site`), plus `common` for what they share. Packages by feature inside each (company, posting, sync), with controller, service, repository and entity | It started as a modular monolith, and the modules became services ([why](07-services.md)). One repository: a change in a message is one commit |
| Build | Maven (wrapper pinned to 3.9) | IntelliJ cannot import Maven 3.10 reliably yet |
| Messages between the parts | Kafka, with Spring for Apache Kafka. In Docker on my PC, on a small server on AWS online | It keeps the messages when a service is down ([why and how](07-services.md)) |
| Database | PostgreSQL | Relational data with unique constraints; free and widely used |
| Data access | Spring Data JPA (Hibernate) | Less boilerplate for simple entities |
| Migrations | Flyway | Every schema change is versioned in Git. A pushed migration is never edited: changes go in a new one (V2, V3...). During an update the old and the new version of the app run together for a while, so a migration must not break the old one |
| Automatic sync | EventBridge Scheduler of AWS starts the collection every hour | The collection is paid only for the minutes it works. The reading and the site, always on, use the scheduler of Spring |
| Frontend | Thymeleaf | Simple server-side pages: the focus is the backend |
| Look of the site | One CSS file, no frontend framework | Four pages do not need more. Clean and easy to read, on computer and phone, light or dark like the device, or as the visitor chooses with a button ([how](#light-or-dark-the-button-29-december-2026)) |
| API docs | Swagger (OpenAPI), with springdoc: `/swagger-ui.html` | API documentation generated from the code. Behind the password, like the addresses it describes: since 29 December 2026 they are all for the administrator. A test checks that the locks are where the password is really asked |
| AI | Claude API, with Opus 5.6 | Turns the text of a posting into structured facts. Accuracy comes before cost. The model is a setting: see "Comparison of the models" for the measured costs |
| Tests | JUnit, Mockito, Testcontainers, Playwright | Unit tests, integration tests on a real PostgreSQL and a real Kafka, and a few that click on the site in a real browser ([which ones](#tests-in-a-real-browser-30-december-2026)) |
| Containers | Docker | Same environment on my PC, in CI and in production |
| HTML to text | jsoup | Claude reads the ads without HTML tags: fewer tokens, and the copied sentences can be found in the text |
| Local database | spring-boot-docker-compose | Starts PostgreSQL and Kafka automatically with the first service during development |
| Security | Spring Security | A password protects the commands that spend money and the service pages. The standard in Java backends |
| Login | Spring Security OAuth2, with Google and GitHub | No passwords to keep. The standard way in Java backends |
| Sessions | Spring Session, in PostgreSQL | Who is logged in survives an update, and every copy of the app knows it. No Redis: nothing more to run or to pay |
| Health check | Spring Boot Actuator | One page that says if a copy of the app is ready: the load balancer sends visitors only to the ready ones |
| CI/CD | GitHub Actions | Tests run on every push. With green tests the new version goes online on its own |
| Cloud | AWS, with managed services: the app in containers (ECS Fargate) behind a load balancer, the database in RDS, and Kafka on a small server (EC2) | It does not stop during an update, and copies can be added for a peak. Reasons and costs in 03-v1-scope.md |
| Setup of the cloud | CloudFormation | Everything on AWS is written in files (infra/), so it can be created again in the same way. Why not Terraform: 03-v1-scope.md |

## The AI extracts facts, plain Java decides

- Claude reads an ad once and gives back its facts. It never knows the filters, and it never says if a job is for somebody.
- Every filter is ordinary Java: fast, free and covered by tests. So a visitor can change the filters as many times as they want, and it costs nothing
  ([how they work](02-requirements.md#filter-logic)).
- Accepted downside: to extract a new fact, every open ad must be read and paid for again.

## Comparison of the models (27 December 2026)

### First round: three models, 20 newest postings

Haiku 5.5, Sonnet 5.6 and Opus 5.6 read the same 20 postings, the newest ones, with the same instructions.

| | Haiku 5.5 | Sonnet 5.6 | Opus 5.6 |
|---|---|---|---|
| 20 postings | 0.018 dollars | 0.230 dollars | 0.361 dollars |
| One posting | 0.0009 dollars | 0.0115 dollars | 0.0181 dollars |
| 50 postings (one day of limit) | 0.04 dollars | 0.58 dollars | 0.90 dollars |
| All the 1,630 waiting postings | about 1.50 dollars | about 19 dollars | about 29 dollars |
| Answers that cannot be used (made-up sentences) | 0 | 0 | 0 |
| Clear errors, where the models disagree | 3 | 2 | 0 |

- The real cost is lower than the first estimate (0.04-0.06 dollars per posting with Opus).
- The models disagree on 12 facts in 7 postings (the tech stack is not counted). 5 are clear errors against the instructions,
  7 can be read both ways: mostly the level (MID or SENIOR) and the work mode.
- Errors of Haiku: it took "Remote" alone as "any allowed country", it wrote Flemish instead of Dutch, and it inferred English
  because the ad is in English. Errors of Sonnet: it inferred English in the same way, and took the seat of the company as the city.
- Limits of this test: only 2 of the 20 postings are developer jobs, and 9 are "Business Developer" (there are 17 in all the
  1,630). The facts on which the three models agree were not checked. The errors were judged by Claude, not by me.

### Second round: Sonnet and Opus, 30 developer postings

The first 30 postings of the quality check: clear developer titles, open, in allowed countries, one per company.

| | Sonnet 5.6 | Opus 5.6 |
|---|---|---|
| 30 postings | 0.332 dollars | 0.491 dollars |
| One posting | 0.0111 dollars | 0.0164 dollars |
| 50 postings (one day of limit) | 0.55 dollars | 0.82 dollars |
| All the 1,630 waiting postings | about 18 dollars | about 27 dollars |
| Answers that cannot be used (made-up sentences) | 0 | 0 |
| Clear errors, where the models disagree | 1 | 1 |

They agree on 264 facts out of 270 (9 facts per posting, the tech stack is not counted). The 6 differences:

| Posting | Fact | Sonnet | Opus | What the ad says | Who is right |
|---|---|---|---|---|---|
| Pigment, Growth Engineer | Languages | English | not stated | nothing about languages | Opus: an ad in English does not ask for English |
| GitLab, Staff Backend Engineer | Languages | not stated | English | "Clear written, asynchronous communication" | Sonnet, for the same reason |
| Mozilla, Senior Software Engineer | Residence | required | not stated | "Remote France" | unclear: working from France is not the same as already living there |
| Databricks, Software Engineer - Backend | Level | MID | JUNIOR | "2+ years of software engineering experience" | unclear: the rule "2+ years is junior" is for Opus |
| Pigment, Growth Engineer | Level | MID | SENIOR | "Drive architectural decisions", but "2+ years of experience" | unclear: responsibilities and years say different things |
| Pigment, Growth Engineer | Work mode | not stated | HYBRID | "Remote-friendly environment", with offices in Paris | unclear |

- The years are the same in all the 30 postings, and they match the text of the ads.
- The tech stack differs in 10 postings. Sonnet lists more names (CI/CD, REST, Slack). It is only shown on the card.
- A "B2B contract" (common in Poland) is read as FREELANCE by both.
- Limits of this test: the errors were judged by Claude, not by me. The quality check came later ([result](03-v1-scope.md#the-result-28-december-2026-passed)).

### Decision: Opus 5.6

Why: the errors of Sonnet add requirements that the ad does not state (such as "must already live there"), so a filter would hide
good postings and nobody would notice. The errors of Opus are harmless for the filters. The difference in cost is small:
about 0.27 dollars a day with the limit of 50, and 0.81 at most with the limit of 150 of 29 December 2026.
Rejected: Sonnet 5.6 (a third cheaper, but see above) and Haiku 5.5 (almost free, but its errors are on country and languages,
which are filters).
Opus read as SENIOR an ad that asks for 2+ years (Pigment). This is one of the reasons why the years win over the level
("Years and level" in 02-requirements.md).

## Trial on real postings (27 December 2026)

Opus 5.6 read the 100 newest postings with a clear developer title: 100 analyzed, 0 failed, 1.89 dollars (0.019 dollars each).
At this price the other 1,530 postings cost about 29 dollars.

- On the page: 97. Left out: 1 that is not a developer job, 1 whose text says London. To review: 1 with no place at all ("N/A").
- Known facts: level 100, work mode 76, years 48, languages 27, relocation 14, contract 7. For the others the ad says nothing.
- Levels: 5 junior, 34 mid, 61 senior. Only 5 ads ask for 2 years or less.
- The same ad can be read in different ways. Mozilla has the same job in 7 countries: the level is SENIOR 3 times and MID 4 times,
  while the years are 4 every time. The years are copied from the ad, the level is a judgment.
- Error seen again: English inferred only because the ad is in English: 7 postings (Elastic 3, GitLab 2, Mozilla 1, Sysdig 1).
  Fixed in the instructions after the trial: English counts only when a sentence of the ad is about the language itself.
  Changed on 28 December 2026: now an ad that does not ask for a language counts as asking for the one it is written in
  ([the rule and why](02-requirements.md#languages-what-the-data-says)), so those 7 answers are right, and the empty ones are the old rule.
- A contradiction in an ad can hide it: Blockchain.com says "Paris" as the place, but the text says "our office in Central London".
- The same job is often published once per country: 410 of the 1,630 open postings are repeats of 141 jobs (same company, same title).

## Security (29 December 2026)

What protects the site, and why each thing is there.

- **A page runs only our scripts** (Content Security Policy). The text of an ad is written by somebody else: it is cleaned before it is shown, and if something ever got through, the browser would not run it.
- **The link of "Apply" is always a web address.** An ad with another kind of link is skipped, like the ones with missing data.
- **After 10 wrong passwords a computer waits up to 15 minutes.** The password is too long to be guessed, but every check is slow on purpose, and many together would slow down the site.
  Only that computer waits, so nobody can lock me out.
- **One computer cannot ask for too many pages.** It has 1,200 requests at once, and 10 more come back every second. Over that the answer is 429, "try again in a few seconds", before the session, the page and the database (`TooManyRequests`).
  Measured on 29 December 2026: a page is 8 requests, an ad or a filter 2, so a person who clicks every second without a pause makes 2 a second. The rest is for an office, where many people have the same address, and for Google.
  The long answers (the API docs, the preview picture) count as 20, because AWS asks money for what leaves. The checks of AWS are not limited: without an answer it would turn the site off.
  The addresses stay only in memory, for a few minutes, and never in the log. Each copy of the site counts its own, and the copies are 3 at most.
- **At most 40 requests at once in one copy of the site**, the others wait for their turn. Why: each one keeps its page in memory. With the 200 of Tomcat, 230 people together filled
  the memory and the site stopped answering (tried on 29 December 2026). Rejected: only more memory for Java (it filled that too, and came to the limit of the machine).
- **"Apply" asks only the three job boards** if an ad is still open, never the site of a company: its address is written by somebody else (`OriginalAd`).
- **Claude reads at most 60,000 characters of an ad**, about twice the longest real ones. Its price depends on the length, and the daily limit counts only how many ads.
- **The pages travel compressed**, about 5 times smaller: faster, and AWS asks money for what leaves.
- **The page written in a feedback has no spaces and no new lines**, so nobody can write a false line in the log.
- **A new page is public only on purpose**: a test has the list of all of them, and fails when there is one more.
- **The ready-made steps of GitHub Actions have a fixed version**, the number of a commit and not a name that can be moved. Dependabot proposes the new ones. The app is built before the job enters AWS,
  so what runs while building does not find its access.
- **The libraries** were compared with the public list of the known holes (osv.dev). Two, used inside the Kafka client, now have the corrected version (`pom.xml`).
- **An email if one day costs more than 5 dollars** (decision of 29 December 2026), free.
- **The database gets the corrections of PostgreSQL**: 18.7 since 29 December 2026, the same version of the tests.
- **No copy made by hand is kept longer than 7 days**, because it holds the accounts too and the Privacy page promises 7 days at most.

## Light or dark: the button (29 December 2026)

A small button at the top right of every page, the pages of the errors too, switches between light and dark. Who never clicks it follows the device, as before.
A click is remembered by that browser, without a login ([what the visitor sees](02-requirements.md#light-or-dark-r24)).

- **The choice stays in the browser** (localStorage, `theme`), and a small script of the site, `theme.js`, is in the head that all the pages share. It does not wait for the page:
  it writes the choice on the page (`data-theme`) before anything is drawn, so a page never opens with the wrong colors, not even on a slow connection.
  Why: the least to build and to break. One file and no code on the server. The pages stay the same for everybody, the errors included, and the site never knows the choice.
  Rejected: a cookie that the server reads to write the choice in the page, as `closed-parts` does for the parts of an ad. The page would arrive already right, without a script.
  But every page would have to read it, also the errors, which today need nothing. It would travel with every request. And a script would be needed anyway, to change the colors without loading the page again.
  Accepted downside: the page waits for one more small file before it is drawn, about 1 KB, which arrives together with the CSS. So a page is 9 requests and not 8 for the limit above, which stays far.
  Accepted downside: without scripts there is no button, and the site follows the device as before. The button is hidden in the page and the script shows it, so it is never there without working.
- **Two positions, light and dark**, and the click is always saved.
  Rejected: a third position, "like the device". One small button with a sun or a moon is understood at once, a menu is not.
  Accepted downside: after a click that browser no longer follows the device. The way back is to delete the data of the site in the browser.
- **The CSS decides the colors, the script only says which.** `data-theme` wins over the device both ways, and `color-scheme` turns the boxes of the forms and the scroll bars too.
  The dark colors are written twice, for the device and for the button, because CSS cannot say "the device is dark, or the visitor chose dark" in one rule. A test fails if the two lists are different.
  Rejected: `light-dark()`, which writes each pair of colors once. Browsers from before spring 2024 do not know it, and there the site would lose all its colors, also the one that says which filter is chosen.
- **Keyboard and screen reader.** It is a real button, after the links, with the same outline as the links when the keyboard is on it. Its name is "Dark theme" and it says if it is on or off (`aria-pressed`). The drawing is hidden from the reader.
  With the mouse on it, it says what a click does. With the light there is the moon, with the dark the sun: the drawing is what a click gives.
  Nothing moves when the colors change, so there is nothing to stop for who asked for less movement. With the high contrast of Windows the button is not there: the colors are the ones of Windows, and it could change nothing.
- **Nothing changes in what a page can run.** `theme.js` is a file of the site, and no script is written inside a page: a test checks every page.
- **The Privacy page** says what the button keeps and that it is never sent. A test fails if the script keeps something with another name, or sends anything.
- The logo and the picture of the shared links are the same with light and dark. The API docs are a page of springdoc and stay light. The pages of the reading are another service: they follow the device.
- The tests read the files and write the pages from the real templates, without the database (`ThemeTest`). A click on the button is tried in a real browser (`BrowserTest`). How the pages look is checked by eye, in the two themes.

## Tests in a real browser (30 December 2026)

`BrowserTest` opens the site in Chromium, without a window, and clicks as a visitor does: filters, ads, back and forward, the next page, Apply, light and dark, two tabs, a closed job.
It runs with all the other tests, on every pull request and every push to main. If one fails, nothing goes online.

- **Few tests, 15 at most when they were written, only on the paths that matter.** What the server answers is tried by the other tests, which are faster.
- **From now on every mistake found in the scripts of the pages becomes a test here**, also over 15.
- **Everything is made up and stays on the computer of the test**: the site, the database, the login, the site of the company where Apply goes. The browser cannot reach any other address.
- **No fixed waits.** Every check tries again until it is true, for 20 seconds at most. A wait of a fixed time is too short on a slow day and too long on the others.
- **Playwright for Java**, because the tests stay in the same language and start with the same command. Rejected: Selenium, where the waits must be written by hand, and Playwright in JavaScript, which would need a second set of tools.
- **Only Chromium.** Accepted downside: a mistake that happens only in Firefox or Safari is not found.
- The first time on a computer the tests download the browser, about 260 MB on the disk.

## After v1

- Kubernetes online: not planned. It already runs on my PC and in a check on GitHub ([how and why](07-services.md#on-kubernetes))

## Status

- In the code now: Java, Spring Boot, Maven, JUnit, PostgreSQL, Spring Data JPA, Flyway, Testcontainers, GitHub Actions, Spring scheduler, Claude API (official Java client), jsoup, Thymeleaf, Spring Security (with the login), Spring Session, Spring Boot Actuator, Swagger (springdoc), Kafka, one Docker image for each service
- Online on AWS since 27 December 2026: ECS Fargate, RDS, a load balancer with https, CloudFormation, and the automatic update from GitHub Actions. Since 28 December 2026 three services, with Kafka on EC2 and EventBridge Scheduler: about 84 dollars a month in all
