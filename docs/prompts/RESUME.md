# Resume prompt

> **Status: FROZEN.** For the project owner. Use this whenever work has stopped for any
> reason — usage limit, closed window, lost connection, new chat, different model. Open
> Claude Code at the repository root (strongest standard model, permission mode **Auto**)
> and paste the text below the line. It is safe to use at any time, any number of times.

---

Resume the run as the Coordinator of this repository.

You have no memory of earlier sessions; the repository is the memory. Read `CLAUDE.md` and
`docs/process/WORKFLOW.md`, run the session start protocol (WORKFLOW §2) — including
recovery of any interrupted task (WORKFLOW §13) — and then continue the task loop from
`docs/plan/STATE.md`.

Never ask me a question and never wait for my approval; decide, record, continue. Keep
working until `bash scripts/status.sh` reports `REMAINING: 0` and `docs/plan/HANDOFF.md` is
written. End every turn with the output of `bash scripts/status.sh`.
