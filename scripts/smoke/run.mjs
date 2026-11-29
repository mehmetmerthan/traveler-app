// API smoke runner: executes the phase modules of one stage in order and stops at the first failing step.
//   node run.mjs main         the journey on the main backend (Phases 2 to 9), mobile documents last
//   node run.mjs timetravel   the month rollover on the throwaway backend (Phase 10)
// To extend: add scripts/smoke/phaseN-<topic>.mjs exporting `steps` and list it in a stage. SMOKE_ONLY=<file name part>[,<part>]
// runs only the matching modules of the stage (for iteration; every module of a stage creates its own users).
import { StepFailure } from './lib.mjs';

const STAGES = {
  main: [
    './phase2-identity-profile.mjs',
    './phase3-places-checkins.mjs',
    './phase4-social.mjs',
    './phase5-gamification.mjs',
    './phase6-account-settings.mjs',
    './phase7-explore-places.mjs',
    './phase8-admin.mjs',
    './phase9-mobile-documents.mjs',
  ],
  timetravel: ['./phase10-time-travel.mjs'],
};

const stage = process.argv[2] ?? 'main';
if (!STAGES[stage]) {
  console.log(`FAIL runner: unknown stage ${stage}`);
  process.exit(2);
}
const only = (process.env.SMOKE_ONLY ?? '').split(',').filter(Boolean);
const files = STAGES[stage].filter((f) => only.length === 0 || only.some((o) => f.includes(o)));

const ctx = {};
let failed = false;
let ran = 0;
for (const file of files) {
  const { steps } = await import(file);
  for (const step of steps) {
    try {
      await step.run(ctx);
      ran += 1;
      console.log(`ok ${step.name}`);
    } catch (e) {
      const reason = e instanceof StepFailure ? e.message : `${e?.name ?? 'Error'}: ${e?.stack ?? e}`;
      console.log(`FAIL ${step.name}: ${reason}`);
      failed = true;
      break;
    }
  }
  if (failed) break;
}
console.log(`STEPS ${stage}: ${ran}${failed ? ' (stopped at the first failure)' : ''}`);
process.exit(failed ? 1 : 0);
