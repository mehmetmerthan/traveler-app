import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import { ActionSheet, IconButton } from '@/ui';

/** Step 1 of the check-in flow: nearby places and search. */
export function NearbyScreen() {
  return <PlaceholderScreen id="nearby" icon="map-marker-radius-outline" nativeHeader />;
}

/** Step 2: note, photos and share. */
export function ComposeScreen() {
  return <PlaceholderScreen id="compose" icon="pencil-outline" />;
}

/** Step 3: result and celebration. */
export function CheckInResultScreen() {
  return <PlaceholderScreen id="result" icon="party-popper" />;
}

/** Check-in detail. The more menu reaches the report modal. */
export function CheckInDetailScreen({ checkInId }: { checkInId: string }) {
  const { t } = useTranslation();
  const [menuOpen, setMenuOpen] = useState(false);

  return (
    <>
      <PlaceholderScreen
        id="checkInDetail"
        icon="map-marker-check-outline"
        headerRight={() => (
          <IconButton
            testID="check-in-more"
            icon="dots-horizontal"
            label={t('shell.moreActions')}
            onPress={() => setMenuOpen(true)}
          />
        )}
        actions={[
          {
            label: t('screens.likers.title'),
            href: routes.checkInLikers(checkInId),
            icon: 'heart-outline',
            variant: 'secondary',
          },
          {
            label: t('screens.photoViewer.title'),
            href: routes.checkInPhotos(checkInId),
            icon: 'image-outline',
          },
          {
            label: t('screens.checkInEdit.title'),
            href: routes.checkInEdit(checkInId),
            icon: 'pencil-outline',
          },
        ]}
      />
      <ActionSheet
        visible={menuOpen}
        onClose={() => setMenuOpen(false)}
        actions={[
          {
            key: 'report',
            label: t('shell.report'),
            icon: 'flag-outline',
            onPress: () => router.push(routes.report('CHECK_IN', checkInId)),
          },
        ]}
      />
    </>
  );
}

export function CheckInEditScreen() {
  return <PlaceholderScreen id="checkInEdit" icon="pencil-outline" />;
}

export function LikersScreen() {
  return <PlaceholderScreen id="likers" icon="heart-outline" />;
}

export function PhotoViewerScreen() {
  return <PlaceholderScreen id="photoViewer" icon="image-outline" />;
}
