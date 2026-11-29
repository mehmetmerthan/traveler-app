// API smoke runner: executes the phase modules in order and stops at the first failing step.
// To extend: add scripts/smoke/phaseN-<topic>.mjs exporting `steps` and list it in PHASES.
import { StepFailure } from './lib.mjs';

const PHASES = [
  './phase2-identity-profile.mjs',
  './phase3-places-checkins.mjs',
  './phase4-social.mjs',
  './phase5-gamification.mjs',
];

const ctx = {};
let failed = false;
for (const file of PHASES) {
  const { steps } = await import(file);
  for (const step of steps) {
    try {
      await step.run(ctx);
      console.log(`ok ${step.name}`);
    } catch (e) {
      const reason = e instanceof StepFailure ? e.message : `${e?.name ?? 'Error'}: ${e?.message ?? e}`;
      console.log(`FAIL ${step.name}: ${reason}`);
      failed = true;
      break;
    }
  }
  if (failed) break;
}
process.exit(failed ? 1 : 0);
