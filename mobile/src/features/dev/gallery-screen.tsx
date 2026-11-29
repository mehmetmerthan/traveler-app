import { useState, type ReactNode } from 'react';
import { View } from 'react-native';

import {
  ActionSheet,
  Avatar,
  BottomSheet,
  Button,
  Card,
  Checkbox,
  Chip,
  CounterBadge,
  CoverImage,
  Dialog,
  Divider,
  EmptyState,
  ErrorState,
  Icon,
  IconButton,
  ListItem,
  Notice,
  OfflineBanner,
  ProgressBar,
  Radio,
  RankMedal,
  Screen,
  SearchField,
  SegmentedControl,
  Skeleton,
  SkeletonGroup,
  Spacer,
  StatTile,
  Surface,
  Switch,
  Tabs,
  Tag,
  Text,
  TextArea,
  TextField,
  ThemedRefreshControl,
  Touchable,
  useTheme,
  useToast,
  type TextVariant,
} from '@/ui';

/*
 * Development-only component gallery: every component in every state, for visual review.
 * The copy here is English on purpose; this screen is not part of the product and is not
 * reachable in production builds (see app/dev/gallery.tsx).
 */

const textVariantNames: TextVariant[] = [
  'display',
  'title1',
  'title2',
  'title3',
  'bodyLarge',
  'body',
  'bodyStrong',
  'label',
  'caption',
  'numeralHero',
  'numeral',
  'numeralSmall',
];

function Section({ title, children }: { title: string; children: ReactNode }) {
  const { spacing } = useTheme();
  return (
    <View style={{ gap: spacing.md }}>
      <Text variant="title2" accessibilityRole="header">
        {title}
      </Text>
      {children}
    </View>
  );
}

function Row({ children }: { children: ReactNode }) {
  const { spacing } = useTheme();
  return (
    <View style={{ flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: spacing.sm }}>
      {children}
    </View>
  );
}

function Caption({ children }: { children: string }) {
  return (
    <Text variant="caption" color="textSecondary">
      {children}
    </Text>
  );
}

function PrimitivesSection() {
  const { colors, elevation, spacing, radii } = useTheme();
  const [taps, setTaps] = useState(0);
  return (
    <Section title="Primitives">
      <Caption>Text variants</Caption>
      {textVariantNames.map((variant) => (
        <Text key={variant} variant={variant}>
          {variant} İstanbul Çanakkale ığşö 1.234
        </Text>
      ))}
      <Caption>Icon sizes xs to xl</Caption>
      <Row>
        <Icon name="compass-outline" size="xs" />
        <Icon name="compass-outline" size="sm" />
        <Icon name="compass-outline" size="md" />
        <Icon name="compass-outline" size="lg" color="primary" />
        <Icon name="compass-outline" size="xl" color="accent" />
      </Row>
      <Caption>Surface tones and elevation</Caption>
      <Row>
        {(['surface', 'sunken', 'primarySoft', 'accentSoft', 'inverse'] as const).map((tone) => (
          <Surface key={tone} tone={tone} radius="md" padding="md" bordered>
            <Text variant="caption" color={tone === 'inverse' ? 'textInverse' : 'textPrimary'}>
              {tone}
            </Text>
          </Surface>
        ))}
      </Row>
      <Row>
        {(['none', 'low', 'mid', 'high'] as const).map((level) => (
          <Surface key={level} elevation={level} radius="md" padding="lg">
            <Text variant="caption">{level}</Text>
          </Surface>
        ))}
      </Row>
      <Caption>Touchable feedback (scale, opacity)</Caption>
      <Row>
        <Touchable
          accessibilityRole="button"
          accessibilityLabel="Scale feedback"
          feedback="scale"
          onPress={() => setTaps((n) => n + 1)}
          style={{
            padding: spacing.lg,
            borderRadius: radii.md,
            backgroundColor: colors.surface,
            boxShadow: elevation.low,
          }}
        >
          <Text variant="label">Scale {taps}</Text>
        </Touchable>
        <Touchable
          accessibilityRole="button"
          accessibilityLabel="Opacity feedback"
          onPress={() => setTaps((n) => n + 1)}
        >
          <Text variant="label" color="primary">
            Opacity {taps}
          </Text>
        </Touchable>
      </Row>
      <Caption>Divider and Spacer</Caption>
      <Divider />
      <Spacer size="sm" />
      <Divider inset="xxl" />
    </Section>
  );
}

