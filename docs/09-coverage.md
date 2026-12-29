# Coverage: how many of the jobs we have

The goal is 9 developer jobs out of 10, in the countries of the app. **After Teamtailor and Personio we stop adding sources (decided on 29 December 2026)**, also if we are below the goal: the rest of the table below says what is missing. This is how it is measured, and what each new source brings. It is measured again if a source is added.

## The measure (29 December 2026)

1. **Companies chosen without looking at their system.** Three lists: the companies with their head office in ten cities (Berlin, Munich, Amsterdam, Paris, Madrid, Barcelona, Milan, Warsaw,
   Dublin, Stockholm) on [Wikidata](https://www.wikidata.org), the startups in the EU-Startups directory, and the companies of "Who is hiring" on Hacker News. From each list they are drawn at random.
   Why not from our lists of job boards: they would say that we have almost everything, because they only know the systems that we read.
2. **The careers page of each one is opened**, also with a browser if it needs one: 1,056 of them. 213 companies had a developer job in our countries, 747 jobs in all.
3. **Each job is counted** with the same filters as the app, on the title and on the place, and we look at whether the company is in our list.
4. **Coverage = the jobs of the companies that we have, out of all of them.** With 213 companies the number has a margin: 3.6 can be from 2.5 to 4.9.

What it does not see: Workday (it stopped us at the first request, about 12 companies) and a few very big companies with thousands of jobs (Siemens, Google). So the truth can be lower.
The target was 300 companies that are hiring: 213 were found.

A new source is not counted only because it has the companies of the sample: we look at how many of them we find **without** knowing them from the sample. For Teamtailor they are 36 sites out of 41.

## Where the jobs that we do not have are

Points out of 10, with the title filter that also lets in DevOps, data and AI.

| | Points | |
|---|---|---|
| Already here | 3.6 | 2.1 with the title filter before that one |
| Teamtailor | 1.1 | [in](03-v1-scope.md#teamtailor-and-the-reader-of-job-pages-decisions-29-december-2026) |
| Phenom and SuccessFactors, the careers sites of many big companies | 0.5 | not now |
| Ashby and Greenhouse, companies not in our list | 0.5 | the weekly search finds them |
| Personio | 0.4 | [in](03-v1-scope.md#personio-decisions-29-december-2026) |
| SmartRecruiters | 0.4 | no: its robots.txt forbids it |
| Small companies' own sites that describe the whole job for the search engines | 0.2 | the same reader, but each site has its own addresses |
| Recruitee, JOIN | 0.2 | |
| Other systems, each one with a few jobs | 0.4 | |
| Own sites that describe nothing for programs, or only two lines of the job | 2.8 | each one would need its own code |
