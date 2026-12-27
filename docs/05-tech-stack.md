# Tech stack

One line per choice: what we use and why. A new technology is added only when a feature needs it.

## v1

| Part | Technology | Why |
|---|---|---|
| Language | Java 25 | Latest LTS, and the language I already work with |
| Backend | Spring Boot 4 (REST API) | The standard for Java backends in Europe |
| Code structure | Packages by feature (e.g. company, posting, sync), with controller, service, repository and entity inside each | A modular monolith: each module can become its own service later |
| Build | Maven (wrapper pinned to 3.9) | IntelliJ cannot import Maven 3.10 reliably yet |
| Database | PostgreSQL | Relational data with unique constraints; free and widely used |
| Data access | Spring Data JPA (Hibernate) | Less boilerplate for simple entities |
| Migrations | Flyway | Every schema change is versioned in Git. A pushed migration is never edited: changes go in a new one (V2, V3...) |
| Automatic sync | Spring scheduler (@Scheduled) | Already part of Spring: nothing to install for two syncs a day |
| Frontend | Thymeleaf | Simple server-side pages: the focus is the backend |
| API docs | Swagger (OpenAPI) | API documentation generated from the code |
| AI | Claude API, starting with Opus 5.6 | Turns the text of a posting into structured facts. Accuracy comes before cost. Rough estimate, to be measured on about 20 postings before the first full run: 0.04-0.06 dollars per posting, so 60-100 dollars for the first 1,630 postings. With the limit of 50 postings a day: 2-3 dollars a day at most. The old estimate of 0.40 dollars a day was too low |
| Tests | JUnit, Mockito, Testcontainers | Unit tests, plus integration tests on a real PostgreSQL |
| Containers | Docker | Same environment on my PC, in CI and in production |
| HTML to text | jsoup | Claude reads the ads without HTML tags: fewer tokens, and the copied sentences can be found in the text |
| Local database | spring-boot-docker-compose | Starts PostgreSQL automatically with the app during development |
| CI/CD | GitHub Actions | Tests run on every push |
| Cloud | AWS | Deployed as soon as v1 works end to end |

## After v1

- Kafka, microservices, Kubernetes

## Status

- In the code now: Java, Spring Boot, Maven, JUnit, PostgreSQL, Docker (database only), Spring Data JPA, Flyway, Testcontainers, GitHub Actions, Spring scheduler, Claude API (official Java client), jsoup
- Next: measure the analysis on real postings, then Thymeleaf for the results page
