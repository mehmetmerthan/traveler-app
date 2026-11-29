import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { ActivityIndicator, ScrollView, View } from 'react-native';

import { useMediaSource } from '@/lib/api';
import { openAppSettings } from '@/lib/permissions';
import {
  ActionSheet,
  BottomSheet,
  Button,
  CoverImage,
  Icon,
  PermissionPrompt,
  Text,
  Touchable,
  useTheme,
  type ActionSheetAction,
} from '@/ui';

import type { ComposePhoto } from './compose-store';
import type { PhotoSource, useComposePhotos } from './use-compose-photos';

type Photos = ReturnType<typeof useComposePhotos>;

export type ComposePhotosProps = {
  photos: readonly ComposePhoto[];
  /** From `checkInRules.maxPhotos`. */
  maxPhotos: number;
  actions: Photos;
};

/** Dim layer over a tile, with its content centered. The text sits on the scrim (DESIGN_SYSTEM 4.3). */
function TileOverlay({ children }: { children: ReactNode }) {
  const { colors, spacing } = useTheme();
  return (
    <View
      style={{
        position: 'absolute',
        top: 0,
        right: 0,
        bottom: 0,
        left: 0,
        alignItems: 'center',
        justifyContent: 'center',
        gap: spacing.xs,
        backgroundColor: colors.overlay,
      }}
    >
      {children}
    </View>
  );
}

