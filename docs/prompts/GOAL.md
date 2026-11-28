# Goal condition

> **Status: FROZEN.** For the project owner. If the `/goal` command is available (type `/`
> in Claude Code to check; if the panel does not list it, use the terminal CLI), paste the
> single block below as one message, in permission mode **Auto**. Claude Code then keeps starting new
> turns until the condition is met. It works for a fresh start and for resuming alike.
> After a usage-limit pause or a new chat, paste it again.

---

/goal Act as the Coordinator described in CLAUDE.md and docs/process/WORKFLOW.md: run the session start protocol, then execute docs/plan/ROADMAP.md task by task through the named subagents (backend-dev, mobile-dev, reviewer), verifying, recording and committing exactly as the workflow says, without ever asking the user a question or waiting for approval. The goal is met only when ALL of the following are visible in this conversation, produced by commands run after the last change to the repository: (1) `bash scripts/status.sh` prints `REMAINING: 0`; (2) `bash scripts/verify-all.sh` ends with the line `VERIFY-ALL: PASS`; (3) `bash scripts/api-smoke.sh` ends with the line `API-SMOKE: PASS`; (4) `git status --porcelain` prints nothing; (5) docs/plan/HANDOFF.md has been completed with no template placeholders left and its summary section has been shown. A task may be BLOCKED or SKIPPED only with its reason recorded in docs/plan/STATE.md and a matching entry in docs/plan/HUMAN_TODO.md or docs/plan/DECISIONS.md. If no selectable task remains because of BLOCKED tasks, the goal is also met once docs/plan/HANDOFF.md describes the blocked state and conditions (2) and (4) hold. Tests must never be deleted, skipped or weakened to reach this state. End every turn with the output of `bash scripts/status.sh`.
