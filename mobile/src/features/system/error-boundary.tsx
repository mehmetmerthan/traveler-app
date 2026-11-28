import { Component, type ErrorInfo, type ReactNode } from 'react';
import { View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { reportError } from '@/lib/error-reporting';
import { EmptyState, Screen, Text, useTheme } from '@/ui';

export type ErrorFallbackProps = {
  error?: unknown;
  /** Clears the error and renders the app again. */
  onRetry: () => void;
};

/**
 * Calm, localized screen shown when rendering crashed. Production never shows the error
 * message or a stack trace; development adds the message in small text for debugging.
 */
export function ErrorFallback({ error, onRetry }: ErrorFallbackProps) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const detail = __DEV__ && error instanceof Error ? error.message : null;
  return (
    <Screen testID="error-fallback">
      <View
        style={{ flex: 1, justifyContent: 'center', gap: spacing.lg, paddingTop: spacing.xxxl }}
      >
        <EmptyState
          tone="danger"
          icon="alert-circle-outline"
          title={t('boundary.title')}
          body={t('boundary.body')}
          action={{ label: t('ui.retry'), onPress: onRetry }}
        />
        {detail ? (
          <Text variant="caption" color="textSecondary" testID="error-fallback-detail">
            {detail}
          </Text>
        ) : null}
      </View>
    </Screen>
  );
}

type BoundaryProps = { children: ReactNode; onError?: (error: unknown) => void };
type BoundaryState = { error: unknown; failed: boolean };

/** Catches render errors below it and shows `ErrorFallback`; "try again" re-mounts the children. */
export class AppErrorBoundary extends Component<BoundaryProps, BoundaryState> {
  state: BoundaryState = { error: undefined, failed: false };

  static getDerivedStateFromError(error: unknown): BoundaryState {
    return { error, failed: true };
  }

  componentDidCatch(error: unknown, info: ErrorInfo) {
    reportError(error, info.componentStack ? 'render' : undefined);
    this.props.onError?.(error);
  }

  private reset = () => this.setState({ error: undefined, failed: false });

  render() {
    if (this.state.failed) return <ErrorFallback error={this.state.error} onRetry={this.reset} />;
    return this.props.children;
  }
}
