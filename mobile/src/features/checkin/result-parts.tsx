import { useEffect, useRef, type ComponentRef } from 'react';
import { useTranslation } from 'react-i18next';
import { AccessibilityInfo, findNodeHandle, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring } from 'react-native-reanimated';

import { useFormat } from '@/lib/format/use-format';
import {
  BadgeArt,
  Button,
  Card,
  Icon,
  ListItem,
  ProgressBar,
  Tag,
  Text,
  useReduceMotionState,
  useTheme,
} from '@/ui';

import type { CheckInResultData } from './compose-store';
import { useCountUp } from './use-count-up';

function SectionTitle({ children }: { children: string }) {
  return (
    <Text variant="title3" accessibilityRole="header">
      {children}
    </Text>
  );
}

/** The total, counting up to the server's number (no count-up for a replay or under reduce motion). */
function PointsTotal({ total, animate }: { total: number; animate: boolean }) {
  const format = useFormat();
  const { motion } = useTheme();
  const reduceMotion = useReduceMotionState();
  const run = animate ? (reduceMotion === null ? null : !reduceMotion) : false;
  const shown = useCountUp(total, run);
  const pop = useSharedValue(1);

  useEffect(() => {
    if (run !== true) return;
    pop.set(0.85);
    pop.set(withSpring(1, motion.springs.bouncy));
  }, [run, pop, motion.springs.bouncy]);

  const popStyle = useAnimatedStyle(() => ({ transform: [{ scale: pop.get() }] }));

  return (
    <Animated.View style={popStyle}>
      <Text
        variant="numeral"
        color="accent"
        testID="result-points-total"
        accessibilityLabel={format.count('checkin.result.points.count', total)}
        // Hidden only while the reduce-motion setting is unknown, so nothing flashes.
        style={{ opacity: run === null ? 0 : 1 }}
      >
        {format.points(shown)}
      </Text>
    </Animated.View>
  );
}

/** Every line and the total exactly as the server returned them (a replay returns the same). */
export function Points({ result }: { result: CheckInResultData }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const { lines, total } = result.points;
  if (lines.length === 0 && total <= 0) return null;

  return (
    <View testID="result-points" style={{ gap: spacing.md }}>
      <SectionTitle>{t('checkin.result.points.title')}</SectionTitle>
      <Card>
        <View style={{ gap: spacing.md }}>
          {lines.map((line, index) => (
            <View
              key={`${line.reason}-${index}`}
              style={{ flexDirection: 'row', justifyContent: 'space-between', gap: spacing.md }}
            >
              <Text variant="body" style={{ flex: 1 }}>
                {t(`checkin.result.lines.${line.reason}`, {
                  defaultValue: t('checkin.result.lines.fallback'),
                })}
              </Text>
              <Text variant="numeralSmall">+{format.points(line.amount)}</Text>
            </View>
          ))}
          <View
            style={{
              flexDirection: 'row',
              justifyContent: 'space-between',
              alignItems: 'baseline',
            }}
          >
            <Text variant="bodyStrong">{t('checkin.result.points.total')}</Text>
            <PointsTotal total={total} animate={!result.isReplay} />
          </View>
        </View>
      </Card>
    </View>
  );
}

/** A friendly note for a check-in that was saved without points: no numbers, no blame, no confetti. */
export function NotEligible({ reason }: { reason: string | null | undefined }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <Card testID="result-not-eligible">
      <View style={{ gap: spacing.sm }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
          <Icon name="information-outline" color="info" />
          <Text variant="bodyStrong" accessibilityRole="header" style={{ flex: 1 }}>
            {t('checkin.result.notEligible')}
          </Text>
        </View>
        <Text variant="body" color="textSecondary">
          {t(`checkin.result.reason.${reason ?? 'fallback'}`, {
            defaultValue: t('checkin.result.reason.fallback'),
          })}
        </Text>
      </View>
    </Card>
  );
}

type RewardsProps = {
  result: CheckInResultData;
  /** True when a celebration just finished: assistive technology focus moves to the first section. */
  moveFocus: boolean;
  onOpenBadge: (badgeId: string) => void;
  onOpenChallenges: () => void;
};

