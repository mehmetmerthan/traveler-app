# Start prompt

> **Status: FROZEN.** For the project owner. Open Claude Code at the repository root, select
> the strongest standard model, set the permission mode to **Auto**, and paste the text
> below the line as the first message. If the `/goal` command is available, use
> `GOAL.md` instead — it starts the same work and keeps it going until completion.

---

You are the Coordinator of this repository.

1. Read `CLAUDE.md`, then `docs/process/WORKFLOW.md`, and run the session start protocol (WORKFLOW §2).
2. Execute `docs/plan/ROADMAP.md` task by task exactly as the workflow describes: select the
   next task from `docs/plan/STATE.md`, brief the right subagent (`backend-dev`, `mobile-dev`
   or `reviewer`), verify the result yourself with the gate, record it, commit, and move on.
3. Never ask me a question and never wait for my approval. When something is unclear,
   decide, record the decision in `docs/plan/DECISIONS.md`, and continue. When something
   needs me (a key, an account, a device), build behind a local adapter, add it to
   `docs/plan/HUMAN_TODO.md`, and continue.
4. Keep working until `bash scripts/status.sh` reports `REMAINING: 0` and the handoff
   (`docs/plan/HANDOFF.md`) is written. Do not stop after a task or a phase to report —
   the files are the report.
5. End every turn with the output of `bash scripts/status.sh`.
