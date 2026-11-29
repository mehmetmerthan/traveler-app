import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { Button, EmptyState, Icon, IconButton, Text, Touchable, useTheme } from '@/ui';

export type RecentSearchesViewProps = {
  recents: readonly string[];
  /** Runs a recent search again. */
  onPick: (text: string) => void;
  onRemove: (text: string) => void;
  onClear: () => void;
};

/**
 * What the search screen shows while the input is empty: the searches kept on this device, each
 * one tap away and removable, with "Clear all". With none yet, a short invitation to search.
 */
export function RecentSearchesView({
  recents,
  onPick,
  onRemove,
  onClear,
}: RecentSearchesViewProps) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();

  if (recents.length === 0) {
    return (
      <EmptyState
        testID="search-start"
        tone="primary"
        icon="magnify"
        title={t('search.start.title')}
        body={t('search.start.body')}
      />
    );
  }

  return (
    <View testID="search-recents" style={{ gap: spacing.sm }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
        <Text variant="title3" accessibilityRole="header">
          {t('search.recent.title')}
        </Text>
        <Button
          testID="search-recents-clear"
          label={t('search.recent.clear')}
          variant="ghost"
          size="sm"
          onPress={onClear}
        />
      </View>
      {recents.map((text, index) => (
        <View key={text} style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}>
          <Touchable
            testID={`search-recent-${index}`}
            accessibilityRole="button"
            accessibilityLabel={t('search.recent.searchFor', { text })}
            onPress={() => onPick(text)}
            style={{
              flex: 1,
              minHeight: sizes.touchTarget,
              flexDirection: 'row',
              alignItems: 'center',
              gap: spacing.md,
            }}
          >
            <Icon name="history" color="textSecondary" />
            <Text variant="body" numberOfLines={1} style={{ flex: 1 }}>
              {text}
            </Text>
          </Touchable>
          <IconButton
            testID={`search-recent-${index}-remove`}
            icon="close"
            label={t('search.recent.remove', { text })}
            onPress={() => onRemove(text)}
          />
        </View>
      ))}
    </View>
  );
}
