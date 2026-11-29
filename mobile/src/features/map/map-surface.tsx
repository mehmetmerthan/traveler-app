import { memo, useEffect, useImperativeHandle, useRef, useState, type Ref } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import MapView, { Marker } from 'react-native-maps';

import { useTheme } from '@/ui';

import type { Region } from './geo';
import { ClusterMarker, MapMarker } from './map-marker';
import { mapProvider } from './map-provider';
import { markerSettleMs, placePreviewDelta } from './maps-settings';

export type MapPoint = {
  id: string;
  latitude: number;
  longitude: number;
  /** Shown by the system when the marker is selected. */
  title?: string;
};

/** A designed marker on the visit map: one place, or a cluster of places. */
export type MapMarkerSpec =
  | {
      kind: 'point';
      id: string;
      latitude: number;
      longitude: number;
      /** Category code, for the glyph. */
      category: string;
      selected?: boolean;
    }
  | { kind: 'cluster'; id: string; latitude: number; longitude: number; count: number };

/** What a screen can ask of the map. */
export type MapSurfaceHandle = {
  /** Moves the view to a region; `durationMs` 0 jumps. */
  animateToRegion: (region: Region, durationMs: number) => void;
};

export type MapSurfaceProps = {
  /** Where the map is centered, in degrees. */
  latitude: number;
  longitude: number;
  /** Plain markers (the place preview). */
  points?: readonly MapPoint[];
  /** Designed markers: category pins and cluster markers (the visit map and its preview). */
  markers?: readonly MapMarkerSpec[];
  /**
   * `false` makes a static preview (no pan, zoom, rotate or tilt; touches pass through to the
   * screen behind it). `true` is a full map for the visit-map screen.
   */
  interactive?: boolean;
  /** Visible span in degrees; defaults to a place-sized view. Ignored when `initialRegion` is set. */
  delta?: number;
  /** Where the map starts, with its own spans. */
  initialRegion?: Region;
  /** Called when the view stops moving (a gesture or an animation ended). */
  onRegionChange?: (region: Region) => void;
  onPointPress?: (id: string) => void;
  /** A designed marker was pressed (a place pin or a cluster). */
  onMarkerPress?: (marker: MapMarkerSpec) => void;
  /** Describes the map for assistive technology. */
  accessibilityLabel: string;
  /** Height over width; the preview is wider than tall. */
  ratio?: number;
  /** Fills the space the parent gives it, square-cornered, instead of keeping a ratio. */
  fill?: boolean;
  /** Receives `animateToRegion`. */
  ref?: Ref<MapSurfaceHandle>;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/**
 * One designed marker. A custom marker view is captured as a bitmap by the native map; it keeps
 * being re-captured for a moment after it mounts (fonts, layout) and then stops, which is what
 * keeps a map of many markers smooth. A changed look (selection) remounts it through its key.
 */
const MarkerView = memo(function MarkerView({
  marker,
  onPress,
}: {
  marker: MapMarkerSpec;
  onPress?: (marker: MapMarkerSpec) => void;
}) {
  const [tracking, setTracking] = useState(true);
  useEffect(() => {
    const timer = setTimeout(() => setTracking(false), markerSettleMs);
    return () => clearTimeout(timer);
  }, []);
  return (
    <Marker
      coordinate={{ latitude: marker.latitude, longitude: marker.longitude }}
      tracksViewChanges={tracking}
      anchor={{ x: 0.5, y: 0.5 }}
      onPress={onPress ? () => onPress(marker) : undefined}
    >
      {marker.kind === 'cluster' ? (
        <ClusterMarker testID={`map-cluster-${marker.id}`} count={marker.count} />
      ) : (
        <MapMarker
          testID={`map-marker-${marker.id}`}
          category={marker.category}
          selected={marker.selected}
        />
      )}
    </Marker>
  );
});

/**
 * The one place the app renders a native map (`react-native-maps`, Google provider where it is
 * linked). Screens use this wrapper and tests mock it, so no screen depends on native map views.
 * The place preview is a static, labelled image-like surface; the visit map uses it interactively
 * with designed place and cluster markers.
 */
export function MapSurface({
  latitude,
  longitude,
  points = [],
  markers = [],
  interactive = false,
  delta = placePreviewDelta,
  initialRegion,
  onRegionChange,
  onPointPress,
  onMarkerPress,
  accessibilityLabel,
  ratio,
  fill = false,
  ref,
  testID,
  style,
}: MapSurfaceProps) {
  const { colors, radii, aspectRatios } = useTheme();
  const mapRef = useRef<MapView>(null);

  useImperativeHandle(
    ref,
    () => ({
      animateToRegion: (region, durationMs) => mapRef.current?.animateToRegion(region, durationMs),
    }),
    [],
  );

  return (
    <View
      testID={testID}
      pointerEvents={interactive ? 'auto' : 'none'}
      accessible={!interactive}
      accessibilityRole={interactive ? undefined : 'image'}
      accessibilityLabel={interactive ? undefined : accessibilityLabel}
      style={[
        fill
          ? { flex: 1, overflow: 'hidden', backgroundColor: colors.sunken }
          : {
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
        ref={mapRef}
        provider={mapProvider()}
        style={{ flex: 1 }}
        initialRegion={
          initialRegion ?? { latitude, longitude, latitudeDelta: delta, longitudeDelta: delta }
        }
        onRegionChangeComplete={onRegionChange}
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
        {markers.map((marker) => (
          <MarkerView
            key={`${marker.id}${marker.kind === 'point' && marker.selected ? ':selected' : ''}`}
            marker={marker}
            onPress={onMarkerPress}
          />
        ))}
      </MapView>
    </View>
  );
}
