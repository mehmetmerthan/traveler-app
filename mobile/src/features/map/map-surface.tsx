import { View, type StyleProp, type ViewStyle } from 'react-native';
import MapView, { Marker } from 'react-native-maps';

import { useTheme } from '@/ui';

import { mapProvider } from './map-provider';
import { placePreviewDelta } from './maps-settings';

export type MapPoint = {
  id: string;
  latitude: number;
  longitude: number;
  /** Shown by the system when the marker is selected. */
  title?: string;
};

export type MapSurfaceProps = {
  /** Where the map is centered, in degrees. */
  latitude: number;
  longitude: number;
  /** Markers drawn on the map. */
  points?: readonly MapPoint[];
  /**
   * `false` makes a static preview (no pan, zoom, rotate or tilt; touches pass through to the
   * screen behind it). `true` is a full map for the visit-map screen.
   */
  interactive?: boolean;
  /** Visible span in degrees; defaults to a place-sized view. */
  delta?: number;
  onPointPress?: (id: string) => void;
  /** Describes the map for assistive technology. */
  accessibilityLabel: string;
  /** Height over width; the preview is wider than tall. */
  ratio?: number;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/**
 * The one place the app renders a native map (`react-native-maps`, Google provider where it is
 * linked). Screens use this wrapper and tests mock it, so no screen depends on native map views.
 * The place preview is a static, labelled image-like surface; P3-08 reuses it interactively.
 */
export function MapSurface({
  latitude,
  longitude,
  points = [],
  interactive = false,
  delta = placePreviewDelta,
  onPointPress,
  accessibilityLabel,
  ratio,
  testID,
  style,
}: MapSurfaceProps) {
  const { colors, radii, aspectRatios } = useTheme();
  return (
    <View
      testID={testID}
      pointerEvents={interactive ? 'auto' : 'none'}
      accessible={!interactive}
      accessibilityRole={interactive ? undefined : 'image'}
      accessibilityLabel={interactive ? undefined : accessibilityLabel}
      style={[
        {
          width: '100%',
          aspectRatio: ratio ?? aspectRatios.cover,
          overflow: 'hidden',
          borderRadius: radii.md,
          borderCurve: 'continuous',
          backgroundColor: colors.sunken,
        },
        style,
      ]}
    >
      <MapView
        provider={mapProvider()}
        style={{ flex: 1 }}
        initialRegion={{ latitude, longitude, latitudeDelta: delta, longitudeDelta: delta }}
        scrollEnabled={interactive}
        zoomEnabled={interactive}
        rotateEnabled={interactive}
        pitchEnabled={interactive}
        zoomControlEnabled={false}
        toolbarEnabled={false}
        moveOnMarkerPress={false}
        liteMode={!interactive}
        showsUserLocation={false}
      >
        {points.map((point) => (
          <Marker
            key={point.id}
            coordinate={{ latitude: point.latitude, longitude: point.longitude }}
            title={point.title}
            pinColor={colors.primary}
            onPress={onPointPress ? () => onPointPress(point.id) : undefined}
          />
        ))}
      </MapView>
    </View>
  );
}
