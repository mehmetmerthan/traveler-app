import { useState, type ReactNode } from 'react';
import {
  Pressable,
  type LayoutChangeEvent,
  type PressableProps,
  type StyleProp,
  type ViewStyle,
} from 'react-native';

import { useTheme } from '../theme/theme-provider';

export type TouchableFeedback = 'scale' | 'opacity' | 'none';

export type TouchableStyle =
  StyleProp<ViewStyle> | ((state: { pressed: boolean }) => StyleProp<ViewStyle>);

export type TouchableProps = Omit<PressableProps, 'style' | 'children'> & {
  /** Press feedback (DESIGN_SYSTEM section 7.3): scale for filled things, opacity for plain ones. */
  feedback?: TouchableFeedback;
  /** A function receives the pressed state, for variants that change color while pressed. */
  style?: TouchableStyle;
  children?: ReactNode;
};

type Slop = { horizontal: number; vertical: number };

/**
 * Pressable with token press feedback and a guaranteed 44 pt hit area: when the measured
 * size is smaller than `sizes.touchTarget`, the missing points are added as `hitSlop`.
 */
export function Touchable({
  feedback = 'opacity',
  style,
  onLayout,
  disabled,
  accessibilityState,
  children,
  ...rest
}: TouchableProps) {
  const { sizes, motion } = useTheme();
  const [slop, setSlop] = useState<Slop>({ horizontal: 0, vertical: 0 });

  const handleLayout = (event: LayoutChangeEvent) => {
    const { width, height } = event.nativeEvent.layout;
    const next: Slop = {
      horizontal: Math.max(0, Math.ceil((sizes.touchTarget - width) / 2)),
      vertical: Math.max(0, Math.ceil((sizes.touchTarget - height) / 2)),
    };
    setSlop((current) =>
      current.horizontal === next.horizontal && current.vertical === next.vertical ? current : next,
    );
    onLayout?.(event);
  };

  const hitSlop =
    slop.horizontal > 0 || slop.vertical > 0
      ? { left: slop.horizontal, right: slop.horizontal, top: slop.vertical, bottom: slop.vertical }
      : undefined;

  return (
    <Pressable
      accessible
      {...rest}
      disabled={disabled}
      accessibilityState={{ disabled: !!disabled, ...accessibilityState }}
      onLayout={handleLayout}
      hitSlop={hitSlop}
      style={({ pressed }) => [
        typeof style === 'function' ? style({ pressed }) : style,
        pressed && !disabled && feedback === 'scale'
          ? { transform: [{ scale: motion.press.scale }] }
          : null,
        pressed && !disabled && feedback === 'opacity' ? { opacity: motion.press.opacity } : null,
      ]}
    >
      {children}
    </Pressable>
  );
}
