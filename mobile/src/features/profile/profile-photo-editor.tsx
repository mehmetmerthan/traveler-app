import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ActivityIndicator, View } from 'react-native';

import { openAppSettings } from '@/lib/permissions';
import {
  ActionSheet,
  BottomSheet,
  IconButton,
  PermissionPrompt,
  Text,
  useTheme,
  type ActionSheetAction,
} from '@/ui';

import { ProfileAvatar, ProfileCover, type ProfilePhoto } from './profile-images';
import type { PhotoChange, PhotoTarget, useProfilePhotos } from './use-profile-photos';

type Photos = ReturnType<typeof useProfilePhotos>;

/** The photo to show: the pending change if any, otherwise what the server has. */
function effectivePhoto(change: PhotoChange, current: ProfilePhoto): ProfilePhoto {
  if (change?.kind === 'new') return { url: change.media.url };
  if (change?.kind === 'cleared') return null;
  return current;
}

/** Dim layer with a spinner while a photo is being picked, optimized or uploaded. */
function BusyOverlay({ label }: { label: string }) {
  const { colors } = useTheme();
  return (
    <View
      accessible
      accessibilityLabel={label}
      accessibilityState={{ busy: true }}
      style={{
        position: 'absolute',
        top: 0,
        right: 0,
        bottom: 0,
        left: 0,
        alignItems: 'center',
        justifyContent: 'center',
        backgroundColor: colors.overlay,
      }}
    >
      <ActivityIndicator color={colors.textInverse} />
    </View>
  );
}

/**
 * Cover photo with the avatar overlapping its lower edge, each with a change button (PRF-5).
 * A button opens a sheet: choose from the library, take a photo, remove. The camera permission
 * prompt (PERM-2, PERM-4) appears in a sheet when the camera is not allowed.
 */
export function ProfilePhotoEditor({
  photos,
  name,
  avatar,
  cover,
}: {
  photos: Photos;
  name: string;
  avatar: ProfilePhoto;
  cover: ProfilePhoto;
}) {
  const { t } = useTranslation();
  const { spacing, sizes, radii } = useTheme();
  const [menu, setMenu] = useState<PhotoTarget | null>(null);

  const shownAvatar = effectivePhoto(photos.changes.avatar, avatar);
  const shownCover = effectivePhoto(photos.changes.cover, cover);

  const actionsFor = (target: PhotoTarget): ActionSheetAction[] => {
    const current = target === 'avatar' ? shownAvatar : shownCover;
    const actions: ActionSheetAction[] = [
      {
        key: 'library',
        label: t('profile.photos.library'),
        icon: 'image-multiple-outline',
        onPress: () => void photos.choose(target, 'library'),
      },
      {
        key: 'camera',
        label: t('profile.photos.camera'),
        icon: 'camera-outline',
        onPress: () => void photos.choose(target, 'camera'),
      },
    ];
    if (current) {
      actions.push({
        key: 'remove',
        label: t(`profile.photos.remove.${target}`),
        icon: 'trash-can-outline',
        destructive: true,
        onPress: () => photos.remove(target),
      });
    }
    return actions;
  };

  return (
    <View testID="photo-editor">
      <View>
        <ProfileCover
          testID="edit-cover"
          photo={shownCover}
          decorative
          style={{ borderRadius: radii.none }}
        />
        {photos.busy === 'cover' ? <BusyOverlay label={t('profile.photos.uploading')} /> : null}
        <View style={{ position: 'absolute', right: spacing.sm, bottom: spacing.sm }}>
          <IconButton
            testID="edit-cover-change"
            icon="camera-outline"
            variant="filled"
            label={t('profile.photos.changeCover')}
            disabled={photos.busy !== null}
            onPress={() => setMenu('cover')}
          />
        </View>
      </View>
      <View style={{ marginTop: -(sizes.avatarXl / 2), paddingHorizontal: spacing.lg }}>
        <View style={{ alignSelf: 'flex-start' }}>
          <ProfileAvatar testID="edit-avatar" photo={shownAvatar} name={name} size="xl" ring />
          {photos.busy === 'avatar' ? (
            <View
              style={{
                position: 'absolute',
                top: 0,
                right: 0,
                bottom: 0,
                left: 0,
                borderRadius: radii.pill,
                overflow: 'hidden',
              }}
            >
              <BusyOverlay label={t('profile.photos.uploading')} />
            </View>
          ) : null}
          <View style={{ position: 'absolute', right: -spacing.sm, bottom: -spacing.xs }}>
            <IconButton
              testID="edit-avatar-change"
              icon="camera-outline"
              variant="filled"
              label={t('profile.photos.changeAvatar')}
              disabled={photos.busy !== null}
              onPress={() => setMenu('avatar')}
            />
          </View>
        </View>
      </View>
      {photos.busy ? (
        <Text variant="caption" color="textSecondary" style={{ paddingTop: spacing.sm }}>
          {t('profile.photos.uploading')}
        </Text>
      ) : null}

      <ActionSheet
        visible={menu !== null}
        onClose={() => setMenu(null)}
        title={menu ? t(`profile.photos.title.${menu}`) : undefined}
        actions={menu ? actionsFor(menu) : []}
      />

      <BottomSheet
        visible={photos.permission !== null}
        onClose={photos.dismissPermission}
        testID="photo-permission"
      >
        {photos.permission ? (
          <PermissionPrompt
            kind="camera"
            state={photos.permission.state}
            onAllow={() => {
              const { target } = photos.permission ?? { target: 'avatar' as const };
              void photos.choose(target, 'camera');
            }}
            onOpenSettings={() => void openAppSettings()}
            onNotNow={photos.dismissPermission}
          />
        ) : null}
      </BottomSheet>
    </View>
  );
}
