import { useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { UserProfileDocument } from '@/features/social/follow-operations';
import { userName } from '@/features/social/user-row';
import { useErrorMessage } from '@/lib/api';
import { routes } from '@/lib/routes';
import {
  Button,
  EmptyState,
  IconButton,
  IconList,
  Notice,
  Screen,
  Text,
  useTheme,
  useToast,
} from '@/ui';

import { closeModal, leaveBlockedProfile } from './modal-navigation';
import { useBlockActions } from './use-block-actions';

/**
 * Block confirmation (MOD-1, BR-12.9), a modal route at `/block/[userId]`. It states what changes
 * (they cannot find or see the viewer, follows and requests go, neither sees the other's content),
 * points to Report first (a blocked person can no longer be reported, so the report has to come
 * first), and only then blocks. The name comes from the cached profile the viewer just came from;
 * without it the wording stays generic. After the block the profile is left and the person is
 * gone from every cached list (`forgetBlockedUser`). A `NOT_FOUND` answer reads "no longer
 * available", the same for every cause.
 */
export function BlockScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const { userId = '' } = useLocalSearchParams<{ userId: string }>();
  const { run, pending } = useBlockActions();
  const [failure, setFailure] = useState<{ gone: boolean; error: unknown } | null>(null);
  // Only what the profile already loaded: nothing is fetched for a confirmation.
  const cached = useQuery(UserProfileDocument, {
    variables: { userId },
    fetchPolicy: 'cache-only',
    skip: !userId,
  });
  const name = cached.data?.user ? userName(cached.data.user) : '';

  const confirm = async () => {
    const result = await run('block', userId);
    if (result.ok) {
      toast.show({
        message: name ? t('safety.block.done', { name }) : t('safety.block.doneGeneric'),
        tone: 'success',
      });
      leaveBlockedProfile();
    } else if (!result.skipped) {
      setFailure({ gone: result.code === 'NOT_FOUND', error: result.error });
    }
  };

  const header = (
    <Stack.Screen
      options={{
        title: t('screens.block.title'),
        headerRight: () => <IconButton icon="close" label={t('nav.close')} onPress={closeModal} />,
      }}
    />
  );

  if (failure?.gone) {
    return (
      <>
        {header}
        <Screen testID="screen-block" edges={['bottom']}>
          <EmptyState
            testID="block-gone"
            tone="neutral"
            icon="account-off-outline"
            title={t('safety.block.goneTitle')}
            body={t('safety.block.goneBody')}
            action={{ label: t('safety.block.close'), variant: 'secondary', onPress: closeModal }}
          />
        </Screen>
      </>
    );
  }

  return (
    <>
      {header}
      <Screen testID="screen-block" edges={['bottom']}>
        <View style={{ gap: spacing.xl, paddingTop: spacing.md }}>
          <View style={{ gap: spacing.sm }}>
            <Text variant="title2" accessibilityRole="header" testID="block-title">
              {name ? t('safety.block.title', { name }) : t('safety.block.titleGeneric')}
            </Text>
            <Text variant="body" color="textSecondary">
              {t('safety.block.intro')}
            </Text>
          </View>
          <IconList
            testID="block-effects"
            icon="cancel"
            iconColor="danger"
            items={[
              t('safety.block.effects.hidden'),
              t('safety.block.effects.follows'),
              t('safety.block.effects.content'),
              t('safety.block.effects.unblock'),
            ]}
          />
          <Notice
            testID="block-report-hint"
            tone="info"
            title={t('safety.block.reportTitle')}
            body={t('safety.block.reportBody')}
            actions={[
              {
                label: t('safety.block.reportAction'),
                variant: 'secondary',
                testID: 'block-report',
                onPress: () => router.replace(routes.report('USER', userId)),
              },
            ]}
          />
          {failure ? (
            <Notice
              testID="block-error"
              tone="danger"
              title={t('safety.block.failedTitle')}
              body={errorMessage(failure.error)}
            />
          ) : null}
          <View style={{ gap: spacing.sm }}>
            <Button
              testID="block-confirm"
              label={t('safety.block.confirm')}
              icon="cancel"
              variant="destructive"
              size="lg"
              fullWidth
              loading={pending === 'block'}
              onPress={() => void confirm()}
            />
            <Button
              testID="block-cancel"
              label={t('safety.block.cancel')}
              variant="ghost"
              fullWidth
              disabled={pending === 'block'}
              onPress={closeModal}
            />
          </View>
        </View>
      </Screen>
    </>
  );
}
