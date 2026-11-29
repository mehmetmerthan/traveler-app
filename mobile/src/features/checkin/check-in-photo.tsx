import type { StyleProp, ViewStyle } from 'react-native';

import { useMediaSource } from '@/lib/api';
import { CoverImage } from '@/ui';

/** A photo of a check-in as the server returns it (`Photo`). */
export type CheckInPhotoData = {
  id: string;
  url: string;
  thumbnailUrl: string;
};

export type CheckInPhotoProps = {
  photo: CheckInPhotoData;
  /** Lists use the thumbnail; the detail uses the display version. */
  size?: 'thumbnail' | 'full';
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/**
 * One check-in photo at the 4:3 photo ratio (DESIGN_SYSTEM 8.4): the URL exactly as returned, plus
 * the access token for requests to the API. Decorative: the control around it carries the label.
 */
export function CheckInPhoto({ photo, size = 'thumbnail', testID, style }: CheckInPhotoProps) {
  const source = useMediaSource(size === 'full' ? photo.url : photo.thumbnailUrl);
  return (
    <CoverImage
      testID={testID}
      decorative
      ratio="photo"
      uri={source?.uri}
      headers={source?.headers}
      style={style}
    />
  );
}
