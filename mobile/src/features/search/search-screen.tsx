import { Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ScrollView, View } from 'react-native';

import { PlaceRowsSkeleton } from '@/features/places/place-row';
import { UserRowsSkeleton } from '@/features/social/user-row';
import { useDebouncedValue } from '@/lib/use-debounced-value';
import { EmptyState, Screen, SearchField, useTheme } from '@/ui';

import { useRecentSearches } from './recent-searches';
import { RecentSearchesView } from './recent-searches-view';
import { CitiesGroup, PlacesGroup, UsersGroup } from './search-groups';
import { searchDebounceMs } from '@/features/places/search-settings';
import { useUnifiedSearch } from './use-unified-search';

/** What shows for the first moments of a search, before any group has an answer. */
function ResultsSkeleton() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const label = t('search.loading');
  return (
    <View testID="search-skeleton" style={{ gap: spacing.xl }}>
      <UserRowsSkeleton label={label} count={2} />
      <PlaceRowsSkeleton label={label} />
    </View>
  );
}

/** The groups for one search text. Keyed by the text so every group starts at its first rows. */
function Results({ text, onOpened }: { text: string; onOpened: () => void }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const search = useUnifiedSearch(text);

  if (search.tooShort) {
    return (
      <EmptyState
        testID="search-keep-typing"
        tone="neutral"
        icon="keyboard-outline"
        title={t('search.keepTyping.title')}
        body={t('search.keepTyping.body')}
      />
    );
  }
  if (search.noResults) {
    return (
      <EmptyState
        testID="search-no-results"
        tone="neutral"
        icon="map-search-outline"
        title={t('search.noResults.title', { query: text })}
        body={t('search.noResults.body')}
      />
    );
  }
  return (
    <View testID="search-results" style={{ gap: spacing.xl }}>
      <UsersGroup state={search.users} onOpened={onOpened} />
      <PlacesGroup state={search.places} onOpened={onOpened} />
      <CitiesGroup state={search.cities} onOpened={onOpened} />
    </View>
  );
}

/**
 * Unified search (EXP-3, BR-19): one input, debounced, answered by three groups, People, Places
 * and Cities. The query may arrive in the link (`/search?q=`). With an empty input the screen
 * shows the recent searches kept on this device. The minimum text length is the server's: the
 * client sends what was typed and reads `VALIDATION_FAILED` as "keep typing".
 */
export function SearchScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { q } = useLocalSearchParams<{ q?: string }>();
  const initial = typeof q === 'string' ? q : '';
  const [text, setText] = useState(initial);
  const [submitted, setSubmitted] = useState<string | null>(null);
  const recent = useRecentSearches();

  // A new link to this screen with another query replaces the text.
  const [seenInitial, setSeenInitial] = useState(initial);
  if (seenInitial !== initial) {
    setSeenInitial(initial);
    setText(initial);
  }

  const trimmed = text.trim();
  const debounced = useDebouncedValue(trimmed, searchDebounceMs);
  // Pressing the keyboard's search key skips the pause.
  const active = submitted === trimmed ? trimmed : debounced;

  const submit = (value: string) => {
    const next = value.trim();
    if (next.length === 0) return;
    setSubmitted(next);
    recent.add(next);
  };

  let body;
  if (trimmed.length === 0) {
    body = recent.loaded ? (
      <RecentSearchesView
        recents={recent.recents}
        onPick={(value) => {
          setText(value);
          submit(value);
        }}
        onRemove={recent.remove}
        onClear={recent.clear}
      />
    ) : null;
  } else if (active.length === 0) {
    body = <ResultsSkeleton />;
  } else {
    body = <Results key={active} text={active} onOpened={() => recent.add(active)} />;
  }

  return (
    <>
      <Stack.Screen options={{ title: t('search.title') }} />
      <Screen testID="screen-search" scroll={false} edges={['bottom']}>
        <View style={{ paddingTop: spacing.md, paddingBottom: spacing.md }}>
          <SearchField
            testID="search-input"
            value={text}
            onChangeText={setText}
            onSubmit={submit}
            autoFocus={initial.length === 0}
            placeholder={t('shell.searchPlaceholder')}
          />
        </View>
        <ScrollView
          keyboardShouldPersistTaps="handled"
          keyboardDismissMode="on-drag"
          contentContainerStyle={{ paddingBottom: spacing.xl, flexGrow: 1 }}
        >
          {body}
        </ScrollView>
      </Screen>
    </>
  );
}
