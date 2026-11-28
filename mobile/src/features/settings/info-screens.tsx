import { useApolloClient, useQuery } from '@apollo/client/react';
import Constants from 'expo-constants';
import { router, Stack } from 'expo-router';
import { useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { FormBanner } from '@/features/auth/auth-form-parts';
import { DataState, useRefresh } from '@/features/system/data-state';
import type { StaticPageSlug } from '@/graphql/graphql';
import { useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  Button,
  EmptyState,
  Skeleton,
  SkeletonGroup,
  Text,
  TextArea,
  ThemedRefreshControl,
  useTheme,
  useToast,
} from '@/ui';

import { SettingsScreenFrame } from './settings-frame';
import { SendFeedbackDocument, StaticPageDocument } from './settings-operations';
import { feedbackMaxLength } from './settings-schemas';
import { parseStaticPage } from './static-page';

/**
 * Blocked users (BR-12.9). The list and unblocking arrive with the safety task (P4-10); until
 * then the screen says truthfully that nobody is blocked.
 */
export function BlockedUsersScreen() {
  const { t } = useTranslation();
  return (
    <SettingsScreenFrame id="settingsBlocked">
      <EmptyState
        testID="blocked-empty"
        icon="account-cancel-outline"
        title={t('settings.blocked.title')}
        body={t('settings.blocked.body')}
      />
    </SettingsScreenFrame>
  );
}

function PageSkeleton() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <SkeletonGroup
      testID="static-page-skeleton"
      accessibilityLabel={t('ui.loading')}
      style={{ gap: spacing.md }}
    >
      <Skeleton width="55%" />
      <Skeleton />
      <Skeleton />
      <Skeleton width="80%" />
      <Skeleton width="45%" />
      <Skeleton />
      <Skeleton width="70%" />
    </SkeletonGroup>
  );
}

/**
 * Help, privacy policy and terms: the server's text in the app language, drawn from plain
 * paragraphs and "# " headings with ordinary text components (D-052).
 */
function StaticPageScreen({
  id,
  slug,
  footer,
}: {
  id: string;
  slug: StaticPageSlug;
  footer?: ReactNode;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const format = useFormat();
  const { data, loading, error, refetch } = useQuery(StaticPageDocument, {
    variables: { slug },
    notifyOnNetworkStatusChange: true,
  });
  const { refreshing, onRefresh } = useRefresh(refetch);
  const page = data?.staticPage;

  return (
    <>
      {page ? <Stack.Screen options={{ title: page.title }} /> : null}
      <SettingsScreenFrame
        id={id}
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      >
        <View style={{ paddingTop: spacing.md }}>
          <DataState
            data={page}
            loading={loading}
            error={error}
            onRetry={() => void refetch().catch(() => undefined)}
            skeleton={<PageSkeleton />}
          >
            {(content) => (
              <View testID="static-page" style={{ gap: spacing.md }}>
                {parseStaticPage(content.body).map((block, index) =>
                  block.kind === 'heading' ? (
                    <Text
                      key={index}
                      variant="title3"
                      accessibilityRole="header"
                      style={{ paddingTop: spacing.md }}
                    >
                      {block.text}
                    </Text>
                  ) : (
                    <Text key={index} variant="body" selectable>
                      {block.text}
                    </Text>
                  ),
                )}
                <Text variant="caption" color="textSecondary" testID="static-page-updated">
                  {t('settings.page.updated', { date: format.date(content.updatedAt, 'long') })}
                </Text>
                {footer}
              </View>
            )}
          </DataState>
        </View>
      </SettingsScreenFrame>
    </>
  );
}

export function HelpScreen() {
  const { t } = useTranslation();
  return (
    <StaticPageScreen
      id="settingsHelp"
      slug="HELP"
      footer={
        <Button
          testID="help-feedback"
          label={t('settings.help.contact')}
          icon="message-text-outline"
          variant="secondary"
          fullWidth
          onPress={() => router.push(routes.settingsFeedback)}
        />
      }
    />
  );
}

export function PrivacyPolicyScreen() {
  return <StaticPageScreen id="settingsPrivacyPolicy" slug="PRIVACY_POLICY" />;
}

export function TermsScreen() {
  return <StaticPageScreen id="settingsTerms" slug="TERMS_OF_USE" />;
}

/** The version the app reports with feedback (`SendFeedbackInput.appVersion`, 1 to 32 characters). */
export function appVersion(): string {
  return (Constants.expoConfig?.version ?? 'unknown').slice(0, 32);
}

/** Send feedback (BR-20.5): free text and the app version, sent with `sendFeedback`. */
export function FeedbackScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const client = useApolloClient();
  const toast = useToast();
  const message = useErrorMessage();
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [banner, setBanner] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const inFlight = useRef(false);
  const version = appVersion();
  const trimmed = text.trim();

  async function send() {
    if (inFlight.current || trimmed === '') return;
    inFlight.current = true;
    setBusy(true);
    setBanner(null);
    try {
      await client.mutate({
        mutation: SendFeedbackDocument,
        variables: { input: { text: trimmed, appVersion: version } },
      });
      setSent(true);
      setText('');
      toast.show({ message: t('settings.feedback.sentToast'), tone: 'success' });
    } catch (error) {
      // The draft stays so the user can send it again (rate limits include the wait).
      setBanner(message(error));
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  return (
    <SettingsScreenFrame id="settingsFeedback" keyboardAvoiding>
      {sent ? (
        <EmptyState
          testID="feedback-sent"
          icon="check-circle-outline"
          tone="primary"
          title={t('settings.feedback.thanksTitle')}
          body={t('settings.feedback.thanksBody')}
          action={{
            label: t('settings.feedback.sendAnother'),
            variant: 'secondary',
            onPress: () => setSent(false),
          }}
        />
      ) : (
        <View style={{ gap: spacing.lg, paddingTop: spacing.md }}>
          <Text variant="body" color="textSecondary">
            {t('settings.feedback.intro')}
          </Text>
          <TextArea
            testID="feedback-text"
            label={t('settings.feedback.label')}
            placeholder={t('settings.feedback.placeholder')}
            value={text}
            onChangeText={setText}
            limit={feedbackMaxLength}
            maxLength={feedbackMaxLength}
            minLines={6}
          />
          <Text variant="caption" color="textSecondary" testID="feedback-version">
            {t('settings.feedback.version', { version })}
          </Text>
          <FormBanner message={banner} />
          <Button
            testID="feedback-send"
            label={t('settings.feedback.send')}
            icon="send-outline"
            size="lg"
            fullWidth
            loading={busy}
            disabled={trimmed === ''}
            onPress={() => void send()}
          />
        </View>
      )}
    </SettingsScreenFrame>
  );
}
