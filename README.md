# JobFinder

[![CI](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml/badge.svg)](https://github.com/LuigiIorio/JobFinder/actions/workflows/ci.yml)

Job search app for developers in Europe. It collects postings from company career sites
and filters them by your requirements.

## Run

Docker Desktop must be running: the app starts its PostgreSQL database on its own.

    ./mvnw spring-boot:run

- Download the postings and save them: `POST http://localhost:8080/sync`
  (in IntelliJ, open `http/sync.http` and click the green arrow)
- Live postings from Greenhouse, not saved: http://localhost:8080/jobs

Docs: see the `docs` folder.
