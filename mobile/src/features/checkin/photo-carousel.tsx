import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  FlatList,
  View,
  type LayoutChangeEvent,
  type NativeScrollEvent,
  type NativeSyntheticEvent,
} from 'react-native';

import { Touchable, useTheme } from '@/ui';

import { CheckInPhoto, type CheckInPhotoData } from './check-in-photo';

export type PhotoCarouselProps = {
  photos: readonly CheckInPhotoData[];
  /** A photo was pressed: opens the full-screen viewer at that photo. */
  onOpen: (index: number) => void;
  /** `thumbnail` in lists, `full` on the detail. */
  size?: 'thumbnail' | 'full';
  testID?: string;
};

/** Page indicator: the current page is a longer `primary` pill, the others small `borderStrong` dots. */
function PageDots({ count, index, testID }: { count: number; index: number; testID?: string }) {
  const { colors, spacing, radii } = useTheme();
  return (
    <View
      testID={testID}
      accessible={false}
      importantForAccessibility="no-hide-descendants"
      accessibilityElementsHidden
      style={{
        flexDirection: 'row',
        alignSelf: 'center',
        alignItems: 'center',
        gap: spacing.xs,
        paddingTop: spacing.sm,
      }}
    >
      {Array.from({ length: count }, (_, page) => (
        <View
          key={page}
          testID={testID ? `${testID}-${page}` : undefined}
          style={{
            width: page === index ? spacing.lg : spacing.sm,
            height: spacing.sm,
            borderRadius: radii.pill,
            backgroundColor: page === index ? colors.primary : colors.borderStrong,
          }}
        />
      ))}
    </View>
  );
}

/**
 * The photos of a check-in (FEED-5): one photo fills the width, several are paged by swiping
 * left and right with a page indicator under them. Every photo keeps the 4:3 ratio so the card
 * does not jump while paging. Pressing a photo opens the viewer at that photo.
 */
export function PhotoCarousel({ photos, onOpen, size = 'thumbnail', testID }: PhotoCarouselProps) {
  const { t } = useTranslation();
  const [width, setWidth] = useState(0);
  const [index, setIndex] = useState(0);
  const total = photos.length;

  const onLayout = (event: LayoutChangeEvent) => setWidth(event.nativeEvent.layout.width);

  const onScrollEnd = useCallback(
    (event: NativeSyntheticEvent<NativeScrollEvent>) => {
      if (width <= 0) return;
      const page = Math.round(event.nativeEvent.contentOffset.x / width);
      setIndex(Math.min(Math.max(page, 0), total - 1));
    },
    [width, total],
  );

  const renderPhoto = (photo: CheckInPhotoData, position: number) => (
    <Touchable
      testID={testID ? `${testID}-photo-${position}` : undefined}
      accessibilityRole="imagebutton"
      accessibilityLabel={
        total > 1
          ? t('checkin.card.photoOpen', { index: position + 1, total })
          : t('checkin.card.photoOpenSingle')
      }
      feedback="none"
      onPress={() => onOpen(position)}
    >
      <CheckInPhoto
        photo={photo}
        size={size}
        testID={testID ? `${testID}-photo-${position}-img` : undefined}
      />
    </Touchable>
  );

  if (total === 0) return null;
  if (total === 1) {
    return (
      <View testID={testID} accessibilityLabel={t('checkin.card.photosLabel')}>
        {renderPhoto(photos[0], 0)}
      </View>
    );
  }

  return (
    <View testID={testID} onLayout={onLayout} accessibilityLabel={t('checkin.card.photosLabel')}>
      {width > 0 ? (
        <FlatList
          testID={testID ? `${testID}-pager` : undefined}
          data={photos}
          horizontal
          pagingEnabled
          nestedScrollEnabled
          showsHorizontalScrollIndicator={false}
          keyExtractor={(photo) => photo.id}
          getItemLayout={(_data, position) => ({
            length: width,
            offset: width * position,
            index: position,
          })}
          onMomentumScrollEnd={onScrollEnd}
          renderItem={({ item, index: position }) => (
            <View style={{ width }}>{renderPhoto(item, position)}</View>
          )}
        />
      ) : (
        <CheckInPhoto photo={photos[0]} size={size} />
      )}
      <PageDots count={total} index={index} testID={testID ? `${testID}-dots` : undefined} />
    </View>
  );
}
