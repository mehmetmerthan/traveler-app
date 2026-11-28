/**
 * The one place render and runtime errors are reported. No crash-reporting service exists in
 * this project (no external services), so the default reporter only logs in development.
 * A later task can set a real reporter without touching the callers.
 */
export type ErrorReporter = (error: unknown, context?: string) => void;

let reporter: ErrorReporter = (error, context) => {
  if (__DEV__) console.error(context ? `[${context}]` : '[error]', error);
};

export function setErrorReporter(next: ErrorReporter): void {
  reporter = next;
}

export function reportError(error: unknown, context?: string): void {
  try {
    reporter(error, context);
  } catch {
    // Reporting must never throw.
  }
}
