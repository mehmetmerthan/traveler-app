import { PlaceholderScreen } from '@/features/shell/placeholder-screen';

export { CheckInDetailScreen } from './check-in-detail-screen';
export { CheckInEditScreen } from './check-in-edit-screen';
export { ComposeScreen } from './compose-screen';
export { NearbyScreen } from './nearby-screen';
export { PhotoViewerScreen } from './photo-viewer-screen';
export { CheckInResultScreen } from './result-screen';

/** Likers arrive with the likes feature (Phase 4); the route exists so the map stays complete. */
export function LikersScreen() {
  return <PlaceholderScreen id="likers" icon="heart-outline" />;
}