function InputsSection() {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('gizli');
  const [note, setNote] = useState('Kapadokya’da gün doğumu.');
  const [query, setQuery] = useState('');
  const [switchOn, setSwitchOn] = useState(true);
  const [segment, setSegment] = useState<'overview' | 'checkins'>('overview');
  const [chips, setChips] = useState<string[]>(['museum']);
  const [checked, setChecked] = useState(true);
  const [radio, setRadio] = useState<'everyone' | 'followers'>('everyone');
  const [loading, setLoading] = useState(false);

  const toggleChip = (key: string) =>
    setChips((current) =>
      current.includes(key) ? current.filter((c) => c !== key) : [...current, key],
    );

  return (
    <Section title="Inputs">
      <Caption>Button variants</Caption>
      <Row>
        <Button label="Primary" />
        <Button label="Secondary" variant="secondary" />
        <Button label="Ghost" variant="ghost" />
        <Button label="Destructive" variant="destructive" />
      </Row>
      <Caption>Button sizes, icon, loading, disabled</Caption>
      <Row>
        <Button label="Small" size="sm" />
        <Button label="Medium" size="md" icon="plus" />
        <Button label="Large" size="lg" icon="check" />
      </Row>
      <Row>
        <Button
          label={loading ? 'Saving' : 'Tap to load'}
          loading={loading}
          onPress={() => {
            setLoading(true);
            setTimeout(() => setLoading(false), 1500);
          }}
        />
        <Button label="Disabled" disabled />
        <Button label="Disabled ghost" variant="ghost" disabled />
      </Row>
      <Button label="Full width primary" size="lg" fullWidth />
      <Caption>IconButton: plain, tonal, filled, selected, disabled</Caption>
      <Row>
        <IconButton icon="share-variant-outline" label="Share" />
        <IconButton icon="heart-outline" label="Like" variant="tonal" />
        <IconButton icon="plus" label="Add" variant="filled" />
        <IconButton icon="heart" label="Liked" selected />
        <IconButton icon="close" label="Close" disabled />
      </Row>
      <TextField
        label="Email"
        value={email}
        onChangeText={setEmail}
        placeholder="ad@ornek.com"
        helper="We never share it."
        keyboardType="email-address"
        autoCapitalize="none"
      />
      <TextField label="Password" value={password} onChangeText={setPassword} secure />
      <TextField label="With error" value="abc" error="Enter a valid email address." />
      <TextField label="Disabled" value="Ayşe Kaya" disabled />
      <TextArea
        label="Note"
        value={note}
        onChangeText={setNote}
        limit={120}
        helper="Counter limit comes from the caller."
      />
      <SearchField value={query} onChangeText={setQuery} />
      <Row>
        <Switch label="Private account" value={switchOn} onValueChange={setSwitchOn} />
        <Switch label="Off" value={false} onValueChange={() => undefined} />
        <Switch label="Disabled" value disabled onValueChange={() => undefined} />
      </Row>
      <SegmentedControl
        accessibilityLabel="Profile section"
        options={[
          { value: 'overview', label: 'Overview' },
          { value: 'checkins', label: 'Check-ins' },
        ]}
        value={segment}
        onChange={setSegment}
      />
      <Row>
        {[
          ['museum', 'Museums'],
          ['cafe', 'Cafes'],
          ['park', 'Parks'],
        ].map(([key, label]) => (
          <Chip
            key={key}
            label={label}
            selected={chips.includes(key)}
            onPress={() => toggleChip(key)}
          />
        ))}
        <Chip label="With icon" icon="map-marker-outline" />
        <Chip label="Disabled" disabled />
      </Row>
      <Checkbox label="Remember me" checked={checked} onChange={setChecked} />
      <Checkbox label="Disabled option" checked disabled onChange={() => undefined} />
      <Radio
        label="Everyone"
        selected={radio === 'everyone'}
        onSelect={() => setRadio('everyone')}
      />
      <Radio
        label="Followers only"
        selected={radio === 'followers'}
        onSelect={() => setRadio('followers')}
      />
    </Section>
  );
}

