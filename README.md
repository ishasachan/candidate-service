# Candidate Service

A REST API for managing candidates: create, view, update, delete, search and filter.

Java 21 · Spring Boot 4 · PostgreSQL 17 · Flyway · Testcontainers

- [Design document](docs/DESIGN.md), including how it would scale
- [AI usage](docs/AI_USAGE.md)

## Live demo

- App: https://isha-candidate-ui.onrender.com (select **Use demo login**, then **Log in**)
- API docs: https://isha-candidate-service.onrender.com/swagger-ui.html (login `demo` / `demo`)

The demo runs on free hosting and sleeps when unused, so the first load can take a few minutes. It holds sample
data only.
The hosting setup is in `render.yaml`.

## Run it

You need Docker.

```bash
cp .env.example .env
docker compose up --build
```

The API is at http://localhost:8080/api/v1/candidates, with interactive docs at
http://localhost:8080/swagger-ui.html. The login is `demo` / `demo`, set by `API_USERNAME` and
`API_PASSWORD` in `.env`; change it before storing real candidate data.

The web UI is in a separate repository, [candidate-ui](https://github.com/ishasachan/candidate-ui). Start this API first, then follow its README.

To add six sample candidates:

```bash
docker compose exec -T db psql -U candidates -d candidates < scripts/demo-data.sql
```

If port 8080 or 5439 is taken, set `APP_PORT` or `DB_PORT` in `.env`.

To run the app outside Docker (needs JDK 21 or later):

```bash
docker compose up -d db
./mvnw spring-boot:run
```

`docker compose down` stops everything and keeps the data. Adding `-v` deletes the data too.

## Run the tests

Docker must be running, because the tests start their own PostgreSQL. No `.env` is needed.

```bash
./mvnw test
```

## API

Every API endpoint needs HTTP Basic credentials.

| Method | Path | Result |
|---|---|---|
| POST | `/api/v1/candidates` | 201 and a `Location` header |
| GET | `/api/v1/candidates/{id}` | 200 |
| GET | `/api/v1/candidates` | 200, one page of matches |
| PUT | `/api/v1/candidates/{id}` | 200, replaces the whole candidate |
| DELETE | `/api/v1/candidates/{id}` | 204 |

```bash
curl -u demo:demo localhost:8080/api/v1/candidates \
  -H 'Content-Type: application/json' \
  -d '{"fullName":"Priya Sharma","email":"priya@example.com","location":"Pune, India",
       "currentTitle":"Backend Engineer","yearsOfExperience":5,"status":"NEW","skills":["java","sql"]}'

curl -u demo:demo \
  'localhost:8080/api/v1/candidates?q=engineer&skill=java&skill=sql&minExperience=3&sort=fullName,asc'
```

`fullName`, `email`, `yearsOfExperience` and `status` are required. `status` is one of `NEW`,
`SCREENING`, `INTERVIEWING`, `OFFERED`, `HIRED`, `REJECTED`.

An update must also send the `version` from the last read. If someone else changed the candidate
in the meantime, the response is 409.

### Search parameters

All are optional, and they combine with AND.

| Parameter | Matches |
|---|---|
| `q` | text anywhere in the name, email or current title |
| `status` | any of the given statuses (repeatable) |
| `skill` | candidates with all of the given skills (repeatable) |
| `location` | text anywhere in the location |
| `minExperience`, `maxExperience` | years, inclusive |
| `page`, `size` | page from 0; size defaults to 20, at most 100 |
| `sort` | `fullName`, `yearsOfExperience`, `status`, `createdAt` or `updatedAt`, then `,asc` or `,desc` |

### Errors

Errors use the standard problem format (RFC 9457):

```json
{"status": 400, "title": "Bad Request", "detail": "Validation failed",
 "errors": {"email": "must be a well-formed email address"}}
```

400 invalid input · 401 not logged in · 404 not found · 409 duplicate email or outdated version · 500 unexpected · 503 database unavailable
