import { useCallback, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  FlatList,
  View,
  useWindowDimensions,
  type LayoutChangeEvent,
  type NativeScrollEvent,
  type NativeSyntheticEvent,
} from 'react-native';
import { Gesture, GestureDetector, GestureHandlerRootView } from 'react-native-gesture-handler';
import Animated, {
  interpolate,
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { scheduleOnRN } from 'react-native-worklets';

import { IconButton, Text, useInsets, useReduceMotion, useTheme } from '@/ui';

import type { CheckInPhotoData } from './check-in-photo';
import { ZoomableImage } from './zoomable-image';

export type PhotoViewerProps = {
  photos: readonly CheckInPhotoData[];
  /** The photo shown first (0-based). */
  initialIndex?: number;
  /** Close button, swipe down and the system back gesture all end here. */
  onClose: () => void;
  /** Report the photo on screen (by `Photo.id`). Without it the viewer has no report control. */
  onReport?: (photoId: string) => void;
  testID?: string;
};

/** How far (as a fraction of the height) a vertical swipe must travel, or how fast in points per second, to dismiss. */
const dismissDistance = 0.18;
const dismissVelocity = 900;

/**
 * The full-screen photo viewer (FEED-6): photos on the `inverse` background, swipe left and right
 * between them, pinch or double-tap to zoom, swipe down (or the close button) to leave. While a
 * photo is zoomed, paging and the dismiss swipe are off so dragging moves the photo instead.
 * Photos are shown with `contain`, never cropped (DESIGN_SYSTEM 8.4).
 */
export function PhotoViewer({
  photos,
  initialIndex = 0,
  onClose,
  onReport,
  testID,
}: PhotoViewerProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes } = useTheme();
  const insets = useInsets();
  const reduceMotion = useReduceMotion();
  const window = useWindowDimensions();
  const total = photos.length;
  const start = Math.min(Math.max(initialIndex, 0), Math.max(total - 1, 0));
  const [index, setIndex] = useState(start);
  const [zoomed, setZoomed] = useState(false);
  const [area, setArea] = useState({ width: window.width, height: window.height });

  const onLayout = (event: LayoutChangeEvent) => {
    const { width, height } = event.nativeEvent.layout;
    if (width > 0 && height > 0) setArea({ width, height });
  };
  const onScrollEnd = useCallback(
    (event: NativeSyntheticEvent<NativeScrollEvent>) => {
      const page = Math.round(event.nativeEvent.contentOffset.x / area.width);
      setIndex(Math.min(Math.max(page, 0), total - 1));
    },
    [area.width, total],
  );

  // Swipe down (or up) to dismiss while no photo is zoomed; the backdrop fades with the drag.
  const drag = useSharedValue(0);
  const dismiss = useMemo(
    () =>
      Gesture.Pan()
        .enabled(!zoomed)
        .activeOffsetY([-16, 16])
        .failOffsetX([-16, 16])
        .onUpdate((event) => {
          drag.set(event.translationY);
        })
        .onEnd((event) => {
          const far = Math.abs(event.translationY) > area.height * dismissDistance;
          const fast = Math.abs(event.velocityY) > dismissVelocity;
          if (far || fast) {
            drag.set(
              withTiming(event.translationY > 0 ? area.height : -area.height, { duration: 150 }),
            );
            scheduleOnRN(onClose);
          } else {
            drag.set(withSpring(0, { duration: 300, dampingRatio: 0.8 }));
          }
        }),
    [zoomed, area.height, drag, onClose],
  );
  const contentStyle = useAnimatedStyle(() => ({
    transform: [{ translateY: reduceMotion ? 0 : drag.get() }],
    opacity: interpolate(Math.abs(drag.get()), [0, area.height / 2], [1, 0.4], 'clamp'),
  }));

  const label = (position: number) =>
    zoomed && position === index
      ? t('checkin.viewer.zoomed')
      : t('checkin.viewer.label', { index: position + 1, total });

  // Its own root view: a screen presented as a full-screen modal does not always sit under the app's.
  return (
    <GestureHandlerRootView
      testID={testID}
      style={{ flex: 1, backgroundColor: colors.inverse, paddingTop: insets.top }}
    >
      <View
        style={{
          flexDirection: 'row',
          alignItems: 'center',
          justifyContent: 'space-between',
          paddingHorizontal: spacing.sm,
          minHeight: sizes.touchTarget,
        }}
      >
        <IconButton
          testID={testID ? `${testID}-close` : undefined}
          icon="close"
          label={t('checkin.viewer.close')}
          onPress={onClose}
          variant="tonal"
        />
        {total > 1 ? (
          <Text
            variant="numeralSmall"
            color="textInverse"
            testID={testID ? `${testID}-position` : undefined}
            accessibilityLabel={t('checkin.viewer.position', { index: index + 1, total })}
            accessibilityLiveRegion="polite"
          >
            {`${index + 1} / ${total}`}
          </Text>
        ) : null}
        {onReport ? (
          <IconButton
            testID={testID ? `${testID}-report` : undefined}
            icon="flag-outline"
            label={t('safety.report.entryPhoto')}
            onPress={() => {
              const photo = photos[index];
              if (photo) onReport(photo.id);
            }}
            variant="tonal"
          />
        ) : (
          <View style={{ width: sizes.touchTarget }} />
        )}
      </View>

      <GestureDetector gesture={dismiss}>
        <Animated.View style={[{ flex: 1 }, contentStyle]} onLayout={onLayout}>
          <FlatList
            testID={testID ? `${testID}-pager` : undefined}
            data={photos}
            horizontal
            pagingEnabled
            scrollEnabled={!zoomed}
            showsHorizontalScrollIndicator={false}
            keyExtractor={(photo) => photo.id}
            initialScrollIndex={start}
            getItemLayout={(_data, position) => ({
              length: area.width,
              offset: area.width * position,
              index: position,
            })}
            onMomentumScrollEnd={onScrollEnd}
            renderItem={({ item, index: position }) => (
              <ZoomableImage
                testID={testID ? `${testID}-photo-${position}` : undefined}
                url={item.url}
                width={area.width}
                height={area.height}
                label={label(position)}
                onZoomChange={setZoomed}
              />
            )}
          />
        </Animated.View>
      </GestureDetector>
      <View style={{ height: insets.bottom }} />
    </GestureHandlerRootView>
  );
}