/**
 * New badges, completed challenges and the progress of the others. Shown after the celebrations
 * (or at once when there were none, as in a replay). Rows open the badge or the challenges.
 */
export function Rewards({ result, moveFocus, onOpenBadge, onOpenChallenges }: RewardsProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const firstSection = useRef<ComponentRef<typeof View>>(null);
  const progress = result.challengeProgress;
  const first =
    result.newBadges.length > 0
      ? 'badges'
      : result.completedChallenges.length > 0
        ? 'completed'
        : 'progress';

  useEffect(() => {
    if (!moveFocus) return;
    try {
      const node = firstSection.current ? findNodeHandle(firstSection.current) : null;
      if (node) AccessibilityInfo.setAccessibilityFocus(node);
    } catch {
      // Focus is a convenience; a platform that cannot do it keeps its current focus.
    }
  }, [moveFocus]);

  return (
    <>
      {result.newBadges.length > 0 ? (
        <View
          ref={first === 'badges' ? firstSection : undefined}
          testID="result-badges"
          style={{ gap: spacing.md }}
        >
          <SectionTitle>{t('checkin.result.badges.title')}</SectionTitle>
          {result.newBadges.map((badge) => (
            <Card key={badge.id} padding="none">
              <ListItem
                testID={`result-badge-${badge.id}`}
                title={badge.name}
                subtitle={badge.description}
                leading={
                  <BadgeArt
                    artworkKey={badge.artworkKey}
                    group={badge.group}
                    tier={badge.tier}
                    size="sm"
                    decorative
                  />
                }
                trailing={
                  badge.rewardPoints > 0 ? (
                    <Tag
                      tone="accent"
                      label={t('checkin.result.badges.reward', {
                        points: format.points(badge.rewardPoints),
                      })}
                    />
                  ) : undefined
                }
                onPress={() => onOpenBadge(badge.id)}
                accessibilityHint={t('checkin.result.badges.openHint')}
              />
            </Card>
          ))}
        </View>
      ) : null}

      {result.completedChallenges.length > 0 ? (
        <View
          ref={first === 'completed' ? firstSection : undefined}
          testID="result-completed"
          style={{ gap: spacing.md }}
        >
          <SectionTitle>{t('checkin.result.completed.title')}</SectionTitle>
          {result.completedChallenges.map((challenge) => (
            <Card key={challenge.id} padding="none">
              <ListItem
                testID={`result-challenge-${challenge.id}`}
                title={challenge.title}
                subtitle={challenge.description}
                icon="trophy-outline"
                trailing={
                  <Tag
                    tone="success"
                    label={t('checkin.result.badges.reward', {
                      points: format.points(challenge.rewardPoints),
                    })}
                  />
                }
                onPress={onOpenChallenges}
                accessibilityHint={t('checkin.result.completed.openHint')}
              />
            </Card>
          ))}
        </View>
      ) : null}

      {progress.length > 0 ? (
        <View
          ref={first === 'progress' ? firstSection : undefined}
          testID="result-progress"
          style={{ gap: spacing.md }}
        >
          <SectionTitle>{t('checkin.result.progress.title')}</SectionTitle>
          {progress.map((challenge) => (
            <Card key={challenge.id}>
              <View style={{ gap: spacing.sm }}>
                <View
                  style={{ flexDirection: 'row', justifyContent: 'space-between', gap: spacing.md }}
                >
                  <Text variant="bodyStrong" style={{ flex: 1 }}>
                    {challenge.title}
                  </Text>
                  <Text variant="numeralSmall" color="textSecondary">
                    {t('checkin.result.progress.value', {
                      current: format.number(challenge.current),
                      target: format.number(challenge.target),
                    })}
                  </Text>
                </View>
                <ProgressBar
                  value={challenge.current}
                  max={challenge.target}
                  accessibilityLabel={challenge.title}
                />
              </View>
            </Card>
          ))}
        </View>
      ) : null}

      {result.completedChallenges.length > 0 || progress.length > 0 ? (
        <Button
          testID="result-challenges"
          label={t('checkin.result.challenges')}
          variant="ghost"
          icon="trophy-outline"
          onPress={onOpenChallenges}
        />
      ) : null}
    </>
  );
}
