# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

Job search app for developers who want to work where an EU citizen needs no visa: the EU, Norway,
Iceland, Liechtenstein and Switzerland. It collects postings from company career sites
and filters them by your requirements.

## Run

Docker Desktop must be running: the app starts its PostgreSQL database on its own.

    ./mvnw spring-boot:run

- While the app is on, it downloads and saves the postings every day at 07:00 and 19:00 (Berlin time).
  If it was off at those times, it catches up when it starts
- The commands and the service pages (`/sync`, `/analysis`, `/analyses`, `/companies/failing`) ask for a password.
  On your PC it is user `admin`, password `local`
- To do it right away: `POST http://localhost:8080/sync`
  (in IntelliJ, open `http/sync.http` and click the green arrow)
- **The results page**: http://localhost:8080/ shows the jobs Claude has already read, one card each
  Set your filters at the top of the page (they are saved in your browser), and click a job to see how it matches them
- **How JobFinder works**: http://localhost:8080/how-jobfinder-works explains the app and the filters in a few words
- Open postings saved in the database: http://localhost:8080/jobs
- Companies whose sync is failing: http://localhost:8080/companies/failing
- To have Claude read a few postings: set the environment variable `ANTHROPIC_API_KEY`, then use `http/analysis.http`.
  It spends real money: the answer says how much, and Claude reads at most 50 postings a day
  (`jobfinder.analysis.daily-limit`), unless the request itself asks for more. The facts found: http://localhost:8080/analyses

Docs: see the `docs` folder.
