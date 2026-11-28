import { useMediaSource } from '@/lib/api';
import { Avatar, CoverImage, type AvatarProps, type CoverImageProps } from '@/ui';

/** A server photo as the profile shows it. `null` shows the fallback (initials, placeholder). */
export type ProfilePhoto = { url: string } | null | undefined;

/** Avatar for a server photo: the URL as returned, plus the token for requests to the API. */
export function ProfileAvatar({
  photo,
  ...rest
}: Omit<AvatarProps, 'uri' | 'headers'> & { photo: ProfilePhoto }) {
  const source = useMediaSource(photo?.url);
  return <Avatar {...rest} uri={source?.uri} headers={source?.headers} />;
}

/** Cover image for a server photo, same rules as `ProfileAvatar`. */
export function ProfileCover({
  photo,
  ...rest
}: Omit<CoverImageProps, 'uri' | 'headers'> & { photo: ProfilePhoto }) {
  const source = useMediaSource(photo?.url);
  return <CoverImage {...rest} uri={source?.uri} headers={source?.headers} />;
}
