# Handoff

> **Status: LIVING — written by the Coordinator in task P6-07** (or earlier, if the run has to
> stop before the roadmap is finished). Until then this is a template. Write for the owner:
> plain language, exact commands, no assumptions about what they remember.

---

## 1. Summary

*(What was built, in one paragraph. Final status line from `bash scripts/status.sh`.
Date and the last commit id.)*

## 2. How to run it

*(Short, exact steps with commands: start local services, start the backend, start the
mobile app as a development build. Link to `docs/ops/LOCAL_DEV.md`, `docs/ops/MOBILE_RUN.md`
and `docs/ops/DEPLOYMENT.md` for detail.)*

## 3. What the owner must provide

*(Summary table of every OPEN item in `HUMAN_TODO.md`: what, why, where it goes.)*

## 4. Device QA checklist

Nothing in this project was run on a phone or emulator. Check each item on a device and
note what should change. *(Assemble from every DEVICE_QA_ITEMS list reported by mobile-dev,
grouped by flow. One line per check: where to go, what to do, what you should see.)*

- [ ] First launch, intro, registration, email code, sign in
- [ ] Permissions: location, camera, photos, notifications — allow and deny paths
- [ ] Check-in: nearby list, search, compose with photos, result and celebration
- [ ] Feed, likes, comments, photo viewer and zoom
- [ ] Profiles, follow, private account behavior, blocking, reporting
- [ ] Explore, search, place detail, city page
- [ ] Personal map: markers, clustering, marker details
- [ ] Badges, hometown, challenges, leaderboard, statistics
- [ ] Notifications and push
- [ ] Settings, language switch, sign out, delete account
- [ ] Small and large screens, larger system font size, reduce motion
- *(replace with the detailed list)*

## 5. Unverified areas

*(Everything from TESTING §5 with its current status: maps, places provider, push, real
email, cloud storage, native modules, store builds.)*

## 6. Requirement trace

*(Table produced in P6-07: one row per PRD requirement id — IMPLEMENTED / PARTIAL / NOT
DONE — where it is implemented, where it is tested, notes.)*

| Requirement | Status | Implementation | Tests | Notes |
|---|---|---|---|---|
| | | | | |

## 7. Known issues and deferred work

*(Open MINOR findings, BLOCKED or SKIPPED tasks with reasons, limitations from
ARCHITECTURE §10.)*

## 8. Decisions worth reviewing

*(The DECISIONS entries the owner is most likely to have an opinion about: design
direction, business-rule defaults, library choices with trade-offs.)*

## 9. Suggested next steps

*(For example: device QA round and fixes, credentials and production adapters, admin web
panel, store preparation.)*
