# Design

## Structure

One Spring Boot application, one PostgreSQL database and a small React UI. An API request passes through three layers:

```
CandidateController     HTTP and input validation
CandidateService        rules, transactions, logging
CandidateRepository     database access; CandidateSpecifications builds the search query
```

`ApiExceptionHandler` turns every exception into a consistent error response. Request and response
types are separate from the JPA entity, so the table can change without changing the API.

### UI

The UI is a small React app in its own repository, `candidate-ui`, using plain JavaScript and CSS. Its
development server passes API calls on to this service, so no CORS setup is needed. In production, one
web server or proxy should serve both from the same address. Validation rules live only in the backend;
the form shows its messages.

## Data model

```
candidates                                       candidate_skills
  id (UUIDv7, PK)                                  candidate_id (FK, cascade)
  full_name, email (unique), phone                 skill
  location, current_title                          PK (candidate_id, skill)
  years_of_experience, status
  version, created_at, updated_at
```

Rules are enforced twice: in Java for clear error messages, and as database constraints so that no
other writer can break them. Flyway owns the schema; Hibernate only validates against it.

## Decisions

| Decision | Why | Cost |
|---|---|---|
| PostgreSQL | Relational data, real constraints, and fast substring search built in | Needs a server, so Docker for local use |
| UUIDv7 IDs | Not guessable, and time-ordered so index inserts stay cheap | 16 bytes instead of 8; reveals the creation time |
| Duplicate emails caught by a unique constraint | Checking first and then inserting can race | The error must be translated into a 409 |
| Client sends `version` on update | Two recruiters cannot silently overwrite each other | Clients must read before writing |
| PUT, no PATCH | One simple rule: the body is the new state | Clients send every field; an omitted optional field is cleared |
| Hard delete | Personal data should really go when erased | No undo |
| Skills as lower-case text | Simple, and exact matching works | "js" and "javascript" are different skills |
| Any status can follow any other | The brief defines no workflow | Nothing prevents REJECTED to HIRED |

## Search

One endpoint handles search and filters, and only the supplied criteria reach the SQL. Values are
always bound parameters, and `%` and `_` in search text are treated literally.

"Contains" searches normally force a full table scan. PostgreSQL trigram indexes (`pg_trgm`) avoid
that. Terms shorter than three characters cannot use them well.

Results always use the ID as a final sort key. Otherwise candidates with equal sort values could
repeat or go missing between pages. Skills for a page are loaded in one extra query, not one per candidate.

### Measured

200,000 generated candidates with 600,000 skills, on a laptop, one request at a time:

| Request | Total time |
|---|---|
| Any authenticated request, before database work | about 60 ms |
| Search for one email | about 65 ms (about 3 ms in PostgreSQL) |
| Five filters combined | about 77 ms |
| No filter, first page | about 72 ms |
| No filter, page 9,000 | about 122 ms |

The fixed 60 ms is password hashing. Spring Security stores the password as a bcrypt hash, which is
slow on purpose, and HTTP Basic repeats the check on every request. That is acceptable at this size
and is the first thing to replace under load.

## Security and logging

- HTTP Basic on everything except the health check. Credentials come from the environment, and the
  app will not start without them.
- The UI keeps the login in `sessionStorage`, so a reload does not log you out. Any script injected into
  the page could read it, which is another reason to move to tokens.
- The sample settings use a public demo login, `demo` / `demo`, which must be changed for real use.
- There is one shared account: no roles and no record of who changed what. Repeated wrong passwords are not
  blocked either; a real deployment would limit them in the proxy or the login provider.
- Basic credentials are only safe over HTTPS, so a real deployment needs TLS in front.
- Logs contain candidate IDs only. PostgreSQL error details include the email address whenever a duplicate
  is rejected, so they are switched off twice: `logServerErrorDetail=false` for the application log, and
  `log_error_verbosity=terse` for the database log.
- If the database is unreachable, requests fail after about 3 seconds with a 503 instead of hanging.
  If it stops answering in the middle of a query, the limit is about 10 seconds.
- Unexpected errors are logged in full, but the client only sees a generic message.

## Testing

Tests call the HTTP API against a real PostgreSQL in Testcontainers. Most of the risk is in SQL,
constraints and error mapping, which mocks or an in-memory database would hide. They cover CRUD,
filter combinations, invalid input, concurrent updates, page stability and authentication.
The UI has no automated tests; it was checked in a browser.

## Growing to many more users and records

In the order I would expect to need them, each prompted by a measurement:

1. **Replace HTTP Basic with tokens** (OAuth2/OIDC). This removes the 60 ms per request and brings
   real users, roles and an audit trail.
2. **Run several copies of the app** behind a load balancer. It keeps no session state, so this needs
   no code change. Add metrics and tracing, and PgBouncer once connections run short.
3. **Fix pagination.** Page 9,000 is slower because PostgreSQL walks every skipped row, and each
   request counts all matches. Move to cursors ("after this candidate") and drop or estimate totals.
4. **Add read replicas** for search, since reads far outnumber writes. Replicas lag slightly, so a
   read straight after a write should go to the primary.
5. **Move search to OpenSearch** when ranking, typo tolerance or CV text is needed. PostgreSQL stays
   the source of truth, and changes reach the index through an outbox table so none are lost. Search
   results then lag by a few seconds.
6. **Separate customers' data.** With many agencies, add a `tenant_id` to every table and index, make
   email unique per tenant, and partition by tenant if one table grows too large.

I would keep one application throughout. Splitting it into services helps when several teams need to
deploy independently, and record count alone is not a reason.
