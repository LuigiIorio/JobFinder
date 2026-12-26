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
| Daily sync | Spring scheduler (@Scheduled) | Already part of Spring: nothing to install for one job a day |
| Frontend | Thymeleaf | Simple server-side pages: the focus is the backend |
| API docs | Swagger (OpenAPI) | API documentation generated from the code |
| AI | Claude API, starting with Opus 5.6 | Turns the text of a posting into structured facts. Accuracy comes before cost: about 0.40 dollars a day (estimate) is fine if the app finds the right jobs |
| Tests | JUnit, Mockito, Testcontainers | Unit tests, plus integration tests on a real PostgreSQL |
| Containers | Docker | Same environment on my PC, in CI and in production |
| Local database | spring-boot-docker-compose | Starts PostgreSQL automatically with the app during development |
| CI/CD | GitHub Actions | Tests run on every push |
| Cloud | AWS | Deployed as soon as v1 works end to end |

## After v1

- Kafka, microservices, Kubernetes

## Status

- In the code now: Java, Spring Boot, Maven, JUnit, PostgreSQL, Docker (database only), Spring Data JPA, Flyway, Testcontainers, GitHub Actions, Spring scheduler
- Next: analysis with the Claude API
