# AI usage

## 1. Where and how

I used Claude Code (Claude Opus 5.6). I gave it the assignment, had it break down the requirements and
propose a stack, and approved that stack: Java 21, Spring Boot, PostgreSQL, Flyway, Docker Compose,
JUnit and Testcontainers. It then wrote the first version of the code, tests and documents.
I later asked for a dashboard-style React UI, with both codebases kept simple, and it wrote that too.
I found the first version too plain and asked for a better-looking one, so it redesigned the styling.
I then supplied a reference design, which it followed for layout and colours. It first left
out parts with no backend behind them. I asked for an exact match, so it measured the design, added the
ATS score and interview time to the API, and drew the remaining items as visual only. I also told it not
to add features beyond that, and then had it remove the menu items, bell and checkboxes that did nothing.
Finally I checked the extras against the assignment and had it remove the dashboard page, ATS score and
interview scheduling, because none of them are required.
A second pass removed a duplicate search box, a grid view and other navigation the task did not need.

## 2. How the output was validated

- I used the app myself, read the code and ran the automated tests.
- Automated tests against a real PostgreSQL, not mocks.
- Claude Code ran the full Docker setup and called every endpoint with valid and invalid input,
  including restarting the app to confirm that data persists.
- Claude Code used the UI in a browser: login, filters, adding, editing, conflicts and deleting.
- Search was timed on 200,000 generated candidates, and the query plan checked for index use.

## 3. Problems found in AI-generated output, and the changes made

| Problem | How it was found | Change |
|---|---|---|
| A very large page number returned 500 | Calling the running API | Now a 400, with a regression test |
| The Docker image failed to build because it compiled the tests | Building it | The image build skips tests |
| The first benchmark was meaningless: a script error meant the table was empty | Timings looked too fast | Loaded the data properly and measured again |
| Every request took at least 60 ms | Comparing API time with database time | Traced to password hashing; documented, with tokens as the fix |
| Candidate emails were written to the database log | Checking every log after a duplicate email | Error details switched off in PostgreSQL |
| With the database down, requests hung for 30 seconds and returned 500 | Stopping the database | Now a 503 after about 3 seconds, with a test |
| The add/edit popup opened with the cursor on its close button, so pressing Enter closed it | Using the app in Chrome with the keyboard | The cursor starts in "Full name" |
| After an edit conflict, cancelling kept the old row, so every retry failed again | Testing a conflict in the browser | Closing the form always reloads the table |

## 4. AI recommendations I did not follow, and why

My main test was whether the assignment asks for it.

| What the AI suggested or built | What I chose instead |
|---|---|
| A separate demo account with its own on/off setting | One login, with a button that fills in the demo details. That was all I needed |
| Menu items, a notification bell and row checkboxes copied from the reference design as display only | Removed, because the assignment does not ask for them and they did nothing |
| Keeping a second search box for job titles | One search box that covers name, email and job title |
| A side panel for adding a candidate | A popup |

The dashboard page, ATS score and interview scheduling are different: they came from my own requests and the
reference design. I later asked whether the assignment needed them. The AI advised removing them, and I agreed.
