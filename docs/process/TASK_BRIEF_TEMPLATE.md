# Task Brief and Report Templates

> **Status: FROZEN.** The Coordinator fills in a brief for every delegation. Workers answer
> with the matching report. Keeping the shape stable is what makes results easy to verify.

---

## 1. Implementation brief (to `backend-dev` or `mobile-dev`)

```
TASK <ID> — <title>

GOAL
<One to three sentences: what must exist when you are done and why it matters.>

READ FIRST
- docs/plan/ROADMAP.md → entry <ID>
- <document path> → <section or rule ids>
- <...>

CURRENT STATE
<What already exists that this task builds on: finished tasks, relevant modules or
screens, decisions (D-ids). For a continuation: what is already in the working tree.>

SCOPE
- You may change: <paths>
- Do not touch: <paths>
- Contract changes allowed in this task: <yes — which schema files | no>

REQUIREMENTS
- <Requirement, with PRD and BR ids>
- <...>

ACCEPTANCE CRITERIA
- <Copied from the roadmap entry, plus anything added by the Coordinator>

VERIFICATION YOU MUST RUN BEFORE REPORTING
- <gate command(s)>

REMINDERS
- Follow CLAUDE.md and your agent definition. English only. Do not commit. Do not ask questions:
  decide, and list the decision under DECISIONS_PROPOSED.
- <Any task-specific warning.>

REPORT
Reply with the implementation report format from docs/process/TASK_BRIEF_TEMPLATE.md §3.
```

## 2. Review brief (to `reviewer`)

```
REVIEW <ID> — <title>

WHAT TO REVIEW
<How to see the change: uncommitted working tree (git status, git diff), or a path list.>

REVIEW AGAINST
- docs/plan/ROADMAP.md → entry <ID> (acceptance criteria)
- <rule ids, PRD sections, TESTING.md §3 catalog entries for this task>
- docs/architecture/<relevant document>

FOCUS
<The risks that matter most for this task: for example privacy leaks, double awards,
missing boundary tests, contract drift, hard-coded rule values.>

REPORT
Reply with the review report format from docs/process/TASK_BRIEF_TEMPLATE.md §4.
```

## 3. Implementation report (from a worker)

```
RESULT: COMPLETE | PARTIAL | FAILED

SUMMARY
<What now exists, in a few lines.>

ACCEPTANCE CRITERIA
- <criterion> — MET | NOT MET (<why>)

CHANGES
- <path or area> — <what changed>

TESTS
- Added or updated: <short list>
- Gate: <command> → <final line or pass/fail with counts>

DOC_UPDATES
- <document> — <section updated> (or "none needed")

DECISIONS_PROPOSED
- <decision, alternatives considered, reason> (or "none")

HUMAN_TODO_ITEMS
- <what the owner must provide or check, and where it plugs in> (or "none")

CONTRACT_CHANGE_REQUEST            (mobile-dev only; or "none")
- <operation or field, why, proposed shape>

DEVICE_QA_ITEMS                    (mobile-dev only; or "none")
- <what could not be verified without a device and what to look at>

FOLLOW_UPS
- <known gaps or deferred items> (or "none")
```

Rules for workers: report honestly. `COMPLETE` means every acceptance criterion is met and
the gate passed in your own run. If something is not done, say `PARTIAL` and list exactly
what is missing — the Coordinator will verify anyway.

## 4. Review report (from the reviewer)

```
VERDICT: APPROVE | CHANGES_REQUIRED

SCOPE REVIEWED
<paths and what was run>

FINDINGS
- [BLOCKER | MAJOR | MINOR | NOTE] <path:line or area> — <problem> — <evidence> — <suggested fix>

RULE COVERAGE
- <rule id> — tested: yes | no | partially (<what is missing>)

ACCEPTANCE CRITERIA
- <criterion> — MET | NOT MET (<evidence>)

TESTS RUN
- <command> → <result>
```

Severity guide: `BLOCKER` — violates a requirement, leaks private data, breaks the build or
corrupts data. `MAJOR` — a rule is wrong at an edge, a required test is missing, a
maintainability problem that will cause defects. `MINOR` — small correctness or clarity
issue. `NOTE` — observation, no action required.
