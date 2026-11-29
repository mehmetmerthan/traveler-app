import type { ReactNode } from 'react';
import { View } from 'react-native';

import { Button, Card, Icon, Text, useTheme, type IconName } from '@/ui';

/** One section of the Overview: a title, an optional action, and a body or a designed empty state. */
export function OverviewSection({
  testID,
  icon,
  title,
  actionLabel,
  onAction,
  children,
}: {
  testID: string;
  icon: IconName;
  title: string;
  actionLabel?: string;
  onAction?: () => void;
  children: ReactNode;
}) {
  const { spacing } = useTheme();
  return (
    <Card testID={testID} style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
        <Icon name={icon} size="md" color="primary" />
        <Text variant="title3" accessibilityRole="header" style={{ flex: 1 }}>
          {title}
        </Text>
        {actionLabel && onAction ? (
          <Button
            testID={`${testID}-action`}
            label={actionLabel}
            variant="ghost"
            size="sm"
            onPress={onAction}
          />
        ) : null}
      </View>
      {children}
    </Card>
  );
}

/** The quiet empty state inside a section: says what will appear and why it is not there yet. */
export function SectionEmpty({ testID, text }: { testID: string; text: string }) {
  const { colors, spacing, radii } = useTheme();
  return (
    <View
      testID={testID}
      style={{
        padding: spacing.lg,
        borderRadius: radii.sm,
        backgroundColor: colors.sunken,
      }}
    >
      <Text variant="body" color="textSecondary">
        {text}
      </Text>
    </View>
  );
}
