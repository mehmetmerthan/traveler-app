// Primitives
export { Text } from './text';
export type { TextProps } from './text';
export { Icon } from './icon';
export type { IconProps, IconSize } from './icon';
export { Touchable } from './touchable';
export type { TouchableFeedback, TouchableProps } from './touchable';
export { Surface } from './surface';
export type { SurfaceProps, SurfaceTone } from './surface';
export { Divider } from './divider';
export type { DividerProps } from './divider';
export { Spacer } from './spacer';
export type { SpacerProps } from './spacer';
export { Screen } from './screen';
export type { ScreenEdge, ScreenProps } from './screen';

// Inputs
export { Button } from './button';
export type { ButtonProps, ButtonSize, ButtonVariant } from './button';
export { IconButton } from './icon-button';
export type { IconButtonProps, IconButtonVariant } from './icon-button';
export { TextField } from './text-field';
export type { TextFieldProps } from './text-field';
export { FormField } from './form-field';
export type { FormFieldProps } from './form-field';
export { TextArea } from './text-area';
export type { TextAreaProps } from './text-area';
export { SearchField } from './search-field';
export type { SearchFieldProps } from './search-field';
export { Switch } from './switch';
export type { SwitchProps } from './switch';
export { SegmentedControl } from './segmented-control';
export type { SegmentOption, SegmentedControlProps } from './segmented-control';
export { Chip } from './chip';
export type { ChipProps } from './chip';
export { Checkbox, Radio } from './checkbox';
export type { CheckboxProps, RadioProps } from './checkbox';

// Display
export { Avatar } from './avatar';
export type { AvatarProps, AvatarSize } from './avatar';
export { getInitials, upperTr } from './initials';
export { CoverImage } from './cover-image';
export type { CoverImageProps } from './cover-image';
export { Card } from './card';
export type { CardProps } from './card';
export { ListItem } from './list-item';
export type { ListItemProps } from './list-item';
export { StatTile } from './stat-tile';
export type { StatTileProps } from './stat-tile';
export { IconList } from './icon-list';
export type { IconListProps } from './icon-list';
export { Tag } from './tag';
export type { TagProps, TagTone } from './tag';
export { ProgressBar } from './progress-bar';
export type { ProgressBarProps, ProgressTone } from './progress-bar';
export { CounterBadge } from './counter-badge';
export type { CounterBadgeProps } from './counter-badge';
export { RankMedal } from './rank-medal';
export type { RankMedalProps, RankMedalSize } from './rank-medal';
export { Tabs } from './tabs';
export type { TabItem, TabsProps } from './tabs';
export { TabBar } from './tab-bar';
export type { TabBarItem, TabBarProps } from './tab-bar';
export { ScreenHeader } from './screen-header';
export type { ScreenHeaderProps } from './screen-header';

// Feedback
export { Skeleton, SkeletonGroup } from './skeleton';
export type { SkeletonGroupProps, SkeletonProps, SkeletonShape } from './skeleton';
export { EmptyState } from './empty-state';
export type { EmptyStateProps, StateAction, StateTone } from './empty-state';
export { ErrorState } from './error-state';
export type { ErrorStateProps } from './error-state';
export { PermissionPrompt } from './permission-prompt';
export type { PermissionPromptProps } from './permission-prompt';
export { Notice } from './notice';
export type { NoticeAction, NoticeProps, NoticeTone } from './notice';
export { OfflineBanner } from './offline-banner';
export type { OfflineBannerProps } from './offline-banner';
export { OverlayToast, ToastProvider, useToast } from './toast';
export type { ToastApi, ToastOptions, ToastTone } from './toast';
export { Dialog } from './dialog';
export type { DialogProps } from './dialog';
export { BottomSheet } from './bottom-sheet';
export type { BottomSheetProps } from './bottom-sheet';
export { ActionSheet } from './action-sheet';
export type { ActionSheetAction, ActionSheetProps } from './action-sheet';
export { ThemedRefreshControl } from './refresh-control';
export type { ThemedRefreshControlProps } from './refresh-control';

// Hooks
export { useReduceMotion, useReduceMotionState } from './use-reduce-motion';
export { useInsets } from './use-insets';
export { CelebrationProvider, useCelebration } from './celebration';
export type { CelebrationApi, CelebrationOptions } from './celebration';
export { Confetti } from './confetti';
export type { ConfettiProps } from './confetti';

// Badge artwork (P5-07)
export { BadgeArt } from './badge-art/badge-art';
export type { BadgeArtProps } from './badge-art/badge-art';
export { describeBadgeArt } from './badge-art/badge-art-model';
export type { BadgeArtSize, BadgeArtSpec, BadgeArtState } from './badge-art/badge-art-model';
export { hometownArtworkKey, resolveBadgeArt } from './badge-art/catalog';
