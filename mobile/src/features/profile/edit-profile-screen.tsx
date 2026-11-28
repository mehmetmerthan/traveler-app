import { useApolloClient } from '@apollo/client/react';
import { zodResolver } from '@hookform/resolvers/zod';
import { router, Stack } from 'expo-router';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { FormBanner } from '@/features/auth/auth-form-parts';
import { mapSubmitError } from '@/features/auth/submit-errors';
import { DataState } from '@/features/system/data-state';
import { useLeaveGuard } from '@/features/system/use-leave-guard';
import { useSingleFlight } from '@/features/system/use-single-flight';
import type { UpdateProfileInput } from '@/graphql/graphql';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { routes } from '@/lib/routes';
import {
  Button,
  Card,
  Dialog,
  FormField,
  ListItem,
  Screen,
  Skeleton,
  SkeletonGroup,
  Text,
  useTheme,
  useToast,
} from '@/ui';

import { ProfilePhotoEditor } from './profile-photo-editor';
import { SetSocialLinksDocument, UpdateProfileDocument } from './profile-operations';
import { bioMaxLength, editProfileSchema, type EditProfileForm } from './profile-schemas';
import {
  sameSocialLinks,
  socialLinksToValues,
  socialPlatforms,
  valuesToSocialLinks,
  type SocialLinkValues,
} from './social-links';
import { useOwnProfile, type OwnProfile } from './use-own-profile';
import { useProfilePhotos, type PhotoChange } from './use-profile-photos';

type Changes = { avatar: PhotoChange; cover: PhotoChange };

/**
 * The `updateProfile` input that differs from what the server has: only changed fields, so a
 * retry after a partial failure never re-sends what already succeeded. Omitted means unchanged
 * (D-052); removing a photo uses the explicit clear flags.
 */
export function buildProfileInput(
  values: Pick<EditProfileForm, 'firstName' | 'lastName' | 'username' | 'bio'>,
  user: Pick<OwnProfile, 'firstName' | 'lastName' | 'username' | 'bio' | 'avatar' | 'cover'>,
  changes: Changes,
): UpdateProfileInput {
  const input: UpdateProfileInput = {};
  const firstName = values.firstName.trim();
  const lastName = values.lastName.trim();
  const username = values.username.trim();
  const bio = values.bio.trim();
  if (firstName !== user.firstName) input.firstName = firstName;
  if (lastName !== user.lastName) input.lastName = lastName;
  if (username.toLowerCase() !== user.username) input.username = username;
  if (bio !== (user.bio ?? '')) input.bio = bio;
  if (changes.avatar?.kind === 'new' && changes.avatar.media.id !== user.avatar?.id) {
    input.avatarMediaId = changes.avatar.media.id;
  } else if (changes.avatar?.kind === 'cleared' && user.avatar) {
    input.clearAvatar = true;
  }
  if (changes.cover?.kind === 'new' && changes.cover.media.id !== user.cover?.id) {
    input.coverMediaId = changes.cover.media.id;
  } else if (changes.cover?.kind === 'cleared' && user.cover) {
    input.clearCover = true;
  }
  return input;
}

function FormSkeleton() {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID="edit-profile-skeleton"
      accessibilityLabel={t('ui.loading')}
      style={{ gap: spacing.lg }}
    >
      <Skeleton shape="block" />
      <Skeleton shape="circle" width={sizes.avatarXl} height={sizes.avatarXl} />
      <Skeleton shape="block" height={sizes.inputHeight} />
      <Skeleton shape="block" height={sizes.inputHeight} />
      <Skeleton shape="block" height={sizes.inputHeight} />
    </SkeletonGroup>
  );
}