function DisplaySection() {
  const [tab, setTab] = useState<'overview' | 'checkins'>('overview');
  return (
    <Section title="Display">
      <Caption>Avatar sizes, initials (İ ı), ring, no name</Caption>
      <Row>
        {(['xs', 'sm', 'md', 'lg', 'xl'] as const).map((size) => (
          <Avatar key={size} name="ismail ışık" size={size} />
        ))}
        <Avatar name="Çağla Öz" ring />
        <Avatar />
      </Row>
      <Caption>CoverImage: failure state and titled scrim</Caption>
      <CoverImage />
      <CoverImage title="Kapadokya" subtitle="Nevşehir" />
      <Card>
        <Text variant="title3">Card</Text>
        <Text color="textSecondary">Static card with elevation low.</Text>
      </Card>
      <Card onPress={() => undefined} accessibilityLabel="Pressable card">
        <Text variant="title3">Pressable card</Text>
      </Card>
      <Surface radius="md" tone="surface">
        <ListItem title="Ayasofya" subtitle="İstanbul" icon="mosque" onPress={() => undefined} />
        <Divider inset="xxxl" />
        <ListItem
          title="Selected row"
          subtitle="Tinted background"
          icon="star-circle-outline"
          selected
          onPress={() => undefined}
        />
        <Divider inset="xxxl" />
        <ListItem title="With trailing" trailing={<Tag label="New" tone="accent" />} />
        <Divider inset="xxxl" />
        <ListItem
          title="Disabled row"
          subtitle="Cannot be opened"
          disabled
          onPress={() => undefined}
        />
      </Surface>
      <Row>
        <StatTile value={12345} label="Points" icon="trophy-outline" />
        <StatTile value="7 / 81" label="Provinces" />
      </Row>
      <Row>
        <Tag label="Neutral" />
        <Tag label="Primary" tone="primary" />
        <Tag label="Accent" tone="accent" />
        <Tag label="Success" tone="success" icon="check" />
        <Tag label="Warning" tone="warning" />
        <Tag label="Danger" tone="danger" />
        <Tag label="Info" tone="info" />
      </Row>
      <ProgressBar value={0} accessibilityLabel="Empty" />
      <ProgressBar value={3} max={5} accessibilityLabel="Museums" />
      <ProgressBar value={5} max={5} tone="success" accessibilityLabel="Complete" />
      <Row>
        <CounterBadge count={3} />
        <CounterBadge count={42} />
        <CounterBadge count={150} />
        <CounterBadge count={0} showZero />
      </Row>
      <Row>
        <RankMedal rank={1} size="lg" />
        <RankMedal rank={2} />
        <RankMedal rank={3} size="sm" />
        <RankMedal rank={4} />
        <RankMedal rank={128} />
      </Row>
      <Tabs
        items={[
          { key: 'overview', label: 'Overview' },
          { key: 'checkins', label: 'Check-ins', count: 12 },
        ]}
        value={tab}
        onChange={setTab}
      />
    </Section>
  );
}

