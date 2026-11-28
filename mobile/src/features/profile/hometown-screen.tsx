import { useApolloClient, useQuery } from '@apollo/client/react';
import { router, Stack } from 'expo-router';
import { useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { DataState } from '@/features/system/data-state';
import { useErrorMessage } from '@/lib/api';
import { matchesSearch } from '@/lib/text/fold';
import {
  Button,
  Divider,
  EmptyState,
  Icon,
  ListItem,
  Screen,
  SearchField,
  Skeleton,
  SkeletonGroup,
  Text,
  useTheme,
  useToast,
} from '@/ui';

import { ProvincesDocument, SetHometownDocument } from './profile-operations';
import { useOwnProfile } from './use-own-profile';

type Province = { code: string; name: string };

function ListSkeleton() {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID="hometown-skeleton"
      accessibilityLabel={t('ui.loading')}
      style={{ gap: spacing.md }}
    >
      {Array.from({ length: 8 }, (_, index) => (
        <Skeleton key={index} shape="block" height={sizes.buttonHeightMd} />
      ))}
    </SkeletonGroup>
  );
}

/**
 * Hometown picker (BR-8): the provinces from the server, searchable with Turkish-aware
 * matching, plus a clear action. Choosing saves at once with `setHometown` and goes back.
 */
export function HometownScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const client = useApolloClient();
  const toast = useToast();
  const message = useErrorMessage();
  const { data, loading, error, refetch } = useQuery(ProvincesDocument);
  const { account } = useOwnProfile();
  const [search, setSearch] = useState('');
  const [saving, setSaving] = useState<string | 'clear' | null>(null);
  const inFlight = useRef(false);

  const current = account?.profile.hometown?.code ?? null;
  const provinces = data?.provinces;
  const visible = useMemo(
    () => (provinces ?? []).filter((province) => matchesSearch(province.name, search)),
    [provinces, search],
  );

  async function save(provinceCode: string | null) {
    if (inFlight.current) return;
    inFlight.current = true;
    setSaving(provinceCode ?? 'clear');
    try {
      await client.mutate({
        mutation: SetHometownDocument,
        variables: { input: { provinceCode } },
      });
      toast.show({
        message: provinceCode ? t('profile.hometown.saved') : t('profile.hometown.cleared'),
        tone: 'success',
      });
      router.back();
    } catch (failure) {
      toast.show({ message: message(failure), tone: 'error' });
    } finally {
      inFlight.current = false;
      setSaving(null);
    }
  }

  return (
    <>
      <Stack.Screen options={{ title: t('screens.hometown.title') }} />
      <Screen scroll={false} edges={['bottom']} testID="screen-hometown">
        <DataState
          data={provinces}
          loading={loading}
          error={error}
          onRetry={() => void refetch().catch(() => undefined)}
          skeleton={<ListSkeleton />}
        >
          {(all: Province[]) => (
            <FlatList
              testID="hometown-list"
              data={visible}
              keyExtractor={(province) => province.code}
              keyboardShouldPersistTaps="handled"
              keyboardDismissMode="on-drag"
              contentContainerStyle={{ paddingBottom: spacing.xl }}
              ListHeaderComponent={
                <View
                  style={{ gap: spacing.md, paddingTop: spacing.md, paddingBottom: spacing.md }}
                >
                  <SearchField
                    testID="hometown-search"
                    value={search}
                    onChangeText={setSearch}
                    placeholder={t('profile.hometown.search')}
                  />
                  {current ? (
                    <Button
                      testID="hometown-clear"
                      label={t('profile.hometown.clear')}
                      icon="close-circle-outline"
                      variant="secondary"
                      loading={saving === 'clear'}
                      disabled={saving !== null && saving !== 'clear'}
                      onPress={() => void save(null)}
                    />
                  ) : null}
                  <Text variant="caption" color="textSecondary">
                    {t('profile.hometown.count', { count: visible.length, total: all.length })}
                  </Text>
                </View>
              }
              ItemSeparatorComponent={() => <Divider />}
              renderItem={({ item }) => (
                <ListItem
                  testID={`province-${item.code}`}
                  title={item.name}
                  singleLine
                  selected={item.code === current}
                  disabled={saving !== null}
                  trailing={
                    item.code === current ? (
                      <Icon name="check" size="md" color="primary" />
                    ) : saving === item.code ? (
                      <Text variant="caption" color="textSecondary">
                        {t('ui.loading')}
                      </Text>
                    ) : undefined
                  }
                  onPress={() => void save(item.code)}
                />
              )}
              ListEmptyComponent={
                <EmptyState
                  testID="hometown-empty"
                  icon="map-search-outline"
                  title={t('profile.hometown.noMatchTitle')}
                  body={t('profile.hometown.noMatchBody', { query: search.trim() })}
                  action={{
                    label: t('profile.hometown.clearSearch'),
                    onPress: () => setSearch(''),
                    variant: 'secondary',
                  }}
                />
              }
            />
          )}
        </DataState>
      </Screen>
    </>
  );
}
