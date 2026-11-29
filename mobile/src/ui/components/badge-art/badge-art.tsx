import { memo, type ReactNode } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';
import Svg, { Circle, G, Path, Rect, Text as SvgText } from 'react-native-svg';

import type { ColorToken } from '../../theme/colors';
import { useTheme } from '../../theme/theme-provider';
import { fontFamilies } from '../../theme/typography';
import {
  describeBadgeArt,
  type BadgeArtSize,
  type BadgeArtSpec,
  type BadgeArtState,
} from './badge-art-model';
import type { BadgeArtGroup } from './catalog';
import { circle, poly, rect, regularPolygon, scallop, sparkle, star } from './geometry';
import { laurel, type GlyphPart } from './glyphs';

export type BadgeArtProps = {
  /** `BadgeSummary.artworkKey` (or `Province.artworkKey` for a hometown badge). */
  artworkKey: string | null | undefined;
  /** `BadgeSummary.group`; decides the frame of a key the app does not know. */
  group?: string | null;
  /** `BadgeSummary.tier`; `SPECIAL` gets the accent ring and the sparkle. */
  tier?: string | null;
  state?: BadgeArtState;
  /** Progress from 0 to 1, drawn as a ring when `state` is `inProgress`. */
  progress?: number;
  size?: BadgeArtSize;
  /** The badge name, read by screen readers together with the state. */
  name?: string;
  /** Short month label ("Nov 2026") printed on a monthly winner medal from size `md` up. */
  monthLabel?: string;
  /** Hides the art from assistive technology when the parent already describes the badge. */
  decorative?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

type Colors = Record<ColorToken, string>;

/** Colors of one render, resolved from the state (DESIGN_SYSTEM 11.3). */
type Palette = {
  ring: string;
  face: string;
  ink: string;
  accent: string;
  light: string;
  /** When set, glyphs are drawn as outlines in this color only. */
  outline: string | null;
  dashed: boolean;
};

function paletteFor(colors: Colors, spec: BadgeArtSpec): Palette {
  if (spec.state === 'locked') {
    return {
      ring: colors.lockedIcon,
      face: colors.lockedBg,
      ink: colors.lockedIcon,
      accent: colors.lockedIcon,
      light: colors.lockedBg,
      outline: colors.lockedIcon,
      dashed: true,
    };
  }
  if (spec.state === 'inProgress') {
    return {
      ring: colors.borderStrong,
      face: colors.sunken,
      ink: colors.primary,
      accent: colors.accent,
      light: colors.surface,
      outline: colors.primary,
      dashed: false,
    };
  }
  return {
    ring: spec.special ? colors.accent : colors.primary,
    face: spec.special ? colors.accentSoft : colors.primarySoft,
    ink: colors.primary,
    accent: colors.accent,
    light: colors.surface,
    outline: null,
    dashed: false,
  };
}

const sizeKeys = { sm: 'avatarMd', md: 'avatarLg', lg: 'avatarXl' } as const;
/** The celebration size is twice the detail size. */
const celebrationFactor = 2;

// Geometry of the 100 by 100 frame box and of the 48 by 48 glyph box (art units, not points).
const boxCenter = 50;
const glyphBox = 48;
const lineWidth = 2.6;
const outlineWidth = 1.8;
const partStroke = 1.2;
const frameStroke = 3;
const frameStrokeHollow = 4;
const innerFace = 0.8;
const progressInset = 0.8;
const progressRingRadius = 47;
const progressRingWidth = 5;
const dashLocked = '7 5';
const dashTrack = '1 6';
const monogramSize = 32;
const plateSize = 14;
const numeralSize = 30;
const monthSize = 10;

type FrameSpec = {
  outer: string;
  /** Scale of the inner face (the outer shape scaled about the center). */
  inner: number;
  glyphScale: number;
};

const frames: Record<BadgeArtGroup, FrameSpec> = {
  LANDMARK: { outer: scallop(boxCenter, boxCenter, 41, 18, 5), inner: 0, glyphScale: 1.15 },
  CITY: { outer: star(boxCenter, boxCenter, 47, 38, 8), inner: innerFace, glyphScale: 0.95 },
  ACHIEVEMENT: {
    outer: regularPolygon(boxCenter, boxCenter, 46, 6),
    inner: 0.84,
    glyphScale: 1,
  },
  MONTHLY: { outer: '', inner: 0, glyphScale: 1 },
};

const scaleAbout = (scale: number): string =>
  `translate(${boxCenter - boxCenter * scale} ${boxCenter - boxCenter * scale}) scale(${scale})`;

const glyphTransform = (scale: number, offsetX = 0, offsetY = 0): string => {
  const origin = boxCenter - (glyphBox / 2) * scale;
  return `translate(${origin + offsetX} ${origin + offsetY}) scale(${scale})`;
};

/** One glyph part: tile colors with an ink outline when earned, a single outline otherwise. */
function GlyphPartShape({ part, palette }: { part: GlyphPart; palette: Palette }) {
  const isLine = part.role.startsWith('line');
  if (palette.outline) {
    return (
      <Path
        d={part.d}
        fill="none"
        stroke={palette.outline}
        strokeWidth={isLine ? lineWidth : outlineWidth}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    );
  }
  if (isLine) {
    const stroke =
      part.role === 'lineAccent'
        ? palette.accent
        : part.role === 'lineLight'
          ? palette.light
          : palette.ink;
    return (
      <Path
        d={part.d}
        fill="none"
        stroke={stroke}
        strokeWidth={lineWidth}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    );
  }
  const fill =
    part.role === 'accent' ? palette.accent : part.role === 'light' ? palette.light : palette.ink;
  return (
    <Path
      d={part.d}
      fill={fill}
      stroke={palette.ink}
      strokeWidth={partStroke}
      strokeLinejoin="round"
    />
  );
}

function Glyph({
  parts,
  palette,
  transform,
}: {
  parts: readonly GlyphPart[];
  palette: Palette;
  transform: string;
}) {
  return (
    <G transform={transform}>
      {parts.map((part, index) => (
        <GlyphPartShape key={index} part={part} palette={palette} />
      ))}
    </G>
  );
}

/** The mark of a SPECIAL badge: a four-pointed sparkle on the upper right edge. */
function SpecialMark({ palette, colors }: { palette: Palette; colors: Colors }) {
  return (
    <Path
      d={sparkle(82, 18, 12)}
      fill={palette.outline ? 'none' : colors.accent}
      stroke={palette.outline ?? colors.surface}
      strokeWidth={palette.outline ? outlineWidth : frameStroke}
      strokeLinejoin="round"
    />
  );
}

/** The lock mark of a locked badge: a disc with a padlock, lower right. */
function LockMark({ colors }: { colors: Colors }) {
  return (
    <G>
      <Circle
        cx={78}
        cy={78}
        r={15}
        fill={colors.lockedIcon}
        stroke={colors.surface}
        strokeWidth={frameStroke}
      />
      <Path d={rect(71, 78, 14, 10)} fill={colors.surface} />
      <Path
        d="M74 78v-4a4 4 0 0 1 8 0v4"
        fill="none"
        stroke={colors.surface}
        strokeWidth={frameStroke}
        strokeLinecap="round"
      />
    </G>
  );
}

function ProgressRing({ progress, colors }: { progress: number; colors: Colors }) {
  const length = 2 * Math.PI * progressRingRadius;
  return (
    <G>
      <Circle
        cx={boxCenter}
        cy={boxCenter}
        r={progressRingRadius}
        fill="none"
        stroke={colors.borderStrong}
        strokeWidth={progressRingWidth / 2}
        strokeDasharray={dashTrack}
        strokeLinecap="round"
      />
      {progress > 0 ? (
        <Circle
          cx={boxCenter}
          cy={boxCenter}
          r={progressRingRadius}
          fill="none"
          stroke={colors.accent}
          strokeWidth={progressRingWidth}
          strokeDasharray={`${length * progress} ${length}`}
          strokeLinecap="round"
          rotation={-90}
          originX={boxCenter}
          originY={boxCenter}
        />
      ) : null}
    </G>
  );
}

/** Frame and glyph of a collection, city or achievement badge (and the fallbacks). */
function GroupMedal({
  group,
  parts,
  palette,
}: {
  group: Exclude<BadgeArtGroup, 'MONTHLY'>;
  parts: readonly GlyphPart[];
  palette: Palette;
}) {
  const frame = frames[group];
  const hollow = palette.outline !== null;
  const strokeWidth = hollow ? frameStrokeHollow : frameStroke;
  return (
    <G>
      <Path
        d={frame.outer}
        fill={hollow ? palette.face : palette.ring}
        stroke={palette.ring}
        strokeWidth={strokeWidth}
        strokeLinejoin="round"
        strokeDasharray={palette.dashed ? dashLocked : undefined}
      />
      {hollow ? null : group === 'LANDMARK' ? (
        <G>
          <Circle cx={boxCenter} cy={boxCenter} r={36} fill={palette.face} />
          <Circle
            cx={boxCenter}
            cy={boxCenter}
            r={32.5}
            fill="none"
            stroke={palette.ring}
            strokeWidth={partStroke}
          />
        </G>
      ) : (
        <G transform={scaleAbout(frame.inner)}>
          <Path d={frame.outer} fill={palette.face} strokeLinejoin="round" />
        </G>
      )}
      <Glyph parts={parts} palette={palette} transform={glyphTransform(frame.glyphScale)} />
    </G>
  );
}

/** Hometown badge: a mihrab-arch plate with the province monogram, an ornament and the plate code. */
function HometownMedal({
  code,
  province,
  palette,
  colors,
}: {
  code: string;
  province: string | null;
  palette: Palette;
  colors: Colors;
}) {
  const hollow = palette.outline !== null;
  const outerArch = 'M12 94V46C12 30 30 20 50 4C70 20 88 30 88 46V94z';
  const innerArch = 'M18 88V46C18 33 33 24 50 12C67 24 82 33 82 46V88z';
  const ornament = Number.parseInt(code, 10) % 4;
  const letter = province ? province.charAt(0) : '';
  const ink = palette.outline ?? palette.ink;
  const bandFill = hollow ? palette.ring : palette.ink;
  return (
    <G>
      <Path
        d={outerArch}
        fill={hollow ? palette.face : palette.ring}
        stroke={palette.ring}
        strokeWidth={hollow ? frameStrokeHollow : frameStroke}
        strokeLinejoin="round"
        strokeDasharray={palette.dashed ? dashLocked : undefined}
      />
      {hollow ? null : <Path d={innerArch} fill={palette.face} />}
      {ornament === 0 ? (
        <Path
          d={poly([
            [50, 22],
            [56, 29],
            [50, 36],
            [44, 29],
          ])}
          fill={hollow ? 'none' : palette.accent}
          stroke={ink}
          strokeWidth={partStroke}
          strokeLinejoin="round"
        />
      ) : null}
      {ornament === 1 ? (
        <G fill={hollow ? 'none' : palette.accent} stroke={ink} strokeWidth={partStroke}>
          <Circle cx={42} cy={29} r={3} />
          <Circle cx={50} cy={29} r={3} />
          <Circle cx={58} cy={29} r={3} />
        </G>
      ) : null}
      {ornament === 2 ? (
        <Path
          d={star(50, 29, 8, 4, 8)}
          fill={hollow ? 'none' : palette.accent}
          stroke={ink}
          strokeWidth={partStroke}
          strokeLinejoin="round"
        />
      ) : null}
      {ornament === 3 ? (
        <Path
          d="M50 37V29M50 29Q43 27 44 21Q48 23 50 29Q52 23 56 21Q57 27 50 29z"
          fill={hollow ? 'none' : palette.accent}
          stroke={ink}
          strokeWidth={partStroke}
          strokeLinejoin="round"
        />
      ) : null}
      {letter ? (
        <SvgText
          x={boxCenter}
          y={67}
          fontSize={monogramSize}
          fontFamily={fontFamilies.displayBold}
          fill={ink}
          textAnchor="middle"
        >
          {letter}
        </SvgText>
      ) : (
        <Path d={circle(50, 55, 7)} fill="none" stroke={ink} strokeWidth={lineWidth} />
      )}
      <Rect x={18} y={70} width={64} height={18} fill={bandFill} />
      <SvgText
        x={boxCenter}
        y={83.5}
        fontSize={plateSize}
        fontFamily={fontFamilies.displayBold}
        fill={hollow ? colors.surface : colors.textInverse}
        textAnchor="middle"
      >
        {code}
      </SvgText>
    </G>
  );
}

/** Monthly winner medal: gold, silver or bronze disc with an ink ring, laurel, rank and ribbons. */
function MonthlyMedal({
  rank,
  palette,
  colors,
  monthLabel,
  showLabel,
}: {
  rank: 1 | 2 | 3 | null;
  palette: Palette;
  colors: Colors;
  monthLabel?: string;
  showLabel: boolean;
}) {
  const hollow = palette.outline !== null;
  const disc = hollow
    ? palette.face
    : rank === 1
      ? colors.gold
      : rank === 2
        ? colors.silver
        : rank === 3
          ? colors.bronze
          : palette.face;
  const ring = hollow ? palette.ring : colors.onRank;
  const ribbon = hollow ? 'none' : palette.accent;
  const ribbonStroke = hollow ? palette.ring : colors.onRank;
  const tail = (mirror: boolean) =>
    poly(
      (
        [
          [28, 62],
          [46, 70],
          [36, 96],
          [28, 86],
          [18, 92],
        ] as const
      ).map(([x, y]) => [mirror ? 100 - x : x, y] as const),
    );
  return (
    <G>
      <Path
        d={tail(false)}
        fill={ribbon}
        stroke={ribbonStroke}
        strokeWidth={partStroke * 2}
        strokeLinejoin="round"
        strokeDasharray={palette.dashed ? dashLocked : undefined}
      />
      <Path
        d={tail(true)}
        fill={ribbon}
        stroke={ribbonStroke}
        strokeWidth={partStroke * 2}
        strokeLinejoin="round"
        strokeDasharray={palette.dashed ? dashLocked : undefined}
      />
      <Circle
        cx={boxCenter}
        cy={40}
        r={34}
        fill={disc}
        stroke={ring}
        strokeWidth={frameStrokeHollow}
        strokeDasharray={palette.dashed ? dashLocked : undefined}
      />
      <Circle cx={boxCenter} cy={40} r={28} fill="none" stroke={ring} strokeWidth={partStroke} />
      <Glyph
        parts={laurel}
        palette={{ ...palette, ink: hollow ? palette.ink : colors.onRank, light: disc }}
        transform={glyphTransform(1, 0, -10)}
      />
      {rank ? (
        <SvgText
          x={boxCenter}
          y={51}
          fontSize={numeralSize}
          fontFamily={fontFamilies.displayBold}
          fill={hollow ? palette.ring : colors.onRank}
          textAnchor="middle"
        >
          {String(rank)}
        </SvgText>
      ) : (
        <Path
          d={star(boxCenter, 40, 13, 6, 5)}
          fill={hollow ? 'none' : palette.accent}
          stroke={ring}
          strokeWidth={partStroke}
        />
      )}
      {showLabel && monthLabel ? (
        <G>
          <Rect
            x={20}
            y={72}
            width={60}
            height={16}
            fill={hollow ? palette.face : colors.surface}
            stroke={ring}
            strokeWidth={partStroke}
          />
          <SvgText
            x={boxCenter}
            y={83.5}
            fontSize={monthSize}
            fontFamily={fontFamilies.bodyBold}
            fill={hollow ? palette.ring : colors.onRank}
            textAnchor="middle"
          >
            {monthLabel}
          </SvgText>
        </G>
      ) : null}
    </G>
  );
}

function Art({
  spec,
  colors,
  monthLabel,
  showLabel,
}: {
  spec: BadgeArtSpec;
  colors: Colors;
  monthLabel?: string;
  showLabel: boolean;
}) {
  const palette = paletteFor(colors, spec);
  const resolved = spec.resolved;
  let body: ReactNode;
  if (resolved.kind === 'hometown') {
    body = (
      <HometownMedal
        code={resolved.code}
        province={resolved.province}
        palette={palette}
        colors={colors}
      />
    );
  } else if (resolved.kind === 'monthly') {
    body = (
      <MonthlyMedal
        rank={resolved.rank}
        palette={palette}
        colors={colors}
        monthLabel={monthLabel}
        showLabel={showLabel}
      />
    );
  } else if (resolved.group === 'MONTHLY') {
    body = (
      <MonthlyMedal
        rank={null}
        palette={{ ...palette, face: spec.state === 'earned' ? colors.primarySoft : palette.face }}
        colors={colors}
        monthLabel={monthLabel}
        showLabel={showLabel}
      />
    );
  } else {
    body = <GroupMedal group={resolved.group} parts={resolved.parts} palette={palette} />;
  }
  return (
    <G>
      <G transform={spec.showsProgressRing ? scaleAbout(progressInset) : undefined}>{body}</G>
      {spec.showsProgressRing ? <ProgressRing progress={spec.progress} colors={colors} /> : null}
      {spec.special ? <SpecialMark palette={palette} colors={colors} /> : null}
      {spec.showsLock ? <LockMark colors={colors} /> : null}
    </G>
  );
}

/**
 * The artwork of any badge (DESIGN_SYSTEM section 11), drawn as vector art from its artwork key,
 * group and tier. Earned badges are full color; locked ones are a hollow dashed outline with a
 * padlock; in-progress ones are a solid outline inside a progress ring. State is carried by
 * shape and pattern as well as color.
 */
function BadgeArtBase({
  artworkKey,
  group,
  tier,
  state = 'earned',
  progress,
  size = 'md',
  name,
  monthLabel,
  decorative = false,
  testID,
  style,
}: BadgeArtProps) {
  const { t } = useTranslation();
  const { colors, sizes } = useTheme();
  const spec = describeBadgeArt({ artworkKey, group, tier, state, progress });
  const side = size === 'xl' ? sizes.avatarXl * celebrationFactor : sizes[sizeKeys[size]];

  const resolved = spec.resolved;
  const subject =
    name ??
    (resolved.kind === 'hometown'
      ? resolved.province
        ? t('badgeArt.hometown', { province: resolved.province })
        : t('badgeArt.hometownUnknown')
      : t(`badgeArt.group.${resolved.group}`));
  const label =
    state === 'locked'
      ? t('badgeArt.locked', { name: subject })
      : state === 'inProgress'
        ? t('badgeArt.inProgress', { name: subject, percent: Math.round(spec.progress * 100) })
        : t('badgeArt.earned', { name: subject });

  return (
    <View
      testID={testID ?? `badge-art-${resolved.id}`}
      accessible={!decorative}
      accessibilityRole={decorative ? undefined : 'image'}
      accessibilityLabel={decorative ? undefined : label}
      accessibilityValue={
        !decorative && state === 'inProgress'
          ? { min: 0, max: 100, now: Math.round(spec.progress * 100) }
          : undefined
      }
      importantForAccessibility={decorative ? 'no-hide-descendants' : 'yes'}
      accessibilityElementsHidden={decorative}
      style={[{ width: side, height: side }, style]}
    >
      <Svg width={side} height={side} viewBox="0 0 100 100" accessible={false}>
        <Art
          spec={spec}
          colors={colors}
          monthLabel={monthLabel}
          showLabel={size !== 'sm' && state !== 'locked'}
        />
      </Svg>
    </View>
  );
}

export const BadgeArt = memo(BadgeArtBase);
