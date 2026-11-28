# Workflow

> **Status: FROZEN.** This is the operating procedure for the whole run. The main session
> (the **Coordinator**) follows it literally. Workers receive the relevant parts through
> their agent definitions and task briefs.

The repository is the only memory. Any session — new chat, different model, after a
crash, a usage limit or a context compaction — must be able to continue from the files
alone. If something matters, it is written down before the turn ends.

---

## 1. Roles

| Role | Who | Does | Never does |
|---|---|---|---|
| **Coordinator** | The main session | Plans, delegates, verifies, records, commits, decides | Writes feature code in `backend/` or `mobile/`; asks the human |
| **backend-dev** | Subagent | Everything under `backend/` and `infra/`, the GraphQL schema, backend docs | Touches `mobile/`; commits; edits plan files |
| **mobile-dev** | Subagent | Everything under `mobile/`, the design system doc | Touches `backend/` or schema files; commits; edits plan files |
| **reviewer** | Subagent | Independent read-only review and test runs | Changes any file |

Only the Coordinator edits `docs/plan/*`, `CLAUDE.md`, `ARCHITECTURE.md` and runs `git commit`.

## 2. Session start protocol

Run this at the start of **every** session, new or resumed, before anything else.

1. Read `CLAUDE.md` and this file.
2. Run `bash scripts/status.sh` and read the header of `docs/plan/STATE.md`.
3. Run `git status --porcelain` and `git log --oneline -15`. (If the folder is not a git
   repository yet, the next task is P0-01.)
4. Read the last three entries of `docs/plan/PROGRESS_LOG.md` and skim `docs/plan/DECISIONS.md` titles.
5. Append a session marker to `PROGRESS_LOG.md` (template in §7.2).
6. **If a task is `IN_PROGRESS` or `IN_REVIEW`**, it was interrupted. Recover it (§13) before starting anything new.
7. Otherwise continue with the task loop (§3).

Do not rely on anything remembered from earlier conversation turns if the context has been
compacted; re-read `STATE.md` whenever in doubt. Reading it is cheap.

## 3. The task loop

Repeat until `bash scripts/status.sh` reports `REMAINING: 0`.

1. **Select.** Take the first `TODO` task in `STATE.md` order whose dependencies
   (`ROADMAP.md`) are all `DONE` or `SKIPPED`. A task that depends on a `BLOCKED` task is not selectable.
2. **Mark.** Set it to `IN_PROGRESS` in `STATE.md` with today's date (from the shell: `date "+%Y-%m-%d %H:%M"`).
3. **Prepare.** Re-read the task's roadmap entry and the documents it references. For
   Coordinator-owned tasks, do the work yourself and go to step 6.
4. **Brief and delegate.** Write a brief from `TASK_BRIEF_TEMPLATE.md` and delegate to the
   owner agent (§4). The brief must be self-contained: the worker knows nothing else.
5. **Receive.** Read the worker's report. If `RESULT` is not `COMPLETE`, or the report
   shows gaps against the acceptance criteria, send a follow-up brief to the same agent type
   describing exactly what is missing (counts as a fix round, §9).
6. **Verify yourself.** Run the task's gate (`TESTING.md` §1). Never accept a report without
   running the gate. On failure, send the failing output summary back to the worker (fix round).
7. **Review** if the roadmap entry says `Review: required` (§5). Set status `IN_REVIEW` meanwhile.
8. **Record.** Apply the worker's proposed decisions and human to-dos to `DECISIONS.md` and
   `HUMAN_TODO.md`; update `ARCHITECTURE.md` if needed; set the task `DONE` in `STATE.md`;
   append a `PROGRESS_LOG.md` entry (§7.2).
9. **Commit** (§6). Confirm `git status --porcelain` is empty afterwards.
10. Go to step 1.

## 4. Delegation rules

- Always delegate to a **named agent type**: `backend-dev`, `mobile-dev` or `reviewer`.
  Never fork yourself and never use a general-purpose or exploration agent for
  implementation; those would run on the expensive model and without the role rules.
- Do **not** pass a model override; each agent definition sets its own model.
- One task per delegation. Do not bundle roadmap tasks into one brief.
- At most **two** workers run at the same time (§10). The reviewer counts as one.
- The Agent tool may run a worker in the background. If the call returns before the worker
  finishes, wait for its completion notification. Do not start anything that depends on it,
  and never start a second worker for the same task.