function EditProfileFormBody({ user }: { user: OwnProfile }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const client = useApolloClient();
  const message = useErrorMessage();
  const toast = useToast();
  const photos = useProfilePhotos();

  const serverLinks = socialLinksToValues(user.socialLinks);
  const { control, handleSubmit, setError, getValues } = useForm<EditProfileForm>({
    resolver: zodResolver(editProfileSchema),
    mode: 'onTouched',
    defaultValues: {
      firstName: user.firstName,
      lastName: user.lastName,
      username: user.username,
      bio: user.bio ?? '',
      links: serverLinks,
    },
  });
  useWatch({ control });
  const values = getValues();
  const hasChanges =
    Object.keys(buildProfileInput(values, user, photos.changes)).length > 0 ||
    !sameSocialLinks(values.links as SocialLinkValues, serverLinks);

  const [saving, setSaving] = useState(false);
  const [banner, setBanner] = useState<string | null>(null);
  const singleFlight = useSingleFlight();
  const leaveGuard = useLeaveGuard(hasChanges);

  const save = handleSubmit((formValues) =>
    singleFlight(async () => {
      setSaving(true);
      setBanner(null);
      try {
        const input = buildProfileInput(formValues, user, photos.changes);
        if (Object.keys(input).length > 0) {
          await client.mutate({ mutation: UpdateProfileDocument, variables: { input } });
        }
        const links = formValues.links as SocialLinkValues;
        if (!sameSocialLinks(links, serverLinks)) {
          await client.mutate({
            mutation: SetSocialLinksDocument,
            variables: { input: { links: valuesToSocialLinks(links) } },
          });
        }
        leaveGuard.allowLeave();
        toast.show({ message: t('profile.edit.saved'), tone: 'success' });
        router.back();
      } catch (error) {
        const mapped = mapSubmitError(error, ['firstName', 'lastName', 'username', 'bio']);
        for (const [field, key] of Object.entries(mapped.fields)) {
          setError(field as 'username', { type: 'server', message: key });
        }
        if (mapped.banner) setBanner(message(error));
        if (normalizeError(error).code === 'USERNAME_TAKEN') setBanner(null);
      } finally {
        setSaving(false);
      }
    }),
  );

  const fullName = `${user.firstName} ${user.lastName}`.trim();
  const uploading = photos.busy !== null;

  return (
    <View style={{ gap: spacing.xl }}>
      <ProfilePhotoEditor photos={photos} name={fullName} avatar={user.avatar} cover={user.cover} />
      {photos.issue ? (
        <View style={{ gap: spacing.sm }}>
          <FormBanner testID="photo-error" message={photos.issue.message} />
          {photos.issue.retryable && photos.canRetry ? (
            <Button
              testID="photo-retry"
              label={t('ui.retry')}
              variant="secondary"
              onPress={() => void photos.retry()}
            />
          ) : null}
        </View>
      ) : null}

      <View style={{ gap: spacing.lg }}>
        <FormField
          control={control}
          name="firstName"
          label={t('auth.fields.firstName')}
          autoComplete="given-name"
          textContentType="givenName"
          returnKeyType="next"
        />
        <FormField
          control={control}
          name="lastName"
          label={t('auth.fields.lastName')}
          autoComplete="family-name"
          textContentType="familyName"
          returnKeyType="next"
        />
        <FormField
          control={control}
          name="username"
          label={t('auth.fields.username')}
          helper={t('profile.edit.usernameHelper')}
          autoCapitalize="none"
          autoCorrect={false}
          autoComplete="username"
          textContentType="username"
          returnKeyType="next"
        />
        <FormField
          control={control}
          name="bio"
          label={t('profile.edit.bio')}
          helper={t('profile.edit.bioHelper')}
          multiline
          minLines={3}
          counterLimit={bioMaxLength}
          maxLength={bioMaxLength}
        />
      </View>

      <Card padding="none">
        <ListItem
          testID="edit-hometown"
          icon="home-city-outline"
          title={t('shell.hometown')}
          subtitle={user.hometown ? user.hometown.name : t('profile.edit.hometownNone')}
          onPress={() => router.push(routes.hometown)}
        />
      </Card>

      <View style={{ gap: spacing.lg }}>
        <View style={{ gap: spacing.xs }}>
          <Text variant="title3" accessibilityRole="header">
            {t('profile.edit.links')}
          </Text>
          <Text variant="body" color="textSecondary">
            {t('profile.edit.linksHelper')}
          </Text>
        </View>
        {socialPlatforms.map((platform) => (
          <FormField
            key={platform}
            testID={`link-${platform}`}
            control={control}
            name={`links.${platform}`}
            label={t(`profile.platforms.${platform}`)}
            placeholder={t('profile.edit.linkPlaceholder')}
            autoCapitalize="none"
            autoCorrect={false}
            keyboardType="url"
            textContentType="URL"
          />
        ))}
      </View>

      <FormBanner message={banner} />
      <Button
        testID="edit-save"
        label={t('profile.edit.save')}
        size="lg"
        fullWidth
        loading={saving}
        disabled={!hasChanges || uploading}
        onPress={() => void save()}
      />

      <Dialog
        testID="discard-dialog"
        visible={leaveGuard.confirmOpen}
        title={t('profile.edit.discardTitle')}
        message={t('profile.edit.discardBody')}
        confirmLabel={t('profile.edit.discard')}
        cancelLabel={t('profile.edit.keepEditing')}
        destructive
        onConfirm={leaveGuard.discard}
        onCancel={leaveGuard.stay}
      />
    </View>
  );
}

/** Edit profile (PRF-5 to PRF-7): photos, name, username, bio, hometown and social links. */
export function EditProfileScreen() {
  const { t } = useTranslation();
  const { account, loading, error, refetch } = useOwnProfile();
  return (
    <>
      <Stack.Screen options={{ title: t('screens.editProfile.title') }} />
      <Screen edges={['bottom']} keyboardAvoiding testID="screen-editProfile">
        <DataState
          data={account}
          loading={loading}
          error={error}
          onRetry={() => void refetch().catch(() => undefined)}
          skeleton={<FormSkeleton />}
        >
          {(me) => <EditProfileFormBody user={me.profile} />}
        </DataState>
      </Screen>
    </>
  );
}
