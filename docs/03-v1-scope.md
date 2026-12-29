# v1 scope

## Goal
The smallest version that works end to end: it collects real postings, analyzes them, filters them and shows them on a site. Online as soon as possible.

## In v1
- Sources: Greenhouse, Lever (also its European server), Ashby, Teamtailor and Personio, with about 7,000 companies ([which ones and why](#job-boards-and-companies-decisions-28-december-2026)). The company itself can be from anywhere: what counts is where the job is (R4).
  The same job found on two job boards is one card.
- Which companies: consulting companies are in the list, because their jobs are developer roles too.
  Only recruiting agencies, body rental and freelance work are left out. What counts is the job, not what
  the company sells: Malt is a freelance marketplace, but its postings are for its own employees, so it stays.
- Refresh: two automatic checks per day, at 19:00 and 07:00 (Berlin). New postings are added, closed ones disappear. A company that fails is retried a few times after each check.
  Why 19:00: 87% of the postings are out by then (934 open postings of the last 90 days), so in the evening a user can already apply to the ones of the day. Why also 07:00: it adds the ones published in the late evening.
  Rejected: only one sync a day, at 06:00, as it was at first (an ad of the day would wait for the next morning).
  Rejected: a sync every hour. The app would see a change within 1 hour instead of 12 at most, but the benefit is too small for v1, with 12 times more requests to the job boards.
- Roles: only jobs where one writes code. A cheap title filter (keywords, no LLM) removes the other roles during the sync, before saving: they never enter the database. Since 28 December 2026 it is strict ([why](#title-filter-decisions-28-december-2026)), and since 29 December 2026 it lets in every job where one writes code ([which ones](#title-filter-every-job-where-one-writes-code-29-december-2026)). The analysis then checks the role again on the full text.
- Places: allowed countries only (R4). A cheap location filter (names of countries and cities, no LLM) removes the postings that are clearly elsewhere during the sync, before saving, so we never pay to analyze them. When in doubt the posting is saved and the analysis decides on the full text.
- Analysis: an LLM (Claude API) reads each posting once and returns structured facts (JSON) with YES / NO / UNKNOWN for each. Results are saved; a posting is analyzed again only if its text changes. Accuracy matters more than cost: the model is Opus 5.6, chosen after comparing it with Sonnet 5.6 and Haiku 5.5 (why in 05-tech-stack.md), and the 50-posting check says whether it is good enough. It is a setting (jobfinder.analysis.model).
- Spending limit: Claude reads at most 150 postings a day (configurable, 50 until 29 December 2026), counting the ones started by hand and the automatic ones together. The others wait for the next day. When many arrive together they are read in blocks with a maximum in dollars each, outside this limit (rules in 04-domain-model.md).
- When the money is spent: the automatic analysis was off until all the ads were read in blocks, and it is on since 29 December 2026. During the development Claude read only one trial of 100 postings, to have real data for the results page and the filters. The old postings are read after the new job boards are in ([order](06-roadmap.md#v1-what-is-missing)).
- Filters: five, with one rule for all: who chooses something sees only the jobs that say it. Location (one or more countries, or one or more cities, or all the allowed countries, R10), level, languages, work mode, relocation ([rules](02-requirements.md#filter-logic)).
- "How JobFinder works" page (R9), before the app goes online: where the jobs come from, how often they are updated, what the AI does and what it can get wrong, how the filters work (the one rule, then one line for each filter). As few words as possible. Linked at the top of every page.
- "Contact" page (R15): my email, LinkedIn and GitHub. Linked at the top of every page.
- Beta, from 27 December 2026. At the start it said that the AI had not read all the ads yet.
  Why: the app was online early, and no money was spent before I knew that the analysis was good enough.
  The automatic reading is on since 29 December 2026.
  Now it says that the app is new and asks to report what looks wrong (R23). v1 is closed with the label still there.
- Features: quick summary card (R3), new only (R5), applied/hidden (R6), original link (R7), freshness label (R11), warning on changed postings (R13), the ad with the table of its facts (R14).
- Quality: 50 postings, 13 judged by me and 37 by a second AI, compared with the answers of the app ([rules and result](#quality-check-the-rules-28-december-2026)). They are chosen (table quality_posting): clear developer titles, open, in allowed countries, one per company, with junior, mid and senior roles.
  The last 20 of the 50 were chosen to cover the hard cases: a local language required (Greek, German, Spanish) or only welcome, an ad written in French,
  remote jobs, a work permit or a residence required, and titles that say one level while the years say another.
  Three of them break the rules above, because no ad with a clear title asks for a local language in the companies not used yet: Sword Health and
  Anthropic have a less clear title, and Fever also a second ad.
  I judge them on a page that exists only on my PC (`/quality-check`): the ad on the left, the facts found by Claude on the right, to confirm or correct
  with a click. One ad in five is shown without Claude's answers. Why: a ready answer invites to say yes, and these ten ads tell how much
  ([how it works](04-domain-model.md#qualityjudgment-one-per-posting-and-fact)).
  Rejected: judging all 50 without Claude's answers (more honest, but twice the time) and a spreadsheet (no highlighted sentences, and typing errors).
- Login with Google or GitHub, only to save the marked jobs and the filters ("Login: decisions" below). Everybody can use the whole site without it. A password protects the commands and the service pages, which are only for me ("Online: decisions" below).
- Interface: simple server-side pages (Spring + Thymeleaf). A few addresses with data are only for the administrator, documented with Swagger.
- Three services with Kafka: collection, reading and site, each with its own database ([why and how](07-services.md)). Not planned for v1 at first, online since 28 December 2026.
- Docker: the three services run in Docker, on my PC and on AWS, from the same Dockerfile. While I write code they can also run from IntelliJ. On my PC PostgreSQL and Kafka run in Docker too, and start automatically with the first service (spring-boot-docker-compose);
  on AWS the database is a managed service (RDS), and Kafka is on a small server of ours.
- Tests run on GitHub Actions; deployed to AWS as soon as the first end-to-end version works.

## Quality check: the rules (28 December 2026)

A later check, on 100 ads read in full, and how the other numbers of the README were measured: [measurements](08-measurements.md).

- An ad is correct only if 7 facts are the same for me and for Claude: role, countries, cities, home or office, minimum years, languages, relocation.
  One mistake is enough to make it wrong. Goal: at least 9 ads out of 10. An answer of Claude that cannot be used is a mistake too.
  Why: a mistake that changes nothing with some filters can hide a job from somebody who uses other ones.
  Rejected: counting only if the ad is shown or hidden in the same way in two searches ("anywhere" and "only Berlin"), or only in the first one.
  Many mistakes would not count. The report still says how often it happens, only as information.
- The level is not in the score, because it is an estimate. The report says apart how often it is the same.
- Who judges: **13 ads are judged by me** (the odd numbers from 1 to 25; 3 of them without seeing the answers of the app), **37 by a second AI**, Sonnet 5.6.
  It is not the model of the app (Opus 5.6), and it read the same text with the same rules, without seeing the answers of the app.
  Where the two did not agree, Claude Code read the ad again and brought me the sentence that decides. I decided the doubtful cases.
  Why: judging 50 ads takes hours, and I am needed where the two do not agree.
  Accepted downside: two AIs can make the same mistake, and Claude Code is the same model as the app. So those 37 are a weaker proof than my 13.
  Rejected: the first plan, two rounds of 25 ads all judged by me, with the instructions corrected in between.
- Home or office: if the ad lets me choose freely it is REMOTE. If even one day in the office is mandatory it is HYBRID.
  An ad that only says "hybrid" is HYBRID. If the ad does not say it, or is vague, the answer is "Not stated".
  Why: who lives in another city could do the job, and must not miss it.
- Languages: if the ad does not ask for any language, the answer is the language it is written in, English included ([the rule and why](02-requirements.md#languages-what-the-data-says)).
  Decided after I had judged 5 ads: my answers on those 5 already followed it, and Claude read the ads again.
- Must already live there: if the job can be done from several countries, or from all of Europe, and the ad only asks to live in Europe, the answer is No.
  Why: no precise country is asked, and who uses the app can live anywhere in Europe. Decided on an ad that the app had read once as Yes and once as No.
- Claude and I follow the same rules, word for word: the page takes them from the instructions for Claude, so they can never be different.
  Before, the page had its own shorter version, and some rules were missing there.
- The report lists every wrong answer: what I said, what Claude said and the sentence of the ad. The ads judged without seeing Claude are apart.
- The test runs only when asked, on my PC, where my answers are. It only reads: it changes nothing and never calls Claude.
  `./mvnw test -Dtest=QualityCheckTest -Dquality.check=true` writes `target/quality-check.md`. It knows only the ads judged by me.

### The result (28 December 2026): passed

| Judged by | Ads | All 7 facts right | Same level (not in the score) |
|---|---|---|---|
| Me | 13 | 13 | 13 |
| A second AI, with the disagreements checked | 37 | 37 | 35 |
| **Total** | **50** | **50** (goal: 45) | 48 |

- The app and the second AI did not agree on 2 ads. Guardsquare, minimum years: the ad says "Ideally 2 to 3 years", which is only a preference, so the app is right.
  refurbed, must already live there: "open to candidates based in Europe" was not clear in the rules. I decided that the answer is No, as the app said, and now the rules say it.
- The level is different in 2 ads that ask for "2+ years": junior for the app, mid for the second AI. I agree with the app.
- What this does not prove: 50 ads out of 50 does not mean that the app never makes mistakes. The ads are few, 47 were judged by somebody who had seen
  the answers of the app or by an AI, and the new sentence on where one must live was added at the end. So the old ads are read in blocks, and each block is checked.
- After that, 150 more readings were checked, 50 for each block of old ads: 3 real mistakes, all about the place, now corrected ([which ones and why](04-domain-model.md#rules)).
  In all 200 readings, of 198 different ads: 2 ads of the first 50 came out again in the last block.

## Online: decisions (27 December 2026)
- Commands and service pages are behind a password, with Spring Security: `POST /analysis`, `POST /analysis/comparison`,
  `GET /analyses` and `GET /companies/failing`. The pages for the visitors stay open.
  Changed with the three services: `POST /sync` is gone, because a sync is a start of the collection ([services](07-services.md#online)).
  Why: I can start a reading from anywhere, and with the automatic reading off it is the only way to add new jobs. Spring Security is the
  usual choice for a Java backend.
  Online the command cannot raise the limit of 150 postings a day: it changes only in the settings (the blocks have their own maximum, 04-domain-model.md).
  Rejected: removing the commands online (no new jobs until the quality check, while the 100 already read close one by one) and a private
  connection from my PC only (nobody could even try, but it is less handy and does not work from the phone).
- The posting page shows the whole text of the ad to everybody, as today, with the table of its facts above it (R14).
  Why: everything is in one place, without opening another site.
  Accepted downside: the texts belong to the companies, and online the app publishes them again, so a company may complain.
  The posting pages ask search engines not to list them: the original ad must be the one people find.
  Confirmed on 29 December 2026, when some lists were opened to search engines ([which ones](02-requirements.md#lists-for-search-engines-r25)).
  Rejected: only the table, the short copied sentences and the link (one more click to read the ad), and the whole text only for me
  (two versions of the same page).
- The site has its own domain: jobfinderfordevs.com, bought on Namecheap on 27 December 2026.
  Why this name: it keeps the name of the app and says who it is for. A name with "EU" was rejected: hard to read (eudevjobfinder), and not exact,
  because the app also covers Norway, Iceland, Liechtenstein and Switzerland. Europe is written on the home page instead.
  Why a domain: it is easy to remember, and it stays the same even if the app moves somewhere else. It costs about 16 dollars a year, 7 the first year.
  Rejected: the address given by AWS (free, but unreadable, and it can change if the site is built again).
- The app and the database run in services managed by AWS (about 59 dollars a month in Stockholm, without VAT: app 16, load balancer 17.5,
  addresses 11, database 14, domain 0.5). Since 28 December 2026 about 84 dollars, with the reading, the collection (14 together) and the server of Kafka (11). The app runs in containers, behind a load balancer that shares the visitors among the copies.
  Why: it is an app in production, and I want as many developers as possible to see it. It does not stop during an update, and if many
  visitors arrive together, more copies are added.
  What follows: there can be more than one copy of the app, so "one sync at a time" must hold for all of them: the lock lives in the database
  (04-domain-model.md). And no copy keeps anything about a visitor in its memory, because the next click can reach another copy.
  Rejected (prices of Frankfurt): everything on one server (about 20 dollars: the cheapest, but backups and database updates are my job, and the site stops at every
  new version) and the app on one server with a managed database (about 36 dollars: the data is safe, but the site still stops at every new version).
- Every visitor has their own filters, saved in their browser.
  Why: like on any site. Every visitor can really try the app, and nobody changes the filters of somebody else.
  Accepted downside: the filters do not follow a visitor from the PC to the phone. Changed on 28 December 2026: after a login they are in the account.
  Rejected: only I can change them, with the password (a visitor could not try the main part of the app), and visitors in the browser but
  mine in the database (two ways of saving the same thing, to build and to test).
- Region: Stockholm (eu-north-1). First choice: Frankfurt.
  Why: my account is the new kind that AWS offers, where the region depends on the country of the owner and cannot be changed: for Italy it is
  Stockholm. It is in the EU, close to Berlin, and it costs less.
  Rejected: Frankfurt (about 64 dollars a month, and not available in the new kind of account) and Ireland (the same price as Stockholm, but
  farther from Berlin, and not available for Italy in the new kind of account).
- The app stays on ECS Fargate, on the Free plan of AWS.
  AWS never names Fargate on the pages of the Free plan, but Fargate is a way of running ECS, and the rules of the plan allow all of ECS and
  have nothing against Fargate. The load balancer, the database, the certificate and the domain addresses are in the plan by name. The certain
  answer came at the first start, on 27 December 2026: it works.
  If AWS refuses it: the same containers on one small server managed by ECS (EC2). The image, the load balancer, the database and the automatic
  update stay the same. Accepted downside, only in that case: the operating system of the server is mine to update.
- Everything on AWS is written in files (infra/, with CloudFormation), and nothing is created by hand except the first access.
  Why: the same setup can be deleted, created again and read by anybody. CloudFormation belongs to AWS: nothing to install, nothing else to pay.
  Rejected: creating the services by hand in the console (nobody remembers what was clicked) and Terraform (it works with any cloud, but it needs a
  place of its own to remember what it created, and we use only AWS).
- The account stays on the Free plan, without the "advanced features" of AWS.
  Why: they need the paid plan, and turning them on removes the spend limits. On the Free plan AWS charges nothing.
  Accepted downside: only one region, and no user can sign in from the browser. JobFinder needs neither.
- Claude Code works on AWS with a limited user: only the services of JobFinder, only in Stockholm. No payments, no users, no permissions to change,
  and it cannot read back the Claude key once saved.
  The Free plan forbids passwords for users but allows access keys, so it uses a key, created by me from CloudShell (a terminal inside the AWS
  site). The key does not expire. It is used often for logs and fixes, and the risk is low: the user is limited.
  It stays as long as the app is being developed (until 28 December 2026 the plan was to delete it at the end of the beta). If needed it can be deleted, and created again in 2-3 minutes. The updates do not need it: they come from GitHub, which has no key and can only publish a new version.
  Rejected: working as the owner with "aws login" (it expires on its own, but a mistake could touch everything) and inviting a "member" (in the new kind of account a member can do everything
  in the project).
- Emails about the spending: when most of the credits of the Free plan are used, and when a month or a day costs more than expected.
  Why: something can stay on that should not be.

## Job boards and companies: decisions (28 December 2026)
- Three systems: Ashby is new, and there are many more companies on Greenhouse and Lever. Personio came in [the day after](#personio-decisions-29-december-2026).
  Why Ashby: of 99 companies checked one by one, 18 use it, more than any other system that can be connected.
  Rejected: Workable (one file for everybody, with many agencies, and about one download a day) and Teamtailor (few useful ads, and its conditions are not clear). Teamtailor came in the day after ([why](#teamtailor-and-the-reader-of-job-pages-decisions-29-december-2026)).
  Rejected: Recruitee (it closes the free access on 10 February 2027) and SmartRecruiters (its robots.txt allows only LinkedIn).
- Which companies: a rule, not a number. All the companies on these systems that have at least one ad today, of any kind, in the allowed countries, and that hire for
  themselves. Left out: recruiting agencies, test pages, and the second page of the same company with the same ads.
  Why "of any kind": a company that hires a salesperson in Berlin today can look for a developer tomorrow, and an ad that is not for a developer costs nothing.
  Why not only European or only tech companies: what counts is where the job is, and the title filter does the rest.
  Rejected: a list chosen by hand. The first 154 were chosen like that: it takes days, and it forgets the companies that nobody thought of.
- How the list is made: a program that runs on its own every week ([how](#new-companies-every-week-decisions-29-december-2026)). The addresses come from two public lists,
  the [EU ATS Company Directory](https://github.com/currymatician/eu-ats-company-directory) and the
  [ATS Company Directory of LastRound AI](https://github.com/fyrosofttech/lastroundai-hiring-data) (both CC BY 4.0), and from
  [Common Crawl](https://commoncrawl.org), the public index of the web. It downloads the ads of each one and applies the rule. Every list alone misses many companies:
  the first one did not have GetYourGuide, n8n or Parloa.
  Only the doubtful companies are checked by hand (a name like an agency, ads "for our client", the same name twice, a place that is not clear), and the
  choice is written in `infra/companies.csv`, so nobody has to look at them again.
- A company with two job boards (Helsing, Lovable and Deliveroo are on Greenhouse and on Ashby) is one company on the site, and the same job is one card.
  Why keep both: some jobs are only on one of them.
- The result: 1,927 more companies, out of about 11,800 addresses. With the first ones they are 2,081:

  | | Companies | Ads for a developer in our countries |
  |---|---|---|
  | Greenhouse | 1,006 | 1,473 |
  | Ashby | 746 | 1,009 |
  | Lever | 279 | 322 |
  | Lever, European server | 49 | 72 |
  | Together | 2,080 on, and ResearchGate off | 2,876, of 830 companies: 466 in Germany, 279 in Spain |

  Two choices of mine: BJAK is out, because it repeats the same jobs in every country (180 ads). FreeNow is in, also if today it has no ads.
  They are not only tech companies any more, so the site and the README can say "companies" and not "tech companies".
  Left out by hand: 89, for example recruiting agencies, companies that lend people to their clients, test pages, second pages with the same ads, and towns with the
  same name ("Berlin" in Maryland, "Regina, SK" in Canada). Accepted downside: with so many companies an agency can still be in the list. It is one line in the database to switch it off.
- A whole round took 8 minutes when it was tried on my PC, with half a processor and 1 GB of memory as online: about 108,000 ads downloaded, no company failed. Online it takes 7.
  The alarm that watches the collection waits 3 hours. Java can use 65% of the memory and not 75% any more: with so many ads it came to 998 MB out of 1,024. Now it stops at 892.
  On the same evening it still used 92% online. The biggest companies have up to 4,800 jobs and 55 MB of text, almost none for developers, and all of it was kept in memory twice.
  Now the ads are read one at a time, and the text is kept only if the title is needed. Measured on my PC with half a processor and 1 GB, on a copy of all the real ads:
  921 MB before and 372 MB after. With twice the ads 918 MB, at the limit of Java, and 473 MB after. The result is the same for every company. So 1 GB stays enough, and the cost is the same.
- Few requests: 2 at the same time for each job board, 4 a second at most, and 1 a second on Lever, as its robots.txt asks.
  Why: Greenhouse blocked us with 8 at the same time, and again after about 500 requests in one minute.
- A company that closes its page or changes system is switched off on its own after 7 days, without an email, and stays in a list ([the rule](04-domain-model.md#rules)).
  Why: with so many companies some leave every week, and an email a day for each one hides the real problems.
  ResearchGate was the first one: its page on Lever is gone.

## New companies every week: decisions (29 December 2026)
- Every Monday morning GitHub looks for new companies, and opens a pull request with them, how many ads they bring, and the doubtful ones to decide
  (`.github/workflows/new-companies.yml`). It can also be started by hand: Actions, New companies, Run workflow.
  It never merges and never writes on main: the companies go online only when I merge.
  Why a pull request and not straight into the database: an agency can still get in, and I see it before the visitors do.
- One pull request at a time, on the branch `new-companies`. If the last one is still open, the next run brings it up to date.
  The choices written in its `infra/companies.csv` stay, company by company. Anything else changed on that branch is lost.
  If somebody writes on it during the search, the run touches nothing and ends in red. If nothing is left to propose, the pull request is closed.
- A migration can now go online after one with a higher number (`spring.flyway.out-of-order` in the collection). Why: the pull request takes its number when it is made
  and waits for me, and with the default of Flyway the collection would not start any more.
  One limit: the tests run the migrations in order of number, online they run in order of arrival. So a new obligatory column of `company` needs a default value. Two migrations with the same number still fail the tests, before going online:
  then the search is run again, or the file gets the next number.
- The tests run on that branch on their own. GitHub also shows a second run that waits for "Approve workflows to run": it is the same tests, and it is not needed.
- One setting is needed, once: Settings, Actions, General, "Allow GitHub Actions to create and approve pull requests". No key and no password.
  Rejected: a personal key saved on GitHub. It would open pull requests without that setting, but somebody who steals it can write in the repository.
- What reads the pages of others runs apart from what can write in the repository, and everything that others write is only text in the pull request.
- If a whole list or a whole job board stops answering, or a list has no companies any more, the run ends in red, so GitHub sends me an email.
  The pull request is opened with the rest, but one that is already open stays as it is: it could be more complete.
- GitHub turns off the weekly runs of a public repository after 60 days without any activity: Actions, New companies, Enable workflow.
- To look in one more place: a class that implements `CompanySource`, and its line in `FindCompanies.SOURCES`. For a new job board: its line in
  `FindCompanies.JOB_BOARDS` (a test asks for it) and, if its companies have one folder each, one in `WebIndex.SITES`. The public lists find the new name in `AtsType` on their own.
- Common Crawl is read from its files, a few pieces of them, and not by asking its server, which refused almost every request on 29 December 2026.
  The main pages of Greenhouse and Lever are in the search too: before only their European ones and Ashby were.

## Teamtailor and the reader of job pages: decisions (29 December 2026)
- Why now: the [measure of the coverage](09-coverage.md) opened the careers pages of 1,056 companies. Of the developer jobs that we do not have, Teamtailor was the biggest piece on one system.
- One reader for many sites, and not a special one for each system. Many careers pages describe each job also for the search engines, all in the same way ([schema.org JobPosting](https://schema.org/JobPosting)):
  the reader (`JobPages`, `JobPage`) takes the list of the jobs from the sitemap of the site, and then opens the pages. Teamtailor is the first one that uses it. Next: the careers sites of big companies.
  Rejected: the feed of Teamtailor (`/jobs.rss`). It has all the text with one request, but not what the page shows next to it (salary, kind of contract), and it works only for Teamtailor.
- The whole ad, never a part of it: the text, and the short facts that the page shows next to it. The link opens the original.
  Not the kind of contract that the page declares for programs: where the page says "CDI", a permanent job, it declared "contractor".
- What Teamtailor says (read on 29 December 2026): the `robots.txt` of its sites does not close the jobs, says `search=yes`, `ai-input=yes`, `ai-train=no`, and forbids a few other pages, that are never opened.
  Its terms are for its customers. Neither of them talks about a site that shows the whole ad. The choice to include these companies is ours.
  If Teamtailor or a company asks to stop, it stops: `jobfinder.sync.without=TEAMTAILOR` in the settings of the collection closes all its ads at the next start, and without it they come back.
  One company alone is a migration that switches it off.
- `robots.txt` is read at every sync, for each site. A site that forbids its jobs is not read, and the ones that we have are closed.
  About 180 sites forbid it, and are not in the list. SmartRecruiters stays out for the same reason.
  A page that asks the search engines to leave it out (`noindex`) is not read either.
- Few requests: one for each page, so the 4 a second are counted on the pages and not on the companies. To open few of them the title is judged first in the address: "senior-java-developer" is opened, "chef-de-partie" is not.
  Accepted downside: about half an hour for all the companies. So Teamtailor goes after the other job boards, and their new ads are on the site before it starts.
- Which companies: the same rule as the others (at least one ad in our countries, and they hire for themselves). Most of them have their own address, like `careers.acme.com`, and no list knows them.
  Found in this way: the names of the sites that Common Crawl and Web Data Commons saw, then the DNS, which says who makes each one (`CNAME ext.teamtailor.com`). Also one of the two lists, and the ads of the
  [Swedish public employment service](https://jobtechdev.se) (open data, CC0), because Teamtailor is Swedish.
  Left out by hand or by a rule on their text: recruiting agencies, companies that lend people, and sites of private lessons. There are more of them here than on the other systems.
  The weekly search looks at the ones in the public lists. The search in the DNS is not part of it: it is done again by hand.

## Personio: decisions (29 December 2026)
- Many small and medium companies in Germany, Austria and Spain use it. It has one file for each company (`/xml`), made for other sites to show the jobs.
  So it needs its own connection: of 11 companies checked, only 4 describe the jobs on the pages in the way that the reader of job pages needs.
- That file is not the whole ad: the text about the company, that often says how many days are in the office, and the salary are only on the page of the job.
  So the list of the jobs comes from the file, and the text comes from the page, that is opened only for the jobs of a developer.
- Every company chooses if programs can read its jobs: `robots.txt` is read before the file, at every sync. Who says no is left alone, and the jobs that we have are closed.
- The place is the name of the office, in the words of the company ("Headquarter", "Remote Germany"). When it does not say a city, the city comes from the text, as for the others.
- Which companies: the same rule as the others. The addresses come from the two lists and from Common Crawl. Left out: test pages and recruiting agencies.
  The file does not say the country of an office, so a few companies have ads only outside our countries: their ads do not pass the place filter.

## Title filter: decisions (28 December 2026)
Changed the day after: what is in and what is out is [in the next chapter](#title-filter-every-job-where-one-writes-code-29-december-2026). The reasons and the first numbers stay here.
- Until now every title with "engineer" passed, and only one ad out of three was really for a developer. The others cost money for nothing, because Claude reads them all.
- In: software, backend, frontend, full stack, mobile, web, product engineer, developer, programmer, who names a programming language, and the generic titles ("Engineer II",
  "Founding Engineer") if nothing says that it is another job.
- Out: mechanical, electronics, hardware, manufacturing, robotics, networks, support and customers, sales, consulting, test, data, machine learning, DevOps, SRE, platform,
  security, managers.
- If a title has both, the job counts and not the team: "Backend Engineer, Data Platform" stays, "Data Engineer" does not.
- Tried on 28 December 2026 on all the 35,000 real titles in our countries: the old filter let 8,500 of them pass, the new one 3,060. Some doubtful ones:
  out "AI Engineer", "Forward Deployed Engineer", "Data Engineer (Python & Cloud)", "Backend QA Engineer", "Engineering Manager - Backend", "Software Support Engineer";
  in "Software/Data Engineer", "Backend & Platform Engineer", "Full Stack AI Engineer", "Member of Technical Staff", "Salesforce Developer", "Founding Engineer".
- Architects: the title passes, and Claude keeps only the ones whose ad says that they also write code (29 December 2026). Before, an architect who only designs was shown as a developer.
- The ads already read stay on the site. The ones not read yet that do not pass any more leave the reading queue.
- Accepted downside: some developer jobs with an unusual title are lost ("AI Engineer", "Integration Engineer", "Application Engineer"). Rejected: keeping the wide filter, because about two readings
  out of three would be paid for nothing.

## Title filter: every job where one writes code (29 December 2026)
- Decision: in also DevOps, SRE, cloud, platform, data engineers, AI and machine learning engineers, and the titles of a developer in the other languages.
  Why: the goal is now to have as many real jobs as possible, and whoever does these jobs writes code. The instructions for Claude already said so: only the title kept them out.
- Still out: sales, support, managers, hardware, and also architects of data and cloud, data scientists and analysts, BI, security, networks, consulting, manual tests.
- "Software Architect" still passes: whether the architect also writes code is in the text and not in the title, so Claude decides when it reads the ad.
- In too, because they write code: research engineers, test automation ("Software Engineer in Test"), forward deployed engineers (they write software at the customer), embedded,
  Salesforce, developer experience. If they turn out to be wrong they are a few words in `DeveloperTitleFilter`.
- The other languages have their own class (`ForeignDeveloperTitle`): "Webentwickler", "Développeur", "Ingénieur logiciel", and also Spanish, Italian, Dutch, Polish and the Nordic languages.
  There are few of them (about 20 ads): on our job boards almost everybody writes the title in English.
- Tried on all the real ads of 29 December 2026: 106,285 downloaded, 34,745 in our countries.

  | | Ads |
  |---|---|
  | The rule of 28 December lets in | 2,849 |
  | The new one | 4,614 |
  | **More** | **1,766**: 534 DevOps, SRE, cloud and platform · 518 AI and machine learning · 353 data · 167 forward deployed · 63 research · 60 test automation · 71 others |
  | In before and out now | 1, a project manager ("IT-Projektleiter Finance Software") |

  Of the 959 open ads saved before 28 December and never read, about 265 get in. The others are mostly managers, solutions architects, security, support and hardware.
- How many are wrong: 100 of the new ones, chosen at random, with a look at their text. 2 are not a job where one writes code (one leads people, one teaches), and 3 are doubtful.
  Claude reads the whole text and leaves these out. What it does not prove: the texts were looked at by Claude Code, and not from the first word to the last.
- What reading them costs: about 18 dollars, once (0.0104 dollars each in a batch, and their texts are as long as the ones already read). Then about 45 new ads on a working day instead of 25, counted on the ads still open: the ones already closed are missing, so they are a few more.
- How they are read: 50 first, checked by another model, and then all the others, 25 dollars at most together ([the blocks](04-domain-model.md#rules)). It starts after the corrections
  of the instructions for Claude are online, so that no ad is paid twice.

## Login: decisions (28 December 2026)
- Who is logged in is saved in PostgreSQL (Spring Session). The session has only the number of the account, read again for every page.
  Why: if a login must be stopped, it stops at once everywhere, and one more read weighs very little. The sessions survive the updates of the site.
  Rejected: a signed cookie (a copied one stays valid until it expires, and stopping it needs a list in the database anyway) and Redis (one more piece to run and to pay).
- "Apply" opens the original ad for everybody, and with a login it also marks the job. The button is not called "Applied".
  Why: nobody needs an account to apply. And we only know that somebody clicked, not that they sent the CV: so the text after the click asks
  "Did not apply?", with "Undo".
  Rejected: a button "Applied" to click after the application (a second click that is easy to forget), and a login before opening the ad (it stops who wants to apply).
  Accepted downside: who opens the ad and then does not apply must click "Undo". "Original ad" opens it without marking.
- "Hide" is always visible, and the job clicked before the login is hidden after it.
  Why: a new visitor must discover it, and one click must be enough.
  Rejected: a button only after the login (nobody would know it exists) and clicking again after the login (the first click seems broken).
- Only the clicked ad is marked. The others of the same company with the same title stay, with a note, only after an application.
  Why: no good job must be lost. In 20 of the 141 repeated groups the texts are really different.
  Rejected: hiding all of them (a good job can disappear) and saying nothing (a user could apply twice without knowing it).
  Accepted downside: the list stays longer.
- On GitHub only the main email counts, if it is verified.
  Why: a simple rule, and the least data. Rejected: all the verified emails (two of them can lead to two different accounts).
  Accepted downside: who has another main email on GitHub gets two accounts.
- An account is deleted after 24 months without a visit, and the privacy page says it. There is no warning email, because the site sends none.
  Why: data that nobody uses must not stay forever. Rejected: keeping it forever, and 12 months (too short for who comes back at the next job search).
- One state for each job. Three are enough: available, Applied and Hidden. No "interview" or "rejected".
  Why: the app helps to find the jobs, it does not follow the applications.
  Rejected: two separate marks (the same job in two lists, and "Undo" would have to ask which one).
- A marked job is saved only as the number of the ad, without a foreign key.
  Why: every service has its own database. Accounts, sessions and marked jobs belong to the site, the ads do not.
  Accepted downside: the database no longer guarantees that the ad exists. If it is gone, its mark is not shown.
- Every action of the site needs a token written in the page (CSRF), so another site cannot save anything in the name of a user.
  The commands behind my password stay as they were, on a separate door: a user of the site can never start one.
- Only the cookies that the site needs, so there is no banner.
- Without the keys of Google and GitHub the login is off: no "Hide", and "Apply" only opens the ad. The rest of the site works as before. So the code can go online before the keys.

## Site review: decisions (28 December 2026)
- The home page says what the app does and how much it works, not how much is still to do ([R19](02-requirements.md#first-look-r19)).
  Why: who opens the site for the first time decides in 10 seconds. "1,514 postings waiting for analysis" was the first number they saw.
  Rejected: keeping that number on the page. "Beta" and its explanation already say honestly that something is missing.
- The openings on each job board are counted at every sync and saved with the company.
  Why: until now the number was only in the log, and the site must not show a number written by hand.
- One rule for all the filters, instead of strict, weak and off, and no filter on the years ([filter logic](02-requirements.md#filter-logic)). Why: nobody should need the guide to try a filter.
- The table of an ad is the same for everybody, and it is not compared with the filters of who is looking ([R14](02-requirements.md#the-ad-r14)). Why: the list already has only the jobs that pass.
- One card for the same job in many places ([R20](02-requirements.md#the-same-job-in-many-places-r20)). Why: 95 cards were 70 different jobs, and one of them was there eight times.
  The ads are put together only when the page is made. Nothing changes in the database, so a mark is always for one ad.
  Rejected: company and title only, because it would hide different jobs behind one title. Rejected: one mark for all the places, because who says no to Dublin can say yes to Madrid. Who says no to all of them has "Hide all".
- One level for all the places of a job. Why: the AI estimated Mid for Belgium and Senior for France, for the same job at Mozilla, and it looked like an error.
- Apply is the only button with a color on a card. Why: it is the main thing to do there.

## After v1
What comes in v2, and what is not planned: [roadmap](06-roadmap.md#v2).

- Not planned: an email with the new ads, the "needs review" list (R8), the order by preferences (R2), the filters for agencies, freelance and on-call.
