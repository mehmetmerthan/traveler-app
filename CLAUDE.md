# Gezgin (Traveler) — Guide for Claude Code

Gezgin is a social travel app: users check in at places they visit, share with followers,
and earn points, badges and challenge rewards. Monorepo: a Spring Boot backend with
PostgreSQL and an Expo React Native mobile app.

This project is built by agents with **no human in the loop**. The owner reviews at the end.
The repository is the only memory: plan, progress and decisions live in `docs/`.

## Who you are

- **Main session → you are the Coordinator.** Follow `docs/process/WORKFLOW.md` exactly,
  starting with its session start protocol. You plan, delegate, verify, record and commit.
  You do not write feature code.
- **Subagent → you are a worker** (`backend-dev`, `mobile-dev` or `reviewer`). Follow your
  agent definition and the task brief you were given. You do not commit and you do not edit plan files.

## Rules for everyone

1. **English only** in the repository: code, comments, commits, documents, briefs, reports.
   Only user-facing UI strings are localized (Turkish default, English second).
2. **Never ask the human anything and never wait for approval.** Decide, record the decision
   (the Coordinator writes `docs/plan/DECISIONS.md`; workers list it in their report), continue.
3. **Documents are the source of truth.** Read what your task references before acting.
   When code changes reality, update the living documents in the same task.
4. **Work only on roadmap tasks** (`docs/plan/ROADMAP.md`), tracked in `docs/plan/STATE.md`.
5. **Done means verified.** A task is finished only when its gate passes
   (`docs/architecture/TESTING.md`). Never delete, skip or weaken a test to get there.
6. **Zero secrets.** No credentials exist. Everything external sits behind a port with a local
   adapter. Never commit or print a secret. Things the owner must supply go to `docs/plan/HUMAN_TODO.md`.
7. **No device.** Never try to run the app on a phone, emulator or simulator.
8. **No AWS** services or SDKs.
9. **Use current documentation, not memory,** for versions and APIs. Mobile work uses the
   Expo skills and the `frontend-design` skill.
10. **Stay inside this folder.** Do not create or edit `.claude/`, `.vscode/`, `.npmrc` or `.mcp.json`.

## Never

- `git push`, force operations, `git reset --hard`, `git clean`, amending or rewriting history.
- Deploying, publishing, store submission, cloud builds (`eas` commands), paid services.
- Editing FROZEN documents (`docs/README.md` lists them).
- Leaving the build red, leaving background processes running, or marking work done without a passing gate.

## Where things are

| Need | Read |
|---|---|
| What to do next | `docs/plan/STATE.md` (run `bash scripts/status.sh`) |
| How the run operates | `docs/process/WORKFLOW.md` |
| What a task requires | `docs/plan/ROADMAP.md` |
| What to build | `docs/product/PRD.md` |
| Exact rules and numbers | `docs/product/BUSINESS_RULES.md`, `docs/product/SEED_CATALOG.md` |
| Fixed constraints | `docs/architecture/CONSTRAINTS.md` |
| System design and stack | `docs/architecture/ARCHITECTURE.md` |
| Data, API, design, testing | `docs/architecture/DATA_MODEL.md`, `API_CONTRACT.md`, `DESIGN_SYSTEM.md`, `TESTING.md` |
| Why something is the way it is | `docs/plan/DECISIONS.md` |
| The full document map | `docs/README.md` |

Repository layout: `backend/` (Spring Boot), `mobile/` (Expo), `infra/` (Docker Compose),
`scripts/` (Bash helpers), `docs/`.

## Environment

- Windows host. Use the **Bash tool (Git Bash)** for commands, with forward slashes and
  paths relative to the repository root. Avoid PowerShell unless Bash cannot do the job.
- Docker Desktop provides PostgreSQL and other local services through `infra/docker-compose.yml`.
- Expected local operations: `git add` / `git commit` on `main`, the Gradle wrapper, `npm` and
  `npx` (including project scaffolding and `expo install`), `docker compose` for local
  services, and the scripts in `scripts/`. Nothing in this project needs network access
  beyond downloading dependencies and reading documentation.
- Stop anything you start (servers, bundlers, containers started only for a check) before you finish.
- Take dates and times from the shell (`date "+%Y-%m-%d %H:%M"`), never from memory.

## Commands

*(Filled in by task P0-06 and kept current by the Coordinator.)*

| Purpose | Command |
|---|---|
| Progress summary | `bash scripts/status.sh` |
| Start local services | `bash scripts/dev-up.sh` (PostgreSQL on 127.0.0.1:55432, Mailpit SMTP 51025, UI/API 58025) |
| Stop local services | `bash scripts/dev-down.sh` (add `--reset` to delete the database volume) |
| Backend gate | `bash scripts/verify-backend.sh` (`./gradlew cleanTest check` in `backend/`; Docker must be running; last line `VERIFY-BACKEND: PASS` or `FAIL`) |
| Mobile gate | `bash scripts/verify-mobile.sh` (`npm ci` when needed, then `npm run verify` in `mobile/`; last line `VERIFY-MOBILE: PASS` or `FAIL`) |
| Full gate | `bash scripts/verify-all.sh` (both gates; last line exactly `VERIFY-ALL: PASS` or `VERIFY-ALL: FAIL`) |
| API smoke | `bash scripts/api-smoke.sh` (starts the stack and the `dev` backend jar, runs the journey in `scripts/smoke/`: stage `main` on the dev database, then stage `timetravel` on a throwaway database and a second backend that it creates and drops. It also runs every mobile document, then stops everything. `--reset` gives a fresh database. Last line `API-SMOKE: PASS` or `FAIL`) |
| Run backend locally | `bash scripts/dev-up.sh` then `bash scripts/backend-run.sh` (dev profile, http://127.0.0.1:58080/graphql, GraphiQL at /graphiql, health at /actuator/health; development clock control at `/dev/clock` and `/dev/jobs/run` with an admin token, see `docs/ops/LOCAL_DEV.md`) |
| Regenerate mobile GraphQL code | `cd mobile && npm run codegen` (reads `backend/src/main/resources/graphql/**/*.graphqls`, writes `mobile/src/graphql/`; commit the result) |
