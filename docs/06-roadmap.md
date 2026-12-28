# Roadmap to v1

What comes next, what has a deadline, and what is done. The reasons and the details are in the linked documents.

## Next

1. **Login, with Applied and Hidden**: the code is in main, with the login off ([rules](02-requirements.md#login-r17), [decisions](03-v1-scope.md#login-decisions-28-december-2026)).
   Without a login "Apply" only opens the ad. Missing: the keys of Google and GitHub (made by me), then `infra/deploy-app.sh` turns the login on.
2. **Site review**: I look at all the pages and list what to change, then everything is changed together, before Kafka goes online. Finished on 28 December 2026.
   Done: the languages in the filters, and what a recruiter sees in the first 10 seconds ([R19](02-requirements.md#first-look-r19)).
   Also one card for the same job in many places ([R20](02-requirements.md#the-same-job-in-many-places-r20)).
3. **Three services with Kafka**: the collection, the reading and the site are separate services, each one with its own database ([decisions and how it works](07-services.md)).
   The code is ready and tried on my PC with real ads, not online. Missing: the launch, on 28 December 2026 in the afternoon, step by step ([the order on the day](07-services.md#the-order-on-the-day)).
   Needed first: the keys of the login (point 1), the update of `1-access.yaml` and the Confluent account, all made by me.
   Some days after the launch: a migration that deletes the old tables of the site ([why not at once](07-services.md#after-the-launch)).
4. **Reading of all the old ads**: in blocks of 50, 100, 200 and then all the others, each one checked by another model
   ([rules](04-domain-model.md#rules), [commands](../infra/README.md#reading-the-old-ads)). When the last block is approved, `jobfinder.analysis.automatic`
   goes on, new jobs are read on their own, and the "Beta" label goes away. The code is ready, online and off.
   Why not now: it costs about 29 dollars, and jobs close every day. It starts when the site is about to be really used, only by my command.
   Needed first: a top-up of the Claude credit.
5. **New sites**: jobs also from other job boards, besides Greenhouse and Lever, for example Ashby and Personio ([scope](03-v1-scope.md#in-v1)).
   To decide first: which ones, looking at how many companies and how many developer jobs each one adds.
6. **End of the beta**: delete the AWS key of `jobfinder-deploy`. It is created again in 2-3 minutes if needed
   ([why it stays on until then](03-v1-scope.md#online-decisions-27-december-2026)).

Not in this order yet: the separate "needs review" list ([R8](02-requirements.md#user-stories)).

## Where we are (28 December 2026)

Done today:
- The quality check is passed: 50 ads out of 50 ([result and limits](03-v1-scope.md#the-result-28-december-2026-passed)).
- Online: only allowed places on the cards, 3 original links corrected, no strict/weak/off on level and languages, one language is enough when the ad says "or".
- Two new rules for Claude: the language of the ad when it asks for none, and "live in Europe" is not a residence requirement.
- Online but off: the reading of the old jobs in blocks, its check with another model, and the command that reads again the jobs read with older rules.
- The 100 open jobs already read online were read again with the new rules: 1.91 dollars, no failed answer. 72 of the 97 jobs on the site now have a language, before
  it was "not stated". I checked the doubtful changes on the text: they follow the rules. The level is only an estimate, and it changed on 5 jobs.

Still open:
- Block 1 is not started. No block has ever been read: its commands were tried only by the automated tests, with fake answers of Claude.
  Since the last change `infra/read-old-ads.ps1` asks for the password of the live site: not tried on the live site yet.
- To decide before block 1: what happens if a block goes badly. The choices: read the whole block again, go on with corrected instructions, or read again only the wrong ads.
  The command that reads again takes all the jobs read with older instructions, not one block.
- The level had 2 differences out of 50 with the second AI, on "2+ years" (junior or mid). I accepted junior.
- The old way to read a filter cookie that still has the strict/weak/off of level and languages can be deleted in 2028 (`FilterCookie`).

## Deadlines

- **End of January 2027, the Claude key expires**: create a new one and save it with `infra/save-secrets.ps1 -NewClaudeKey`
  ([how, and what happens if I forget](../infra/README.md#when-the-claude-key-expires)).
- **Middle of February 2027, the AWS credits run out**: decide before then whether to keep this setup (about 59 dollars a month) or a cheaper one.
  Without a decision the site goes down. An email comes at 70%, about 1 February ([details](03-v1-scope.md#online-decisions-27-december-2026)).

## Done

- **Live postings**: the app downloads the open postings of a few Greenhouse companies ([sources](03-v1-scope.md#in-v1)).
- **Database**: PostgreSQL starts with the app, and the tables are created automatically ([entities](04-domain-model.md#entities)).
- **Saved postings**: a sync adds the new ones, updates the changed ones and closes the ones that disappeared ([rules](04-domain-model.md#rules)).
- **Automatic checks**: the tests run on GitHub Actions on every push ([tech stack](05-tech-stack.md#v1)).
- **Developer roles only**: a title filter drops the other jobs before they are saved ([rules](04-domain-model.md#rules)).
- **Daily refresh**: the sync runs on its own at 07:00 and 19:00 (Berlin), and tries again the companies that fail ([why these times](03-v1-scope.md#in-v1)).
- **Failing companies list**: `GET /companies/failing` says which companies fail and since when ([rules](04-domain-model.md#rules)).
- **Lever**: postings also come from the companies that use Lever ([entities](04-domain-model.md#entities)).
- **154 companies**: tech companies that hire developers in Europe ([which ones](03-v1-scope.md#in-v1)).
- **Allowed countries only**: the jobs that need a visa are dropped before they are saved ([rules](04-domain-model.md#rules)).
- **Analysis**: Claude reads a posting once and saves its facts, started by hand for now ([rules](04-domain-model.md#rules)).
- **Choice of the model**: Opus 5.6, after comparing three models and a trial on 100 postings ([results](05-tech-stack.md#comparison-of-the-models-27-december-2026)).
- **Results page**: a short card for each job, with the original ad, a freshness label and "new only" ([R3 to R13](02-requirements.md#user-stories)).
- **Filters**: place, years and relocation, each strict, weak or off, the levels you want and the languages you speak, with the reason of each match ([filter logic](02-requirements.md#filter-logic)).
- **How JobFinder works**: one page explains the app in the simplest words, with a "Beta" label ([R9](02-requirements.md#how-jobfinder-works-r9)).
- **Online (beta)**: [jobfinderfordevs.com](https://jobfinderfordevs.com) runs on AWS, and every push with green tests updates it without stopping it ([decisions](03-v1-scope.md#online-decisions-27-december-2026), [setup](../infra/README.md)).
- **Contact**: a page with my email, LinkedIn and GitHub ([R15](02-requirements.md#user-stories)).
- **README**: rewritten for recruiters and developers, with a real ad and a picture of the site ([README](../README.md)).
- **New look**: the same clean style on every page, on computer and phone, light and dark ([tech stack](05-tech-stack.md#v1)).
- **API docs**: the REST API documented with Swagger, on a [public page](https://jobfinderfordevs.com/swagger-ui.html) ([tech stack](05-tech-stack.md#v1)).
- **Work mode from Lever**: when the ad does not say if the job is remote, hybrid or in the office, the app uses the field of the job board ([rule](04-domain-model.md#rules)).
- **Only allowed places on the site**: an ad for London and Warsaw says only Warsaw ([R16](02-requirements.md#user-stories)).
- **Working links**: for 3 companies the original link opened a list of jobs or an error, now it opens the ad ([R7](02-requirements.md#user-stories)).
- **Quality check**: passed, 50 ads out of 50 read without a mistake: 13 judged by me, 37 by a second AI ([how, and what it does not prove](03-v1-scope.md#quality-check-the-rules-28-december-2026)).
- **Size of a sync**: the log ends with how many postings were downloaded and from how many companies, before any filter ([rule](04-domain-model.md#rules)).
