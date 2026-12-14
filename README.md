# Jobtracker

![CI](https://github.com/Danzavodnik/jobtracker/actions/workflows/ci.yml/badge.svg)

A REST API for keeping track of job applications, built with Spring Boot.
It integrates with **Platsbanken** (the Swedish Public Employment Service's job board) to search
and import real job ads, runs saved searches every morning to find new ads, and scores ads
against the user's own skills.

## Features

- **Application pipeline** – track each application through `INTERESTED → APPLIED → INTERVIEW → OFFER / REJECTED`, with deadlines and notes
- **Platsbanken search with filters** – the same filters as Platsbanken: municipality and county, no driving
  licence or experience required, working hours, employment type, remote work, trainee jobs and publication date.
  Sort by newest, relevance, application deadline or best skill match. Ads can be imported with one click
- **Application log and activity report** – the date an application was sent is recorded automatically when it is
  marked as applied (and can be corrected). A monthly overview lists every application with date, job, employer,
  location and whether it was advertised or spontaneous – the information needed for the monthly activity report
  to Arbetsförmedlingen – and can be downloaded as CSV for Excel or printed
- **Saved searches** – with the same filters as the search; run automatically every morning and only ads that
  are new since the last run are stored
- **Skill matching** – ads are scored 0–100 against your skills and can be sorted by best match
- **Entry-level search** – a broader feed of jobs outside your own field (trainee, junior, retail, warehouse,
  construction, restaurant, cleaning) filtered on: no experience or driving licence required, full time or
  at least 80 %, never telemarketing
- **Accounts** – registration, login with JWT and refresh token rotation, export of all personal data,
  account deletion
- **Web interface** – a single-page frontend with a retro desktop theme, in plain HTML, CSS and JavaScript,
  served by the application

## Tech stack

| Area | Technology |
|---|---|
| Language / framework | Java 21, Spring Boot 4 |
| Web | Spring MVC, Bean Validation, ProblemDetail (RFC 9457) error responses |
| Security | Spring Security, OAuth2 Resource Server (JWT, HS256), Argon2id password hashing |
| Data | PostgreSQL, Spring Data JPA / Hibernate, Flyway migrations |
| Integration | `RestClient` against the JobTech JobSearch API |
| Testing | JUnit 5, Mockito, AssertJ, MockMvc, `MockRestServiceServer`, Testcontainers |
| Delivery | Docker (multi-stage build), Docker Compose, GitHub Actions, Dependabot |
| Docs | OpenAPI 3 / Swagger UI (springdoc) |
| Frontend | Plain HTML, CSS and JavaScript (no framework, no build step) |

## Architecture

The code is organised by feature, and each feature follows the same layering:
**controller → service → repository**, with request/response DTOs kept separate from JPA entities.

```
se.danzavodnik.jobtracker
├── auth            registration, login, JWT and refresh tokens, login rate limiting, security config
├── user            user accounts
├── account         /api/me – profile, data export, account deletion
├── jobapplication  the application pipeline (CRUD)
├── platsbanken     HTTP client and models for the JobTech API, search and import
│   ├── search      search criteria (filters and sort order) shared by search, saved searches and entry-level
│   └── entrylevel  entry-level profiles and filtering rules
├── taxonomy        counties, municipalities and other filter options from the JobTech Taxonomy API (cached)
├── report          monthly activity report and CSV export
├── savedsearch     saved searches, stored hits and the daily scheduled run
├── skill           user skills
├── matching        scoring ads against skills
├── demo            demo account with fictional data
└── common          global error handling, data retention job, OpenAPI and clock config

src/main/resources/static   web interface (index.html, assets/app.js, assets/styles.css)
```

Some design decisions:

- **Every query is scoped to the owner.** Repositories only expose methods that filter on the owner, and
  a resource that belongs to another user returns `404`, not `403`, so the API does not reveal that it exists.
- **External API models are separate from our own DTOs**, so a change in Platsbanken's format only affects the client.
- **No database transaction is held open during HTTP calls** to Platsbanken, so a slow external API
  cannot exhaust the connection pool.
- **Duplicates are prevented on two levels**: a check in the service for a clear error message, and a unique
  index in the database for concurrent requests.

## API overview

Full interactive documentation is available at **`/swagger-ui.html`** when the application is running.

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Create an account (can be disabled) |
| `POST` | `/api/auth/login` | Log in, returns access and refresh tokens |
| `POST` | `/api/auth/refresh` | Exchange a refresh token for a new token pair |
| `POST` | `/api/auth/logout` | Revoke a refresh token |
| `GET` | `/api/me` | Current user |
| `GET` | `/api/me/export` | Download all personal data as JSON |
| `DELETE` | `/api/me` | Delete the account and all data (requires password) |
| `GET` / `PUT` | `/api/me/skills` | Read or replace your skills |
| `GET` / `POST` | `/api/applications` | List (optionally `?status=`) or create applications |
| `GET` / `PUT` / `DELETE` | `/api/applications/{id}` | Read, update or delete an application |
| `PATCH` | `/api/applications/{id}/status` | Move an application in the pipeline (records the application date) |
| `PATCH` | `/api/applications/{id}/applied-date` | Correct the date an application was sent |
| `GET` | `/api/search-options` | Counties with municipalities, working hours and employment types for the filters |
| `GET` | `/api/platsbanken/search` | Search Platsbanken. All parameters are optional: `q`, `municipality`, `region`, `noDrivingLicense`, `noExperience`, `worktimeExtent`, `employmentType`, `remoteOnly`, `traineeOnly`, `publishedWithinDays`, `sort` (`NEWEST`, `RELEVANCE`, `DEADLINE`, `MATCH`), `limit`, `offset` |
| `POST` | `/api/platsbanken/ads/{adId}/import` | Import an ad as a new application |
| `GET` | `/api/platsbanken/entry-level?profile=` | Entry-level feed, optionally limited with `municipality` / `region`; see `/entry-level/profiles` |
| `GET` / `POST` | `/api/saved-searches` | List or create saved searches |
| `POST` | `/api/saved-searches/{id}/run` | Run a saved search now |
| `GET` | `/api/saved-searches/{id}/hits` | Ads found by a saved search (`?onlyUnseen=true`) |
| `POST` | `/api/saved-searches/{id}/hits/mark-seen` | Mark all hits as seen |
| `GET` | `/api/reports/activity?month=2026-12` | Applications sent during a month, for the activity report |
| `GET` | `/api/reports/activity/csv?month=2026-12` | The same report as a CSV file |
| `GET` | `/actuator/health` | Health check |

All endpoints except authentication, health and documentation require `Authorization: Bearer <access token>`.

## Getting started

### Prerequisites

- Java 21
- Docker (Docker Desktop on Windows/macOS)

### Run locally

On Windows, double-click **`start.cmd`** (or run `.\start.ps1`). The script checks that Docker is running,
creates a local JWT signing key on first run (stored in `.jwt-secret`, which is git-ignored, so you stay
logged in across restarts), starts the application and opens the browser when it is ready.

On other systems:

```bash
./mvnw spring-boot:run
```

Spring Boot's Docker Compose support starts PostgreSQL from `compose.yaml` automatically, and Flyway
creates the schema. The web interface is available at `http://localhost:8080` and the API documentation
at `http://localhost:8080/swagger-ui.html`.

Without `JWT_SECRET` set, a random signing key is generated at startup (development only).
Tokens then stop working after a restart.

### Run the tests

```bash
./mvnw verify
```

Docker must be running: integration tests start a real PostgreSQL container with Testcontainers.

### Run the production-like demo stack

```bash
cp .env.example .env        # then fill in POSTGRES_PASSWORD and JWT_SECRET
docker compose -f compose.demo.yaml up --build
```

This builds the application image and starts it with the `prod` and `demo` profiles: registration is
disabled, and a demo account (`demo@jobtracker.example`, password from `DEMO_PASSWORD`) is created with
fictional data. The demo account is reset at startup and every night.

## Configuration

| Variable / property | Description | Default |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` for deployment, add `demo` for the demo account | – |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | Database connection (prod) | from `compose.yaml` in dev |
| `JWT_SECRET` | Base64-encoded signing key, at least 32 bytes. **Required** in `prod` | random in dev |
| `DEMO_PASSWORD` | Password for the demo account | `demo-password-2026` |
| `jobtracker.registration.enabled` | Allow new accounts | `true` (`false` in `prod`) |
| `jobtracker.watch.cron` | When saved searches run | every day 07:00 Stockholm time |
| `jobtracker.watch.enabled` | Turn all scheduled jobs on/off | `true` |
| `jobtracker.retention.hit-days` | How long saved search hits are kept | `90` |
| `jobtracker.saved-search.max-per-user` | Limit on saved searches per user | `10` |

## Security and privacy

- Passwords are hashed with **Argon2id** (19 MiB memory, 2 iterations, parallelism 1, as recommended by OWASP).
- **Access tokens** are short-lived JWTs (15 minutes). **Refresh tokens** (14 days) are random values stored
  only as SHA-256 hashes, rotated on every use, and **reuse of a revoked token revokes all of the user's sessions**.
- Login returns the same response for an unknown email and a wrong password, and the password check runs
  in both cases to avoid timing differences.
- Failed logins are **rate limited** per email and per IP address (`429 Too Many Requests` with `Retry-After`).
- Users can **export** all their data and **delete** their account; deletion cascades to all their data in the database.
- A nightly **retention job** removes saved search hits older than 90 days and expired refresh tokens.
- Only data needed for the features is stored from job ads (no contact persons).
- CSV exports neutralise cells starting with `=`, `+`, `-` or `@`, so an ad title cannot become a formula
  in Excel (CSV injection).
- The web interface renders all data with `textContent` (never `innerHTML`) and only allows `http`/`https`
  links, so content from job ads cannot inject scripts. Tokens are kept in `sessionStorage` and cleared
  when the tab is closed.

## Testing

The test suite follows the test pyramid:

- **Unit tests** for services and business rules (e.g. every entry-level filter rule, skill matching,
  token rotation, rate limiting), with Mockito and a controllable clock
- **Web slice tests** (`@WebMvcTest`) for URLs, status codes, validation and JSON
- **Client tests** with `MockRestServiceServer`, using real Platsbanken response samples
- **Integration tests** against a real PostgreSQL in Docker (Testcontainers), covering migrations,
  constraints, the full login flow and that users cannot access each other's data

The external Platsbanken API is never called from tests.

## Data source

Job ads come from the [JobSearch API](https://jobsearch.api.jobtechdev.se) by JobTech Development
(Arbetsförmedlingen). The ads are published under CC0. Each ad links back to the original ad on Platsbanken.
Counties, municipalities and other filter values come from the
[JobTech Taxonomy API](https://taxonomy.api.jobtechdev.se) and are cached for 24 hours.

## Limitations and possible improvements

- The login rate limiter is in-memory; running several instances would need shared storage (e.g. Redis or Bucket4j).
- Scheduled jobs should run on one instance only; with several instances a lock such as ShedLock would be needed.
- The entry-level filter combines Platsbanken's flags with text rules, which cannot catch every case.
  Ads where the text contradicts the flags are shown with a warning rather than hidden.
- Registration reveals whether an email is already registered. Email verification would remove this.
- The activity report cannot be submitted from the app – that requires logging in with e-identification at
  Arbetsförmedlingen. The app provides the information to fill in.
- Sorting by best match only reorders the ads on the current page, since Platsbanken does not know the user's skills.
- The web interface has no automated browser tests in the build.