function PhotoTile({
  photo,
  index,
  total,
  onOpen,
  onRemove,
}: {
  photo: ComposePhoto;
  index: number;
  total: number;
  onOpen: () => void;
  onRemove: () => void;
}) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  // A photo that is already saved (editing) is shown from the server, with the access token.
  const saved = useMediaSource(photo.image ? null : photo.media?.thumbnailUrl);
  const position = { index: index + 1, total };
  const labelKey =
    photo.status === 'uploading'
      ? 'tileUploading'
      : photo.status === 'failed'
        ? 'tileFailed'
        : 'tile';

  return (
    <View style={{ width: sizes.avatarXl + spacing.xxl }}>
      <Touchable
        testID={`compose-photo-${photo.key}`}
        accessibilityRole="button"
        accessibilityLabel={t(`checkin.compose.photos.${labelKey}`, position)}
        accessibilityHint={t('checkin.compose.photos.optionsLabel', position)}
        onPress={onOpen}
        feedback="opacity"
      >
        <CoverImage
          testID={`compose-photo-${photo.key}-preview`}
          decorative
          ratio="photo"
          uri={photo.image?.uri ?? saved?.uri}
          headers={saved?.headers}
        >
          {photo.status === 'uploading' ? (
            <TileOverlay>
              <ActivityIndicator color={colors.textInverse} />
              <Text variant="caption" color="textInverse">
                {t('checkin.compose.photos.uploading')}
              </Text>
            </TileOverlay>
          ) : null}
          {photo.status === 'failed' ? (
            <TileOverlay>
              <Icon name="alert-circle-outline" color="textInverse" />
              <Text variant="caption" color="textInverse">
                {t('checkin.compose.photos.failed')}
              </Text>
            </TileOverlay>
          ) : null}
        </CoverImage>
      </Touchable>
      <Touchable
        testID={`compose-photo-remove-${photo.key}`}
        accessibilityRole="button"
        accessibilityLabel={`${t('checkin.compose.photos.remove')}, ${t('checkin.compose.photos.tile', position)}`}
        onPress={onRemove}
        feedback="opacity"
        style={{
          position: 'absolute',
          top: spacing.xxs,
          right: spacing.xxs,
          width: sizes.touchTarget,
          height: sizes.touchTarget,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <View
          style={{
            width: sizes.avatarSm,
            height: sizes.avatarSm,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: colors.overlay,
          }}
        >
          <Icon name="close" size="sm" color="textInverse" />
        </View>
      </Touchable>
    </View>
  );
}

/**
 * The photos of a check-in: previews in the order they were added, each with remove and an
 * options sheet (replace from the library or camera, retry a failed upload), and the camera and
 * library buttons while there is room. The maximum comes from the server.
 */
export function ComposePhotos({ photos, maxPhotos, actions }: ComposePhotosProps) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const [openKey, setOpenKey] = useState<string | null>(null);
  const [lastSource, setLastSource] = useState<PhotoSource>('camera');
  const full = photos.length >= maxPhotos;
  const open = photos.find((photo) => photo.key === openKey);
  const openIndex = open ? photos.indexOf(open) + 1 : 0;

  const add = (source: PhotoSource) => {
    setLastSource(source);
    void actions.choose(source);
  };

  const sheetActions: ActionSheetAction[] = open
    ? [
        ...(open.status === 'failed' && open.error?.retryable
          ? [
              {
                key: 'retry',
                label: t('checkin.compose.photos.retry', { index: openIndex }),
                icon: 'refresh' as const,
                onPress: () => actions.retry(open.key),
              },
            ]
          : []),
        {
          key: 'replace-library',
          label: t('checkin.compose.photos.replaceLibrary'),
          icon: 'image-multiple-outline',
          onPress: () => void actions.choose('library', open.key),
        },
        {
          key: 'replace-camera',
          label: t('checkin.compose.photos.replaceCamera'),
          icon: 'camera-outline',
          onPress: () => void actions.choose('camera', open.key),
        },
        {
          key: 'remove',
          label: t('checkin.compose.photos.remove'),
          icon: 'trash-can-outline',
          destructive: true,
          onPress: () => actions.remove(open.key),
        },
      ]
    : [];

  return (
    <View testID="compose-photos" style={{ gap: spacing.md }}>
      <View
        style={{ flexDirection: 'row', alignItems: 'baseline', justifyContent: 'space-between' }}
      >
        <Text variant="title3" accessibilityRole="header">
          {t('checkin.compose.photos.title')}
        </Text>
        <Text
          variant="numeralSmall"
          color="textSecondary"
          accessibilityLabel={t('checkin.compose.photos.countLabel', {
            count: photos.length,
            max: maxPhotos,
          })}
        >
          {t('checkin.compose.photos.count', { count: photos.length, max: maxPhotos })}
        </Text>
      </View>

      {photos.length > 0 ? (
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={{ gap: spacing.sm }}
          testID="compose-photo-strip"
        >
          {photos.map((photo, index) => (
            <PhotoTile
              key={photo.key}
              photo={photo}
              index={index}
              total={photos.length}
              onOpen={() => setOpenKey(photo.key)}
              onRemove={() => actions.remove(photo.key)}
            />
          ))}
        </ScrollView>
      ) : null}

      {actions.notice ? (
        <Text variant="body" color="danger" testID="compose-photo-notice" accessibilityRole="alert">
          {actions.notice}
        </Text>
      ) : null}

      {full ? (
        <Text variant="body" color="textSecondary">
          {t('checkin.compose.photos.full')}
        </Text>
      ) : (
        <View style={{ gap: spacing.sm }}>
          {photos.length === 0 ? (
            <Text variant="body" color="textSecondary">
              {t('checkin.compose.photos.empty')}
            </Text>
          ) : null}
          <View style={{ flexDirection: 'row', gap: spacing.sm }}>
            <Button
              testID="compose-add-camera"
              label={t('checkin.compose.photos.camera')}
              icon="camera-outline"
              variant="secondary"
              loading={actions.picking && lastSource === 'camera'}
              disabled={actions.picking && lastSource !== 'camera'}
              onPress={() => add('camera')}
            />
            <Button
              testID="compose-add-library"
              label={t('checkin.compose.photos.library')}
              icon="image-multiple-outline"
              variant="secondary"
              loading={actions.picking && lastSource === 'library'}
              disabled={actions.picking && lastSource !== 'library'}
              onPress={() => add('library')}
            />
          </View>
        </View>
      )}

      <ActionSheet
        visible={open !== undefined}
        onClose={() => setOpenKey(null)}
        title={t('checkin.compose.photos.options', { index: openIndex })}
        actions={sheetActions}
      />

      <BottomSheet
        visible={actions.permission !== null}
        onClose={actions.dismissPermission}
        testID="compose-camera-permission"
      >
        {actions.permission ? (
          <PermissionPrompt
            kind="camera"
            state={actions.permission}
            onAllow={() => void actions.choose('camera')}
            onOpenSettings={() => void openAppSettings()}
            onNotNow={actions.dismissPermission}
          />
        ) : null}
      </BottomSheet>
    </View>
  );
}
