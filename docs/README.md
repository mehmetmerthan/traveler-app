# Documentation Map

> **Status: FROZEN.** Start here if you are new to this repository. `CLAUDE.md` at the root
> is the entry point for agents; this file explains what each document is for and who may change it.

## Status labels

| Label | Meaning | Who may edit |
|---|---|---|
| **FROZEN** | Owner input or operating procedure. | Nobody during the run. Disagreements go into `plan/DECISIONS.md`. |
| **BASELINE** | The planning session's starting point. | The Coordinator, with a DECISIONS entry in the same commit. |
| **LIVING** | Must always describe the current reality. | The listed owner, as part of the task that changes reality. |
| **APPEND-ONLY** | History. | The Coordinator, by adding entries at the end. |

## Documents

| Path | Purpose | Status | Edited by |
|---|---|---|---|
| `../CLAUDE.md` | Entry point and rules for every agent; command reference | FROZEN except "Commands" | Coordinator ("Commands" only) |
| `README.md` | This map | FROZEN | — |
| `product/PRD.md` | What to build — the owner's requirements with ids | FROZEN | — |
| `product/BUSINESS_RULES.md` | Exact rules, numbers and edge cases | BASELINE | Coordinator |
| `product/SEED_CATALOG.md` | Initial data: categories, points, 50 badges, provinces, challenges | BASELINE | Coordinator |
| `architecture/CONSTRAINTS.md` | What the owner fixed | FROZEN | — |
| `architecture/ARCHITECTURE.md` | System shape, stack, modules, security | BASELINE → LIVING | Coordinator |
| `architecture/DATA_MODEL.md` | Entities and invariants; current schema notes | BASELINE → LIVING | backend-dev |
| `architecture/API_CONTRACT.md` | Contract conventions, error codes, operation inventory | BASELINE → LIVING | backend-dev |
| `architecture/DESIGN_SYSTEM.md` | Design brief, tokens, components, screens, badge artwork | LIVING (§1–2 frozen) | mobile-dev |
| `architecture/TESTING.md` | Gates, Definition of Done, mandatory tests | BASELINE → LIVING | Coordinator (commands), devs propose |
| `process/WORKFLOW.md` | How the run operates: loop, delegation, recovery | FROZEN | — |
| `process/TASK_BRIEF_TEMPLATE.md` | Brief and report formats | FROZEN | — |
| `plan/ROADMAP.md` | Ordered tasks with acceptance criteria | BASELINE (add-only) | Coordinator |
| `plan/STATE.md` | Status of every task — the source of truth for progress | LIVING | Coordinator |
| `plan/PROGRESS_LOG.md` | What happened, when | APPEND-ONLY | Coordinator |
| `plan/DECISIONS.md` | Why things are the way they are | APPEND-ONLY | Coordinator |
| `plan/HUMAN_TODO.md` | What the owner must provide or check | LIVING | Coordinator |
| `plan/HANDOFF.md` | Final report for the owner | LIVING (written in P6-07) | Coordinator |
| `prompts/` | The prompts the owner uses to start and resume the run | FROZEN | — |
| `ops/` | Created during the run: local development, admin API, deployment, mobile run guides | LIVING | backend-dev, mobile-dev |

## Reading order

- **Coordinator, every session:** `CLAUDE.md` → `process/WORKFLOW.md` → `plan/STATE.md` →
  last entries of `plan/PROGRESS_LOG.md` → the roadmap entry of the next task and what it references.
- **Worker, every task:** `CLAUDE.md` (loaded automatically) → the task brief → the documents the brief lists.
- **Owner, at the end:** `plan/HANDOFF.md` → `plan/HUMAN_TODO.md` → `plan/DECISIONS.md`.

## If documents disagree

1. `architecture/CONSTRAINTS.md` and `product/PRD.md` §0 (owner overrides) win over everything.
2. Then `product/PRD.md`.
3. Then `product/BUSINESS_RULES.md` and `product/SEED_CATALOG.md`.
4. Then the architecture documents.
5. The newest ACTIVE entry in `plan/DECISIONS.md` resolves anything still unclear — and the
   Coordinator fixes the outdated document in the same commit.
