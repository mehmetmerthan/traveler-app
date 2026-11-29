import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import { Text, useTheme } from '@/ui';

/** Plate cells per row: nine rows of nine for the 81 provinces. */
const perRow = 9;

/**
 * The provinces of Turkey as a grid of plate codes, visited ones filled (STA-3). The server says
 * how many provinces there are (`total`) and which plates were visited; the grid is one image to
 * assistive technology with the same sentence as the progress bar, since 81 cells would be noise.
 */
export function ProvinceGrid({
  total,
  visitedCodes,
}: {
  total: number;
  visitedCodes: readonly string[];
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing, radii } = useTheme();
  const visited = useMemo(() => new Set(visitedCodes), [visitedCodes]);
  const codes = useMemo(
    () => Array.from({ length: total }, (_, index) => String(index + 1).padStart(2, '0')),
    [total],
  );

  return (
    <View
      testID="province-grid"
      accessible
      accessibilityRole="image"
      accessibilityLabel={t('statistics.provincesOf', {
        visited: format.number(visited.size),
        total: format.number(total),
      })}
      style={{ flexDirection: 'row', flexWrap: 'wrap' }}
    >
      {codes.map((code) => {
        const done = visited.has(code);
        return (
          <View
            key={code}
            testID={`province-${code}`}
            style={{ width: `${100 / perRow}%`, padding: spacing.xxs }}
          >
            <View
              style={{
                aspectRatio: 1,
                alignItems: 'center',
                justifyContent: 'center',
                borderRadius: radii.xs,
                backgroundColor: done ? colors.primary : colors.sunken,
              }}
            >
              <Text variant="caption" color={done ? 'textInverse' : 'textSecondary'} maxScale={1.2}>
                {code}
              </Text>
            </View>
          </View>
        );
      })}
    </View>
  );
}
