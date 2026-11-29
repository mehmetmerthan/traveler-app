import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { monthLabel } from '@/features/badges/badge-presentation';
import { useFormat } from '@/lib/format/use-format';
import { useCountdown } from '@/lib/use-countdown';
import {
  BadgeArt,
  Card,
  Icon,
  ProgressBar,
  Skeleton,
  SkeletonGroup,
  Tag,
  Text,
  useTheme,
} from '@/ui';

import { ruleIcon, splitSeconds, unitKey, type ChallengeCardItem } from './challenge-model';

export type ChallengeSectionKey = 'ACTIVE' | 'COMPLETED' | 'PAST';

/** Under this many seconds the time left is shown in stronger type (a presentation cue, not a rule). */
const urgentBelowSeconds = 3600;

/**
 * Time left of an active challenge. The server's `remainingSeconds` is the only source: this
 * counts it down on the screen and starts again from every new answer, so neither the device
 * clock nor any rule is involved (CHL-4).
 */
export function RemainingTime({ id, seconds }: { id: string; seconds: number }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const left = useCountdown(seconds);
  const parts = splitSeconds(left);
  const unit = (name: 'days' | 'hours' | 'minutes' | 'seconds', value: number) =>
    format.count(`challenges.time.${name}`, value);
  const time =
    left <= 0
      ? null
      : parts.days > 0
        ? `${unit('days', parts.days)} ${unit('hours', parts.hours)}`
        : parts.hours > 0
          ? `${unit('hours', parts.hours)} ${unit('minutes', parts.minutes)}`
          : parts.minutes > 0
            ? `${unit('minutes', parts.minutes)} ${unit('seconds', parts.seconds)}`
            : unit('seconds', parts.seconds);
  const urgent = left < urgentBelowSeconds;
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}>
      <Icon name="timer-sand" size="xs" color={urgent ? 'textPrimary' : 'textSecondary'} />
      <Text
        testID={`challenge-${id}-remaining`}
        variant={urgent ? 'label' : 'caption'}
        color={urgent ? 'textPrimary' : 'textSecondary'}
        style={{ flexShrink: 1 }}
      >
        {time === null ? t('challenges.endingNow') : t('challenges.remaining', { time })}
      </Text>
    </View>
  );
}

/**
 * One challenge (CHL-1 to CHL-9): rule glyph, title and description, the progress bar with
 * "x / y unit", the state line (time left, completed on, ended on) and the reward. The bar never
 * passes its end, and completed or ended states are said in words and glyphs, not only by color.
 */
export function ChallengeCard({
  item,
  section,
}: {
  item: ChallengeCardItem;
  section: ChallengeSectionKey;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, radii, sizes } = useTheme();
  const completed = section === 'COMPLETED';
  const past = section === 'PAST';
  const target = Math.max(item.target, 0);
  const current = Math.min(Math.max(item.current, 0), target);
  const unit = unitKey(item.unit);
  const progressLabel = `${format.number(current)} / ${
    unit ? format.count(unit, target) : format.number(target)
  }`;
  const period = monthLabel(item.periodMonth, format.lang);
  const id = item.id;

  return (
    <Card testID={`challenge-${id}`} padding="lg" style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', gap: spacing.md, alignItems: 'flex-start' }}>
        <View
          style={{
            width: sizes.avatarMd,
            height: sizes.avatarMd,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: completed
              ? colors.successSoft
              : past
                ? colors.sunken
                : colors.primarySoft,
          }}
        >
          <Icon
            name={completed ? 'check-bold' : ruleIcon(item.ruleType)}
            size="md"
            color={completed ? 'onSuccessSoft' : past ? 'textSecondary' : 'onPrimarySoft'}
          />
        </View>
        <View style={{ flex: 1, gap: spacing.xs }}>
          <Text variant="title3" accessibilityRole="header" testID={`challenge-${id}-title`}>
            {item.title}
          </Text>
          {period ? (
            <Text variant="caption" color="textSecondary">
              {period}
            </Text>
          ) : null}
          <Text variant="body" color="textSecondary">
            {item.description}
          </Text>
        </View>
      </View>

      <View style={{ gap: spacing.sm }}>
        <View
          style={{
            flexDirection: 'row',
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: spacing.md,
          }}
        >
          <Text variant="numeralSmall" testID={`challenge-${id}-progress-label`}>
            {progressLabel}
          </Text>
          {completed ? (
            <Tag
              testID={`challenge-${id}-completed`}
              tone="success"
              icon="check-circle-outline"
              label={t('challenges.completedTag')}
            />
          ) : null}
        </View>
        <ProgressBar
          testID={`challenge-${id}-progress`}
          value={current}
          max={target > 0 ? target : 1}
          tone={completed ? 'success' : past ? 'accent' : 'primary'}
          accessibilityLabel={item.title}
        />
        {completed ? (
          item.completedAt ? (
            <Text variant="caption" color="textSecondary" testID={`challenge-${id}-date`}>
              {t('challenges.completedOn', { date: format.date(item.completedAt) })}
            </Text>
          ) : null
        ) : past ? (
          <Text variant="caption" color="textSecondary" testID={`challenge-${id}-ended`}>
            {t('challenges.endedOn', { date: format.date(item.endsAt) })}
          </Text>
        ) : (
          <RemainingTime id={id} seconds={item.remainingSeconds} />
        )}
      </View>

      <View
        style={{
          flexDirection: 'row',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: spacing.md,
        }}
      >
        {item.rewardBadge ? (
          <View
            testID={`challenge-${id}-reward-badge`}
            style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}
          >
            <BadgeArt
              artworkKey={item.rewardBadge.artworkKey}
              group={item.rewardBadge.group}
              tier={item.rewardBadge.tier}
              state={completed ? 'earned' : 'locked'}
              size="sm"
              name={item.rewardBadge.name}
              decorative
            />
            <View style={{ flexShrink: 1 }}>
              <Text variant="caption" color="textSecondary">
                {t('challenges.rewardBadge')}
              </Text>
              <Text variant="label" numberOfLines={2}>
                {item.rewardBadge.name}
              </Text>
            </View>
          </View>
        ) : (
          <View style={{ flex: 1 }} />
        )}
        {item.rewardPoints > 0 ? (
          <Tag
            testID={`challenge-${id}-reward-points`}
            tone="accent"
            icon="star-four-points-outline"
            label={t('challenges.rewardPoints', { points: format.points(item.rewardPoints) })}
          />
        ) : null}
      </View>
    </Card>
  );
}

/** Placeholder cards shaped like the real ones while a section loads. */
export function ChallengeCardsSkeleton({
  label,
  count = 3,
  testID,
}: {
  label: string;
  count?: number;
  testID?: string;
}) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.md }}>
      {Array.from({ length: count }, (_, row) => (
        <Card key={row}>
          <View style={{ gap: spacing.md }}>
            <View style={{ flexDirection: 'row', gap: spacing.md, alignItems: 'center' }}>
              <Skeleton shape="circle" width={sizes.avatarMd} height={sizes.avatarMd} />
              <View style={{ flex: 1, gap: spacing.sm }}>
                <Skeleton shape="line" width="60%" />
                <Skeleton shape="line" width="90%" />
              </View>
            </View>
            <Skeleton shape="line" width="100%" />
            <Skeleton shape="line" width="40%" />
          </View>
        </Card>
      ))}
    </SkeletonGroup>
  );
}
