# Roadmap to v1

What comes next, what has a deadline, and what is done. The reasons and the details are in the linked documents.

## Next

1. **Automatic reading on**: new jobs are read on their own, the old ones are read too, and the "Beta" label goes away.
   The code is ready and off. The old jobs are read in blocks of 50, 100, 200 and then all the others, each one checked by another model
   ([rules](04-domain-model.md#rules), [commands](../infra/README.md#reading-the-old-ads)). When the last block is approved, `jobfinder.analysis.automatic` goes on.
   Needed first: a top-up of the Claude credit, about 29 dollars for all the blocks.
2. **Applied, hidden, needs review**: I mark a job as applied or hidden, so it never comes back, and I see a separate "needs review" list
   ([R6 and R8](02-requirements.md#user-stories)). To decide first: who can mark a job, and where it is saved.
3. **More sources**: jobs also from other job boards, besides Greenhouse and Lever, for example Ashby and Personio ([scope](03-v1-scope.md#in-v1)).
   To decide first: which ones, looking at how many companies and how many developer jobs each one adds.
4. **End of the beta**: delete the AWS key of `jobfinder-deploy`. It is created again in 2-3 minutes if needed
   ([why it stays on until then](03-v1-scope.md#online-decisions-27-december-2026)).

Why this order: a visitor must find a live site, with new jobs every day. Marking jobs is useful mostly to me, so it comes after.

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