- If a worker returns partial output because it hit its turn limit, continue the same
  worker if possible; otherwise delegate again with a brief that states what already exists.
- Briefs point to documents by path and section instead of copying long text, but always
  restate the acceptance criteria.

## 5. Verification and review

- **Gate ownership.** Workers run their gate before reporting. The Coordinator runs it
  again before committing. Only the Coordinator's run counts.
- **Review.** For `Review: required` tasks, delegate to `reviewer` with: the task id, the
  roadmap entry, the referenced rule ids, and how to see the change (`git status`,
  `git diff`, list of touched paths). The reviewer returns findings with severities
  `BLOCKER`, `MAJOR`, `MINOR`, `NOTE` and a verdict.
- `BLOCKER` and `MAJOR` findings go back to the worker and are fixed before the task is done.
  `MINOR` findings are fixed if cheap; otherwise list them in the `STATE.md` notes of the
  phase's last implementation task so they are handled before the phase gate.
- After fixes, re-run the gate. A second review round is needed only if the fixes were substantial.
- The reviewer's verdict never replaces the gate, and the gate never replaces the review.

## 6. Committing

- Commit only when the task's gate passes (and review, if required, is satisfied).
- Before committing, read `git status` and make sure no secret, `.env` file, build output
  or dependency folder is staged.
- One commit per task: code + tests + doc updates + `STATE.md` + `PROGRESS_LOG.md`.
  Message: `[<TASK-ID>] <imperative summary>` plus a short body if useful.
  The task id in the message is the link between plan and history (`git log --grep "\[P3-03\]"`).
- When two tasks ran in parallel, commit them separately with path-limited `git add`
  (`backend/` vs `mobile/`), or as one commit naming both ids if they are entangled.
- Never amend, rebase, reset, force or push. Never commit on behalf of a worker's unverified work.

## 7. Records

### 7.1 `docs/plan/STATE.md` — the status board

The single source of truth for progress. One row per roadmap task. Allowed statuses:

| Status | Meaning |
|---|---|
| `TODO` | Not started |
| `IN_PROGRESS` | Being worked on (or interrupted while being worked on) |
| `IN_REVIEW` | Implementation done, review or fixes in progress |
| `DONE` | Meets the Definition of Done and is committed |
| `BLOCKED` | Cannot be completed now; reason in Notes and in `HUMAN_TODO.md` or a follow-up task |
| `SKIPPED` | Deliberately not done; requires a DECISIONS entry |

Keep the header (current phase, next task, in-flight notes) accurate. Keep row format
intact — `scripts/status.sh` parses it.

### 7.2 `docs/plan/PROGRESS_LOG.md` — append-only history

Never edit earlier entries. Templates:

```
## <YYYY-MM-DD HH:MM> — SESSION START
- State: <output line "STATE: ..." from scripts/status.sh>
- In flight: <task ids or none>
- Notes: <anything unusual found in the working tree>

## <YYYY-MM-DD HH:MM> — <TASK-ID> — <DONE | BLOCKED | SKIPPED>
- Owner: <agent> · Fix rounds: <n> · Review: <none | verdict and counts>
- Summary: <what now exists, in two to five lines>
- Key paths: <directories or files worth knowing>
- Verification: <gate and its final line>
- Decisions: <D-ids or none> · Human to-do: <H-ids or none>
- Follow-ups: <deferred items and where they are tracked, or none>
```

### 7.3 `docs/plan/DECISIONS.md` — append-only decision record

Write an entry whenever a choice is made that someone could reasonably have made
differently: a library, a rule interpretation, a deviation from a baseline document, a
skipped item. Template is in the file. Reference decision ids from code comments only where
the reason is not obvious.

### 7.4 `docs/plan/HUMAN_TODO.md`

Everything that needs the owner: credentials, accounts, device checks, content, choices
the team was not allowed to make. Each item says what is needed, why, what works without
it, and exactly where to put it once available.

## 8. Deciding without the human

The owner will not answer during the run (C-14). Never ask a question, never wait for
approval, never present options and stop.

When something is unclear or missing:

1. Look in the PRD, BUSINESS_RULES, CONSTRAINTS and DECISIONS.
2. If still open, choose — in this order of priority — what satisfies the PRD, respects the
   constraints, is simplest, and is easiest to change later.
3. Record it in `DECISIONS.md`.
4. Continue.

If the missing thing is an external credential, account, device or legal text: build
behind the port with the local adapter or a clearly marked placeholder, add a
`HUMAN_TODO.md` item, and continue. This is normal progress, not a blocker.

