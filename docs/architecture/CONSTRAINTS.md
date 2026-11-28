# Fixed Constraints

> **Status: FROZEN.** These come from the project owner. Agents never change or work around
> them. Everything not fixed here is the team's decision (record decisions in
> `docs/plan/DECISIONS.md`).

## Technology

- **C-1 Backend:** Spring Boot (Java).
- **C-2 Mobile:** Expo + React Native, one codebase for iOS and Android.
- **C-3 Database:** PostgreSQL, run locally with Docker.
- **C-4 No AWS.** No AWS service, no AWS SDK, no AWS-specific tooling.
- **C-5 Maps and places:** Google Maps for map display and the Google Places API for place data.
- **C-6 Permitted, not required:** GraphQL for the API; Firebase services.
- **C-7 Skills:** the official Expo skills (plugin `expo`) and Anthropic's `frontend-design`
  skill must be used for mobile and visual work when they are installed.
- **C-8** All other libraries, tools, versions and architecture choices are delegated to the team.

## Product

- **C-9** Visual identity (colors, typography, component styling, layouts) is designed by the
  team. It must be professional, modular, consistent and built on one theme.
- **C-10** Default UI language Turkish; English ships too; adding languages must be easy.
- **C-11** Turkey first, internationally extensible.
- **C-12** A separate admin web panel is not part of this run. The admin API is.

## Language of work

- **C-13** Everything written for or by agents is in English: code, comments, identifiers,
  commit messages, documentation, logs, briefs and reports. Only user-facing UI strings are localized.

## Working conditions

- **C-14 No human in the loop.** The owner will not answer questions during the run. Agents
  decide, record the decision, and continue. The owner reviews at the end.
- **C-15 No device.** No phone, emulator or simulator is available. Nothing in this run may
  depend on running the app on a device. The owner does visual QA afterwards.
- **C-16 Zero-secret build.** No external account, API key or credential is available during
  the run. The whole system must build, start and pass all automated checks without any.
  Every external service sits behind an interface with a local or fake implementation.
- **C-17 Local machine.** Windows with Git for Windows (Git Bash), Node.js LTS, a JDK, and
  Docker Desktop. The project folder starts empty apart from this documentation package.
  Agents set up everything else.
- **C-18 Resumability.** Work must be resumable by a fresh session, a different model, or
  after any interruption, using only the repository contents.
- **C-19 Budget discipline.** The owner's plan has limited usage. The Coordinator runs on the
  session's model; workers run on a cheaper model; at most two workers run at the same time;
  no work is repeated needlessly.

## Safety

- **C-20** Work only inside the project folder.
- **C-21** Never push to a remote, deploy, publish, submit to a store, or start cloud builds.
- **C-22** Never commit secrets. Never print secrets.
- **C-23** Never rewrite git history or discard work (`reset --hard`, `clean`, force operations).
