import type { ReactElement, ReactNode, Ref } from 'react';
import {
  KeyboardAvoidingView,
  ScrollView,
  View,
  type RefreshControlProps,
  type ScrollViewInstance,
} from 'react-native';

import type { ColorToken } from '../theme/colors';
import { useTheme } from '../theme/theme-provider';
import { useInsets } from './use-insets';

export type ScreenEdge = 'top' | 'bottom';

export type ScreenProps = {
  children?: ReactNode;
  /** Wrap content in a ScrollView. Screens whose root is a list pass `scroll={false}`. */
  scroll?: boolean;
  /** Safe-area edges to pad. Screens under a native header or above a tab bar drop an edge. */
  edges?: readonly ScreenEdge[];
  /** Horizontal `screenPadding` and a centered `contentMaxWidth` column. */
  padded?: boolean;
  background?: Extract<ColorToken, 'canvas' | 'surface'>;
  /** Lift content above the keyboard (forms). */
  keyboardAvoiding?: boolean;
  refreshControl?: ReactElement<RefreshControlProps>;
  /** The scroll view, for screens that scroll to something (only with `scroll`). */
  scrollRef?: Ref<ScrollViewInstance>;
  testID?: string;
};

/** Screen container: safe area, background token, optional scrolling and keyboard handling. */
export function Screen({
  children,
  scroll = true,
  edges = ['top', 'bottom'],
  padded = true,
  background = 'canvas',
  keyboardAvoiding = false,
  refreshControl,
  scrollRef,
  testID,
}: ScreenProps) {
  const { colors, sizes, spacing } = useTheme();
  const insets = useInsets();
  const column = padded
    ? {
        width: '100%' as const,
        maxWidth: sizes.contentMaxWidth,
        alignSelf: 'center' as const,
        paddingHorizontal: sizes.screenPadding,
      }
    : { width: '100%' as const };
  const paddingTop = edges.includes('top') ? insets.top : 0;
  const paddingBottom = edges.includes('bottom') ? insets.bottom : 0;

  const body = scroll ? (
    <ScrollView
      ref={scrollRef}
      testID={testID ? `${testID}-scroll` : undefined}
      refreshControl={refreshControl}
      keyboardShouldPersistTaps="handled"
      keyboardDismissMode="on-drag"
      contentContainerStyle={{
        flexGrow: 1,
        paddingTop,
        paddingBottom: paddingBottom + spacing.xl,
      }}
    >
      <View style={column}>{children}</View>
    </ScrollView>
  ) : (
    <View style={{ flex: 1, paddingTop, paddingBottom }}>
      <View style={[column, { flex: 1 }]}>{children}</View>
    </View>
  );

  return (
    <View testID={testID} style={{ flex: 1, backgroundColor: colors[background] }}>
      {keyboardAvoiding ? (
        <KeyboardAvoidingView
          style={{ flex: 1 }}
          behavior={process.env.EXPO_OS === 'ios' ? 'padding' : undefined}
        >
          {body}
        </KeyboardAvoidingView>
      ) : (
        body
      )}
    </View>
  );
}