## 9. Failures and blocked tasks

- **Fix rounds.** After the first attempt, a task gets up to **two** fix rounds with the
  worker (gate failures, missing criteria or review findings).
- **Intervention.** If it still fails, investigate yourself: read the failing output and the
  relevant code, find the cause, and give one precise corrective brief (third round).
- **Block.** If it still fails, mark the task `BLOCKED`: write the cause, what was tried and
  the current state of the code in the `STATE.md` notes and the progress log; make sure the
  repository still passes the full gate (disable the unfinished feature behind a flag or
  remove the broken part — never leave the build red); commit; add a follow-up task (§16).
- Continue with tasks that do not depend on the blocked one.
- The only legitimate reason to stop early is that no selectable task remains. Then write
  the handoff (`docs/plan/HANDOFF.md`, see task P6-07) for the current state and end with the status output.

## 10. Parallel work

- Run two workers in parallel only when both tasks are selectable, they change disjoint
  areas (`backend/` versus `mobile/`), and neither is a contract task.
- A `Contract:` task always runs alone and completes (committed) before any task that uses it starts.
- The roadmap marks typical pairs with "Parallel with". Parallelism is an optimization, never a requirement.
- Each parallel task is verified with its own gate, then the full gate runs once before the commits.

## 11. Phase gates

Each phase ends with a gate task (`Px-GATE`) owned by the Coordinator:

1. Run `bash scripts/verify-all.sh` (and `bash scripts/api-smoke.sh` once it exists).
2. Resolve every `MINOR` finding and follow-up noted during the phase, or convert it into an explicit task.
3. Check that the living documents describe what was built (ARCHITECTURE §9–10, DATA_MODEL
   §10, API_CONTRACT §10–11, DESIGN_SYSTEM, TESTING §7, `CLAUDE.md` commands).
4. Append a phase summary to the progress log: what exists, what is deferred, risks for the next phase.
5. Commit as `[Px-GATE] ...`.

## 12. Context and budget hygiene

- Keep the Coordinator's context small: do not read source files unless a decision requires
  it; rely on reports, gates and reviews; show only the tail of long command output.
- Never paste large files into briefs; reference paths.
- Do not re-run the full gate without a change since the last run.
- Prefer targeted test runs while fixing, the full gate before committing.
- After each phase gate the conversation may be compacted or a new session started with no
  loss, because everything is on disk.
- Stop background processes (dev servers, bundlers, containers started only for a check)
  when the check is finished.

## 13. Recovering an interrupted task

When a task is `IN_PROGRESS` or `IN_REVIEW` at session start:

1. Read its roadmap entry and its last progress-log lines, if any.
2. Inspect the working tree: `git status`, `git diff --stat`.
3. Run the task's gate.
4. Then:
   - gate passes and the acceptance criteria are met → continue the loop from step 7 (review) or 8 (record);
   - work is partial → delegate a continuation brief that lists what already exists
     (from the diff) and what is left;
   - nothing useful exists → delegate the task afresh.
5. Never discard uncommitted work with destructive git commands. Fix forward.

## 14. End of every turn

The last thing in every turn is the output of `bash scripts/status.sh`. It is the proof of
progress for the owner and for automated completion checks.

## 15. Hard prohibitions

- No questions to the human; no waiting for confirmation.
- No `git push`, force operations, `reset --hard`, `clean`, history rewriting.
- No deployment, publishing, store submission, cloud builds or paid services.
- No work outside the project folder. No edits to `.claude/`, `.vscode/`, `.npmrc` or `.mcp.json`.
- No edits to FROZEN documents (`docs/README.md` lists them).
- No AWS. No secrets in the repository or in output.
- No deleting, skipping or weakening tests to make a gate pass.
- No marking a task `DONE` without a passing gate run by the Coordinator.
- No attempts to run the app on a device, emulator or simulator.

## 16. Changing the plan

- The Coordinator may **add** tasks when needed (follow-ups, fixes, missed work): give the
  next free id in the phase (for example `P3-09`, or `P3-FIX1`), add a full entry under
  "Added tasks" at the end of that phase in `ROADMAP.md`, add a row at the right position in
  `STATE.md`, and note it in the progress log.
- Tasks are never deleted. A task that should not be done is set to `SKIPPED` with a DECISIONS entry.
- Acceptance criteria of existing tasks may be tightened, never loosened, without a DECISIONS entry.