function FeedbackSection() {
  const toast = useToast();
  const [dialog, setDialog] = useState<'confirm' | 'destructive' | null>(null);
  const [sheet, setSheet] = useState(false);
  const [actions, setActions] = useState(false);
  const [offline, setOffline] = useState(true);
  const [retrying, setRetrying] = useState(false);
  const { spacing } = useTheme();

  return (
    <Section title="Feedback">
      <Caption>Skeleton shapes (pulse, static under reduce motion)</Caption>
      <SkeletonGroup>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
          <Skeleton shape="circle" />
          <View style={{ flex: 1, gap: spacing.sm }}>
            <Skeleton />
            <Skeleton width="60%" />
          </View>
        </View>
        <Spacer size="sm" />
        <Skeleton shape="block" />
      </SkeletonGroup>
      <Caption>EmptyState tones</Caption>
      <EmptyState
        title="No check-ins yet"
        body="Visit a place and check in to start your journal."
        action={{ label: 'Find places', icon: 'map-marker-outline', onPress: () => undefined }}
      />
      <EmptyState
        tone="accent"
        icon="trophy-outline"
        title="No badges yet"
        body="Check in to earn your first badge."
      />
      <Caption>ErrorState: error, retrying, offline</Caption>
      <ErrorState
        onRetry={() => {
          setRetrying(true);
          setTimeout(() => setRetrying(false), 1500);
        }}
        retrying={retrying}
      />
      <ErrorState offline onRetry={() => undefined} />
      <Caption>Notice: info, warning, danger, success</Caption>
      <Notice tone="info" title="Heads up" body="A short line that says what to do next." />
      <Notice
        tone="warning"
        title="You are too far from this place"
        body="You are 1.5 km from this place, but you need to be within 300 m to check in."
        actions={[
          { label: 'Check again', onPress: () => undefined },
          { label: 'Choose another place', onPress: () => undefined },
        ]}
      />
      <Notice tone="danger" title="Could not share your check-in" body="Please try again." />
      <Notice tone="success" title="Saved" />
      <Caption>OfflineBanner</Caption>
      <Switch label="Show offline banner" value={offline} onValueChange={setOffline} />
      <OfflineBanner visible={offline} />
      <Caption>Toasts</Caption>
      <Row>
        <Button
          label="Neutral"
          variant="secondary"
          size="sm"
          onPress={() => toast.show({ message: 'Link copied' })}
        />
        <Button
          label="Success"
          variant="secondary"
          size="sm"
          onPress={() => toast.show({ message: 'Check-in saved', tone: 'success' })}
        />
        <Button
          label="Error"
          variant="secondary"
          size="sm"
          onPress={() => toast.show({ message: 'Could not save. Try again.', tone: 'error' })}
        />
        <Button
          label="Info"
          variant="secondary"
          size="sm"
          onPress={() => toast.show({ message: 'You are following Ayşe', tone: 'info' })}
        />
        <Button
          label="With action"
          variant="secondary"
          size="sm"
          onPress={() =>
            toast.show({
              message: 'Comment deleted',
              actionLabel: 'Undo',
              onAction: () => undefined,
            })
          }
        />
      </Row>
      <Caption>Dialog, BottomSheet, ActionSheet</Caption>
      <Row>
        <Button label="Confirm dialog" variant="secondary" onPress={() => setDialog('confirm')} />
        <Button
          label="Destructive dialog"
          variant="secondary"
          onPress={() => setDialog('destructive')}
        />
        <Button label="Bottom sheet" variant="secondary" onPress={() => setSheet(true)} />
        <Button label="Action sheet" variant="secondary" onPress={() => setActions(true)} />
      </Row>
      <Caption>Pull-to-refresh uses the themed control (pull this page down)</Caption>

      <Dialog
        visible={dialog === 'confirm'}
        title="Sign out?"
        message="You can sign in again at any time."
        confirmLabel="Sign out"
        onConfirm={() => setDialog(null)}
        onCancel={() => setDialog(null)}
      />
      <Dialog
        visible={dialog === 'destructive'}
        destructive
        title="Delete check-in?"
        message="This cannot be undone."
        confirmLabel="Delete"
        onConfirm={() => setDialog(null)}
        onCancel={() => setDialog(null)}
      />
      <BottomSheet visible={sheet} onClose={() => setSheet(false)} title="Filters">
        <Text color="textSecondary">
          Any content goes here. It scrolls when taller than the screen.
        </Text>
        <TextField label="Place name" value="" onChangeText={() => undefined} />
        <Button label="Apply" fullWidth onPress={() => setSheet(false)} />
      </BottomSheet>
      <ActionSheet
        visible={actions}
        onClose={() => setActions(false)}
        title="Check-in"
        actions={[
          {
            key: 'share',
            label: 'Share',
            icon: 'share-variant-outline',
            onPress: () => toast.show({ message: 'Shared' }),
          },
          { key: 'edit', label: 'Edit', icon: 'pencil-outline', onPress: () => undefined },
          {
            key: 'delete',
            label: 'Delete',
            icon: 'trash-can-outline',
            destructive: true,
            onPress: () => undefined,
          },
          { key: 'off', label: 'Unavailable', disabled: true, onPress: () => undefined },
        ]}
      />
    </Section>
  );
}

/** Every component in every state, for visual review during development. */
export function GalleryScreen() {
  const [refreshing, setRefreshing] = useState(false);
  const { spacing } = useTheme();
  return (
    <Screen
      testID="gallery"
      keyboardAvoiding
      refreshControl={
        <ThemedRefreshControl
          refreshing={refreshing}
          onRefresh={() => {
            setRefreshing(true);
            setTimeout(() => setRefreshing(false), 1200);
          }}
        />
      }
    >
      <View style={{ gap: spacing.xl, paddingTop: spacing.lg }}>
        <Text variant="display" accessibilityRole="header">
          Gallery
        </Text>
        <PrimitivesSection />
        <InputsSection />
        <DisplaySection />
        <FeedbackSection />
      </View>
    </Screen>
  );
}
