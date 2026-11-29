/* eslint-disable */
import * as types from './graphql';
import type { TypedDocumentNode as DocumentNode } from '@graphql-typed-document-node/core';

/**
 * Map of all GraphQL operations in the project.
 *
 * This map has several performance disadvantages:
 * 1. It is not tree-shakeable, so it will include all operations in the project.
 * 2. It is not minifiable, so the string of a GraphQL query will be multiple times inside the bundle.
 * 3. It does not support dead code elimination, so it will add unused operations.
 *
 * Therefore it is highly recommended to use the babel or swc plugin for production.
 * Learn more about it here: https://the-guild.dev/graphql/codegen/plugins/presets/preset-client#reducing-bundle-size
 */
type Documents = {
    "\n  mutation Register($input: RegisterInput!) {\n    register(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n": typeof types.RegisterDocument,
    "\n  mutation VerifyEmail($input: VerifyEmailInput!) {\n    verifyEmail(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": typeof types.VerifyEmailDocument,
    "\n  mutation ResendVerificationCode($input: ResendVerificationCodeInput!) {\n    resendVerificationCode(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n": typeof types.ResendVerificationCodeDocument,
    "\n  mutation Login($input: LoginInput!) {\n    login(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": typeof types.LoginDocument,
    "\n  mutation RefreshSession($input: RefreshSessionInput!) {\n    refreshSession(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": typeof types.RefreshSessionDocument,
    "\n  mutation Logout($input: LogoutInput!) {\n    logout(input: $input) {\n      success\n    }\n  }\n": typeof types.LogoutDocument,
    "\n  mutation RequestPasswordReset($input: RequestPasswordResetInput!) {\n    requestPasswordReset(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n": typeof types.RequestPasswordResetDocument,
    "\n  mutation ResetPassword($input: ResetPasswordInput!) {\n    resetPassword(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": typeof types.ResetPasswordDocument,
    "\n  query Me {\n    me {\n      id\n      email\n      username\n      role\n      emailVerified\n      firstName\n      lastName\n      language\n      createdAt\n    }\n  }\n": typeof types.MeDocument,
    "\n  mutation ChangePassword($input: ChangePasswordInput!) {\n    changePassword(input: $input) {\n      success\n    }\n  }\n": typeof types.ChangePasswordDocument,
    "\n  mutation DeleteAccount($input: DeleteAccountInput!) {\n    deleteAccount(input: $input) {\n      success\n    }\n  }\n": typeof types.DeleteAccountDocument,
    "\n  fragment UserBadgeFields on UserBadge {\n    isEarned\n    earnedAt\n    month\n    progress {\n      current\n      target\n    }\n    badge {\n      id\n      code\n      name\n      group\n      tier\n      artworkKey\n      rewardPoints\n      description\n      inCollection\n    }\n  }\n": typeof types.UserBadgeFieldsFragmentDoc,
    "\n  query BadgeCollection($userId: ID!) {\n    badgeCollection(userId: $userId) {\n      earnedCount\n      totalCount\n      isContentHidden\n      hometown {\n        code\n        name\n        artworkKey\n      }\n      badges {\n        ...UserBadgeFields\n      }\n      monthlyBadges {\n        ...UserBadgeFields\n      }\n    }\n  }\n": typeof types.BadgeCollectionDocument,
    "\n  query BadgeDetail($id: ID!, $userId: ID, $month: String) {\n    badge(id: $id, userId: $userId, month: $month) {\n      isEarned\n      earnedAt\n      month\n      isContentHidden\n      progress {\n        current\n        target\n      }\n      condition {\n        rule\n        target\n        fromHour\n        toHour\n        text\n      }\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n        description\n        inCollection\n      }\n      relatedPlace {\n        id\n        name\n        locality\n        adminArea\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      relatedCity {\n        code\n        name\n      }\n    }\n  }\n": typeof types.BadgeDetailDocument,
    "\n  fragment ChallengeCardFields on ChallengeSummary {\n    id\n    title\n    description\n    ruleType\n    unit\n    current\n    target\n    status\n    startsAt\n    endsAt\n    completedAt\n    remainingSeconds\n    periodMonth\n    rewardPoints\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n": typeof types.ChallengeCardFieldsFragmentDoc,
    "\n  query Challenges($section: ChallengeSection!, $first: Int, $after: String) {\n    challenges(section: $section, first: $first, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ChallengeCardFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.ChallengesDocument,
    "\n  query CheckInRules {\n    checkInRules {\n      maxPhotos\n      captionMaxLength\n      maxUploadBytes\n    }\n  }\n": typeof types.CheckInRulesDocument,
    "\n  fragment BadgeSummaryFields on BadgeSummary {\n    id\n    code\n    name\n    group\n    tier\n    artworkKey\n    rewardPoints\n    description\n  }\n": typeof types.BadgeSummaryFieldsFragmentDoc,
    "\n  fragment ChallengeSummaryFields on ChallengeSummary {\n    id\n    title\n    current\n    target\n    status\n    rewardPoints\n    endsAt\n    description\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n": typeof types.ChallengeSummaryFieldsFragmentDoc,
    "\n  mutation CreateCheckIn($input: CreateCheckInInput!) {\n    createCheckIn(input: $input) {\n      isReplay\n      scoringEligible\n      nonScoringReason\n      points {\n        total\n        lines {\n          reason\n          amount\n        }\n      }\n      checkIn {\n        id\n        caption\n        createdAt\n        place {\n          ...PlaceCardFields\n        }\n        photos {\n          id\n          url\n          thumbnailUrl\n          width\n          height\n        }\n      }\n      newBadges {\n        ...BadgeSummaryFields\n      }\n      completedChallenges {\n        ...ChallengeSummaryFields\n      }\n      challengeProgress {\n        ...ChallengeSummaryFields\n      }\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n": typeof types.CreateCheckInDocument,
    "\n  fragment CheckInFields on CheckIn {\n    id\n    caption\n    createdAt\n    editedAt\n    viewerCanEdit\n    viewerCanDelete\n    likeCount\n    commentCount\n    viewerHasLiked\n    author {\n      id\n      username\n      firstName\n      lastName\n      avatar {\n        id\n        url\n        thumbnailUrl\n        width\n        height\n      }\n    }\n    place {\n      ...PlaceCardFields\n    }\n    photos {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n  }\n": typeof types.CheckInFieldsFragmentDoc,
    "\n  query CheckIn($id: ID!) {\n    checkIn(id: $id) {\n      ...CheckInFields\n    }\n  }\n": typeof types.CheckInDocument,
    "\n  query UserCheckIns($userId: ID!, $after: String) {\n    userCheckIns(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.UserCheckInsDocument,
    "\n  mutation UpdateCheckIn($input: UpdateCheckInInput!) {\n    updateCheckIn(input: $input) {\n      checkIn {\n        ...CheckInFields\n      }\n    }\n  }\n": typeof types.UpdateCheckInDocument,
    "\n  mutation DeleteCheckIn($input: DeleteCheckInInput!) {\n    deleteCheckIn(input: $input) {\n      success\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n": typeof types.DeleteCheckInDocument,
    "\n  query City($code: String!) {\n    city(code: $code) {\n      code\n      name\n      provinceCode\n      countryCode\n      placesCount\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      placeGroups {\n        group\n        placesCount\n      }\n    }\n  }\n": typeof types.CityDocument,
    "\n  query CityPlaces($code: String!, $group: CityPlaceGroup!, $after: String) {\n    city(code: $code) {\n      code\n      places(group: $group, after: $after) {\n        edges {\n          cursor\n          node {\n            ...PlaceCardFields\n          }\n        }\n        pageInfo {\n          hasNextPage\n          endCursor\n        }\n      }\n    }\n  }\n": typeof types.CityPlacesDocument,
    "\n  fragment ExplorePlaceFields on ExplorePlace {\n    distanceMeters\n    recentCheckInCount\n    place {\n      ...PlaceCardFields\n    }\n  }\n": typeof types.ExplorePlaceFieldsFragmentDoc,
    "\n  query ExploreSections($position: PositionInput) {\n    exploreSections(position: $position) {\n      kind\n      hasMore\n      places {\n        ...ExplorePlaceFields\n      }\n    }\n  }\n": typeof types.ExploreSectionsDocument,
    "\n  query ExploreSection($kind: ExploreSectionKind!, $position: PositionInput, $after: String) {\n    exploreSection(kind: $kind, position: $position, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ExplorePlaceFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.ExploreSectionDocument,
    "\n  query HomeFeed($after: String) {\n    homeFeed(after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.HomeFeedDocument,
    "\n  query Leaderboard(\n    $audience: LeaderboardAudience!\n    $period: LeaderboardPeriod!\n    $first: Int\n    $after: String\n  ) {\n    leaderboard(audience: $audience, period: $period, first: $first, after: $after) {\n      audience\n      period\n      month\n      edges {\n        cursor\n        node {\n          rank\n          points\n          user {\n            ...UserRowFields\n          }\n          specialBadge {\n            ...UserBadgeFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n      viewer {\n        isRanked\n        rank\n        points\n        specialBadge {\n          ...UserBadgeFields\n        }\n      }\n    }\n  }\n": typeof types.LeaderboardDocument,
    "\n  query VisitMap($userId: ID!) {\n    user(id: $userId) {\n      id\n      isContentHidden\n    }\n    visitedPlaces(userId: $userId) {\n      placeId\n      name\n      category\n      latitude\n      longitude\n      visitCount\n      firstVisitAt\n      lastVisitAt\n    }\n    visitedRegions(userId: $userId) {\n      cities {\n        key\n        name\n        provinceCode\n        countryCode\n        placesCount\n        lastVisitAt\n      }\n      countries {\n        countryCode\n        name\n        placesCount\n        lastVisitAt\n      }\n    }\n  }\n": typeof types.VisitMapDocument,
    "\n  query UserPlaceCheckIns($userId: ID!, $placeId: ID!, $after: String) {\n    userCheckIns(userId: $userId, placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.UserPlaceCheckInsDocument,
    "\n  fragment NotificationFields on Notification {\n    id\n    type\n    target\n    createdAt\n    readAt\n    isRead\n    month\n    actor {\n      ...UserRowFields\n    }\n    checkIn {\n      id\n      place {\n        id\n        name\n      }\n    }\n    comment {\n      id\n    }\n    badge {\n      id\n      name\n    }\n    challenge {\n      id\n      title\n    }\n  }\n": typeof types.NotificationFieldsFragmentDoc,
    "\n  query Notifications($after: String) {\n    notifications(first: 20, after: $after) {\n      edges {\n        cursor\n        node {\n          ...NotificationFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.NotificationsDocument,
    "\n  query Notification($id: ID!) {\n    notification(id: $id) {\n      ...NotificationFields\n    }\n  }\n": typeof types.NotificationDocument,
    "\n  query UnreadNotificationCount {\n    unreadNotificationCount\n  }\n": typeof types.UnreadNotificationCountDocument,
    "\n  mutation MarkNotificationRead($input: MarkNotificationReadInput!) {\n    markNotificationRead(input: $input) {\n      notification {\n        id\n        readAt\n        isRead\n      }\n      unreadCount\n    }\n  }\n": typeof types.MarkNotificationReadDocument,
    "\n  mutation MarkAllNotificationsRead {\n    markAllNotificationsRead {\n      unreadCount\n    }\n  }\n": typeof types.MarkAllNotificationsReadDocument,
    "\n  mutation RegisterPushToken($input: RegisterPushTokenInput!) {\n    registerPushToken(input: $input) {\n      success\n    }\n  }\n": typeof types.RegisterPushTokenDocument,
    "\n  mutation UnregisterPushToken($input: UnregisterPushTokenInput!) {\n    unregisterPushToken(input: $input) {\n      success\n    }\n  }\n": typeof types.UnregisterPushTokenDocument,
    "\n  fragment PlaceCardFields on Place {\n    id\n    name\n    address\n    locality\n    adminArea\n    countryCode\n    latitude\n    longitude\n    category {\n      code\n      name\n      iconKey\n    }\n  }\n": typeof types.PlaceCardFieldsFragmentDoc,
    "\n  query NearbyPlaces($position: PositionInput!, $query: String) {\n    nearbyPlaces(position: $position, query: $query) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n": typeof types.NearbyPlacesDocument,
    "\n  query PlaceCard($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n    }\n  }\n": typeof types.PlaceCardDocument,
    "\n  query PlaceDetail($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n      provinceCode\n      photo {\n        url\n        attribution\n      }\n      grantsBadge\n      obtainableBadges {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      viewerVisitCount\n      viewerFirstVisitAt\n      viewerLastVisitAt\n    }\n  }\n": typeof types.PlaceDetailDocument,
    "\n  query PlaceCheckIns($placeId: ID!, $after: String) {\n    placeCheckIns(placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.PlaceCheckInsDocument,
    "\n  fragment ProfileFields on User {\n    id\n    username\n    firstName\n    lastName\n    bio\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    cover {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    isPrivate\n    hometown {\n      code\n      name\n      artworkKey\n    }\n    followersCount\n    followingCount\n    uniquePlacesCount\n    checkInsCount\n    earnedBadgesCount\n    totalPoints\n    socialLinks {\n      platform\n      url\n    }\n    viewerRelationship\n    isContentHidden\n  }\n": typeof types.ProfileFieldsFragmentDoc,
    "\n  fragment AccountFields on Account {\n    id\n    email\n    username\n    role\n    emailVerified\n    firstName\n    lastName\n    language\n    createdAt\n  }\n": typeof types.AccountFieldsFragmentDoc,
    "\n  query OwnProfile {\n    me {\n      ...AccountFields\n      profile {\n        ...ProfileFields\n      }\n    }\n  }\n": typeof types.OwnProfileDocument,
    "\n  query Provinces {\n    provinces {\n      code\n      name\n      artworkKey\n    }\n  }\n": typeof types.ProvincesDocument,
    "\n  mutation UpdateProfile($input: UpdateProfileInput!) {\n    updateProfile(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": typeof types.UpdateProfileDocument,
    "\n  mutation SetProfilePrivacy($input: SetProfilePrivacyInput!) {\n    setProfilePrivacy(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": typeof types.SetProfilePrivacyDocument,
    "\n  mutation SetHometown($input: SetHometownInput!) {\n    setHometown(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": typeof types.SetHometownDocument,
    "\n  mutation SetSocialLinks($input: SetSocialLinksInput!) {\n    setSocialLinks(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": typeof types.SetSocialLinksDocument,
    "\n  mutation SetLanguage($input: SetLanguageInput!) {\n    setLanguage(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": typeof types.SetLanguageDocument,
    "\n  fragment BlockTestCounts on User {\n    id\n    followersCount\n    followingCount\n  }\n": typeof types.BlockTestCountsFragmentDoc,
    "\n  fragment BlockPayloadFields on BlockPayload {\n    userId\n    isBlocked\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n": typeof types.BlockPayloadFieldsFragmentDoc,
    "\n  mutation BlockUser($input: BlockUserInput!) {\n    blockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n": typeof types.BlockUserDocument,
    "\n  mutation UnblockUser($input: UnblockUserInput!) {\n    unblockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n": typeof types.UnblockUserDocument,
    "\n  query BlockedUsers($after: String) {\n    blockedUsers(after: $after) {\n      edges {\n        cursor\n        node {\n          id\n          username\n          firstName\n          lastName\n          avatar {\n            id\n            url\n            thumbnailUrl\n            width\n            height\n          }\n          blockedAt\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.BlockedUsersDocument,
    "\n  mutation ReportContent($input: ReportContentInput!) {\n    reportContent(input: $input) {\n      reportId\n      status\n      alreadyReported\n    }\n  }\n": typeof types.ReportContentDocument,
    "\n  query SearchUsers($text: String!, $after: String) {\n    searchUsers(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.SearchUsersDocument,
    "\n  fragment CityRowFields on City {\n    code\n    name\n    countryCode\n    placesCount\n  }\n": typeof types.CityRowFieldsFragmentDoc,
    "\n  query SearchCities($text: String!, $after: String) {\n    searchCities(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CityRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.SearchCitiesDocument,
    "\n  query SearchPlaces($text: String!) {\n    searchPlaces(text: $text) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n": typeof types.SearchPlacesDocument,
    "\n  query NotificationPreferences {\n    notificationPreferences {\n      type\n      pushEnabled\n    }\n  }\n": typeof types.NotificationPreferencesDocument,
    "\n  mutation UpdateNotificationPreference($input: UpdateNotificationPreferenceInput!) {\n    updateNotificationPreference(input: $input) {\n      preferences {\n        type\n        pushEnabled\n      }\n    }\n  }\n": typeof types.UpdateNotificationPreferenceDocument,
    "\n  query StaticPage($slug: StaticPageSlug!) {\n    staticPage(slug: $slug) {\n      slug\n      title\n      body\n      updatedAt\n    }\n  }\n": typeof types.StaticPageDocument,
    "\n  mutation SendFeedback($input: SendFeedbackInput!) {\n    sendFeedback(input: $input) {\n      success\n    }\n  }\n": typeof types.SendFeedbackDocument,
    "\n  fragment FollowStateFields on User {\n    id\n    viewerRelationship\n    followsViewer\n    hasRequestedViewer\n    isContentHidden\n    followersCount\n    followingCount\n  }\n": typeof types.FollowStateFieldsFragmentDoc,
    "\n  fragment RelationshipField on User {\n    id\n    viewerRelationship\n  }\n": typeof types.RelationshipFieldFragmentDoc,
    "\n  fragment FollowPayloadFields on FollowPayload {\n    user {\n      ...FollowStateFields\n    }\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n": typeof types.FollowPayloadFieldsFragmentDoc,
    "\n  query UserProfile($userId: ID!) {\n    user(id: $userId) {\n      ...ProfileFields\n      ...FollowStateFields\n    }\n  }\n": typeof types.UserProfileDocument,
    "\n  mutation Follow($input: FollowInput!) {\n    follow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": typeof types.FollowDocument,
    "\n  mutation Unfollow($input: UnfollowInput!) {\n    unfollow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": typeof types.UnfollowDocument,
    "\n  mutation RemoveFollower($input: RemoveFollowerInput!) {\n    removeFollower(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": typeof types.RemoveFollowerDocument,
    "\n  mutation CancelFollowRequest($input: CancelFollowRequestInput!) {\n    cancelFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": typeof types.CancelFollowRequestDocument,
    "\n  mutation AcceptFollowRequest($input: AcceptFollowRequestInput!) {\n    acceptFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": typeof types.AcceptFollowRequestDocument,
    "\n  mutation RejectFollowRequest($input: RejectFollowRequestInput!) {\n    rejectFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": typeof types.RejectFollowRequestDocument,
    "\n  query Followers($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    followers(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.FollowersDocument,
    "\n  query Following($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    following(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.FollowingDocument,
    "\n  query IncomingFollowRequests($after: String) {\n    incomingFollowRequests(after: $after) {\n      edges {\n        cursor\n        node {\n          createdAt\n          user {\n            ...UserRowFields\n            ...FollowStateFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.IncomingFollowRequestsDocument,
    "\n  query IncomingFollowRequestCount {\n    incomingFollowRequestCount\n  }\n": typeof types.IncomingFollowRequestCountDocument,
    "\n  fragment CheckInSocialFields on CheckIn {\n    id\n    likeCount\n    commentCount\n    viewerHasLiked\n  }\n": typeof types.CheckInSocialFieldsFragmentDoc,
    "\n  mutation LikeCheckIn($input: LikeCheckInInput!) {\n    likeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": typeof types.LikeCheckInDocument,
    "\n  mutation UnlikeCheckIn($input: UnlikeCheckInInput!) {\n    unlikeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": typeof types.UnlikeCheckInDocument,
    "\n  fragment UserRowFields on User {\n    id\n    username\n    firstName\n    lastName\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    viewerRelationship\n    followsViewer\n  }\n": typeof types.UserRowFieldsFragmentDoc,
    "\n  query CheckInLikers($checkInId: ID!, $after: String) {\n    checkInLikers(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.CheckInLikersDocument,
    "\n  fragment CommentFields on Comment {\n    id\n    checkInId\n    body\n    createdAt\n    viewerCanDelete\n    author {\n      ...UserRowFields\n    }\n  }\n": typeof types.CommentFieldsFragmentDoc,
    "\n  query Comments($checkInId: ID!, $after: String) {\n    comments(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CommentFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": typeof types.CommentsDocument,
    "\n  query CommentRules {\n    commentRules {\n      maxLength\n    }\n  }\n": typeof types.CommentRulesDocument,
    "\n  mutation AddComment($input: AddCommentInput!) {\n    addComment(input: $input) {\n      comment {\n        ...CommentFields\n      }\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": typeof types.AddCommentDocument,
    "\n  mutation DeleteComment($input: DeleteCommentInput!) {\n    deleteComment(input: $input) {\n      success\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": typeof types.DeleteCommentDocument,
    "\n  query UserStatistics($userId: ID!) {\n    userStatistics(userId: $userId) {\n      totalCheckIns\n      uniquePlaces\n      citiesVisited\n      countriesVisited\n      totalPoints\n      monthlyPoints\n      month\n      badgesEarned\n      challengesCompleted\n      longestStreakDays\n      mostVisitedPlace {\n        visitCount\n        place {\n          id\n          name\n        }\n      }\n      mostVisitedCity {\n        key\n        name\n        provinceCode\n        countryCode\n        visitCount\n      }\n      categoryDistribution {\n        placesCount\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      provinces {\n        visited\n        total\n        visitedCodes\n      }\n    }\n  }\n": typeof types.UserStatisticsDocument,
    "\n  query Ping {\n    ping\n    appInfo {\n      serverVersion\n    }\n  }\n": typeof types.PingDocument,
};
const documents: Documents = {
    "\n  mutation Register($input: RegisterInput!) {\n    register(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n": types.RegisterDocument,
    "\n  mutation VerifyEmail($input: VerifyEmailInput!) {\n    verifyEmail(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": types.VerifyEmailDocument,
    "\n  mutation ResendVerificationCode($input: ResendVerificationCodeInput!) {\n    resendVerificationCode(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n": types.ResendVerificationCodeDocument,
    "\n  mutation Login($input: LoginInput!) {\n    login(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": types.LoginDocument,
    "\n  mutation RefreshSession($input: RefreshSessionInput!) {\n    refreshSession(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": types.RefreshSessionDocument,
    "\n  mutation Logout($input: LogoutInput!) {\n    logout(input: $input) {\n      success\n    }\n  }\n": types.LogoutDocument,
    "\n  mutation RequestPasswordReset($input: RequestPasswordResetInput!) {\n    requestPasswordReset(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n": types.RequestPasswordResetDocument,
    "\n  mutation ResetPassword($input: ResetPasswordInput!) {\n    resetPassword(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n": types.ResetPasswordDocument,
    "\n  query Me {\n    me {\n      id\n      email\n      username\n      role\n      emailVerified\n      firstName\n      lastName\n      language\n      createdAt\n    }\n  }\n": types.MeDocument,
    "\n  mutation ChangePassword($input: ChangePasswordInput!) {\n    changePassword(input: $input) {\n      success\n    }\n  }\n": types.ChangePasswordDocument,
    "\n  mutation DeleteAccount($input: DeleteAccountInput!) {\n    deleteAccount(input: $input) {\n      success\n    }\n  }\n": types.DeleteAccountDocument,
    "\n  fragment UserBadgeFields on UserBadge {\n    isEarned\n    earnedAt\n    month\n    progress {\n      current\n      target\n    }\n    badge {\n      id\n      code\n      name\n      group\n      tier\n      artworkKey\n      rewardPoints\n      description\n      inCollection\n    }\n  }\n": types.UserBadgeFieldsFragmentDoc,
    "\n  query BadgeCollection($userId: ID!) {\n    badgeCollection(userId: $userId) {\n      earnedCount\n      totalCount\n      isContentHidden\n      hometown {\n        code\n        name\n        artworkKey\n      }\n      badges {\n        ...UserBadgeFields\n      }\n      monthlyBadges {\n        ...UserBadgeFields\n      }\n    }\n  }\n": types.BadgeCollectionDocument,
    "\n  query BadgeDetail($id: ID!, $userId: ID, $month: String) {\n    badge(id: $id, userId: $userId, month: $month) {\n      isEarned\n      earnedAt\n      month\n      isContentHidden\n      progress {\n        current\n        target\n      }\n      condition {\n        rule\n        target\n        fromHour\n        toHour\n        text\n      }\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n        description\n        inCollection\n      }\n      relatedPlace {\n        id\n        name\n        locality\n        adminArea\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      relatedCity {\n        code\n        name\n      }\n    }\n  }\n": types.BadgeDetailDocument,
    "\n  fragment ChallengeCardFields on ChallengeSummary {\n    id\n    title\n    description\n    ruleType\n    unit\n    current\n    target\n    status\n    startsAt\n    endsAt\n    completedAt\n    remainingSeconds\n    periodMonth\n    rewardPoints\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n": types.ChallengeCardFieldsFragmentDoc,
    "\n  query Challenges($section: ChallengeSection!, $first: Int, $after: String) {\n    challenges(section: $section, first: $first, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ChallengeCardFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.ChallengesDocument,
    "\n  query CheckInRules {\n    checkInRules {\n      maxPhotos\n      captionMaxLength\n      maxUploadBytes\n    }\n  }\n": types.CheckInRulesDocument,
    "\n  fragment BadgeSummaryFields on BadgeSummary {\n    id\n    code\n    name\n    group\n    tier\n    artworkKey\n    rewardPoints\n    description\n  }\n": types.BadgeSummaryFieldsFragmentDoc,
    "\n  fragment ChallengeSummaryFields on ChallengeSummary {\n    id\n    title\n    current\n    target\n    status\n    rewardPoints\n    endsAt\n    description\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n": types.ChallengeSummaryFieldsFragmentDoc,
    "\n  mutation CreateCheckIn($input: CreateCheckInInput!) {\n    createCheckIn(input: $input) {\n      isReplay\n      scoringEligible\n      nonScoringReason\n      points {\n        total\n        lines {\n          reason\n          amount\n        }\n      }\n      checkIn {\n        id\n        caption\n        createdAt\n        place {\n          ...PlaceCardFields\n        }\n        photos {\n          id\n          url\n          thumbnailUrl\n          width\n          height\n        }\n      }\n      newBadges {\n        ...BadgeSummaryFields\n      }\n      completedChallenges {\n        ...ChallengeSummaryFields\n      }\n      challengeProgress {\n        ...ChallengeSummaryFields\n      }\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n": types.CreateCheckInDocument,
    "\n  fragment CheckInFields on CheckIn {\n    id\n    caption\n    createdAt\n    editedAt\n    viewerCanEdit\n    viewerCanDelete\n    likeCount\n    commentCount\n    viewerHasLiked\n    author {\n      id\n      username\n      firstName\n      lastName\n      avatar {\n        id\n        url\n        thumbnailUrl\n        width\n        height\n      }\n    }\n    place {\n      ...PlaceCardFields\n    }\n    photos {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n  }\n": types.CheckInFieldsFragmentDoc,
    "\n  query CheckIn($id: ID!) {\n    checkIn(id: $id) {\n      ...CheckInFields\n    }\n  }\n": types.CheckInDocument,
    "\n  query UserCheckIns($userId: ID!, $after: String) {\n    userCheckIns(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.UserCheckInsDocument,
    "\n  mutation UpdateCheckIn($input: UpdateCheckInInput!) {\n    updateCheckIn(input: $input) {\n      checkIn {\n        ...CheckInFields\n      }\n    }\n  }\n": types.UpdateCheckInDocument,
    "\n  mutation DeleteCheckIn($input: DeleteCheckInInput!) {\n    deleteCheckIn(input: $input) {\n      success\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n": types.DeleteCheckInDocument,
    "\n  query City($code: String!) {\n    city(code: $code) {\n      code\n      name\n      provinceCode\n      countryCode\n      placesCount\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      placeGroups {\n        group\n        placesCount\n      }\n    }\n  }\n": types.CityDocument,
    "\n  query CityPlaces($code: String!, $group: CityPlaceGroup!, $after: String) {\n    city(code: $code) {\n      code\n      places(group: $group, after: $after) {\n        edges {\n          cursor\n          node {\n            ...PlaceCardFields\n          }\n        }\n        pageInfo {\n          hasNextPage\n          endCursor\n        }\n      }\n    }\n  }\n": types.CityPlacesDocument,
    "\n  fragment ExplorePlaceFields on ExplorePlace {\n    distanceMeters\n    recentCheckInCount\n    place {\n      ...PlaceCardFields\n    }\n  }\n": types.ExplorePlaceFieldsFragmentDoc,
    "\n  query ExploreSections($position: PositionInput) {\n    exploreSections(position: $position) {\n      kind\n      hasMore\n      places {\n        ...ExplorePlaceFields\n      }\n    }\n  }\n": types.ExploreSectionsDocument,
    "\n  query ExploreSection($kind: ExploreSectionKind!, $position: PositionInput, $after: String) {\n    exploreSection(kind: $kind, position: $position, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ExplorePlaceFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.ExploreSectionDocument,
    "\n  query HomeFeed($after: String) {\n    homeFeed(after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.HomeFeedDocument,
    "\n  query Leaderboard(\n    $audience: LeaderboardAudience!\n    $period: LeaderboardPeriod!\n    $first: Int\n    $after: String\n  ) {\n    leaderboard(audience: $audience, period: $period, first: $first, after: $after) {\n      audience\n      period\n      month\n      edges {\n        cursor\n        node {\n          rank\n          points\n          user {\n            ...UserRowFields\n          }\n          specialBadge {\n            ...UserBadgeFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n      viewer {\n        isRanked\n        rank\n        points\n        specialBadge {\n          ...UserBadgeFields\n        }\n      }\n    }\n  }\n": types.LeaderboardDocument,
    "\n  query VisitMap($userId: ID!) {\n    user(id: $userId) {\n      id\n      isContentHidden\n    }\n    visitedPlaces(userId: $userId) {\n      placeId\n      name\n      category\n      latitude\n      longitude\n      visitCount\n      firstVisitAt\n      lastVisitAt\n    }\n    visitedRegions(userId: $userId) {\n      cities {\n        key\n        name\n        provinceCode\n        countryCode\n        placesCount\n        lastVisitAt\n      }\n      countries {\n        countryCode\n        name\n        placesCount\n        lastVisitAt\n      }\n    }\n  }\n": types.VisitMapDocument,
    "\n  query UserPlaceCheckIns($userId: ID!, $placeId: ID!, $after: String) {\n    userCheckIns(userId: $userId, placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.UserPlaceCheckInsDocument,
    "\n  fragment NotificationFields on Notification {\n    id\n    type\n    target\n    createdAt\n    readAt\n    isRead\n    month\n    actor {\n      ...UserRowFields\n    }\n    checkIn {\n      id\n      place {\n        id\n        name\n      }\n    }\n    comment {\n      id\n    }\n    badge {\n      id\n      name\n    }\n    challenge {\n      id\n      title\n    }\n  }\n": types.NotificationFieldsFragmentDoc,
    "\n  query Notifications($after: String) {\n    notifications(first: 20, after: $after) {\n      edges {\n        cursor\n        node {\n          ...NotificationFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.NotificationsDocument,
    "\n  query Notification($id: ID!) {\n    notification(id: $id) {\n      ...NotificationFields\n    }\n  }\n": types.NotificationDocument,
    "\n  query UnreadNotificationCount {\n    unreadNotificationCount\n  }\n": types.UnreadNotificationCountDocument,
    "\n  mutation MarkNotificationRead($input: MarkNotificationReadInput!) {\n    markNotificationRead(input: $input) {\n      notification {\n        id\n        readAt\n        isRead\n      }\n      unreadCount\n    }\n  }\n": types.MarkNotificationReadDocument,
    "\n  mutation MarkAllNotificationsRead {\n    markAllNotificationsRead {\n      unreadCount\n    }\n  }\n": types.MarkAllNotificationsReadDocument,
    "\n  mutation RegisterPushToken($input: RegisterPushTokenInput!) {\n    registerPushToken(input: $input) {\n      success\n    }\n  }\n": types.RegisterPushTokenDocument,
    "\n  mutation UnregisterPushToken($input: UnregisterPushTokenInput!) {\n    unregisterPushToken(input: $input) {\n      success\n    }\n  }\n": types.UnregisterPushTokenDocument,
    "\n  fragment PlaceCardFields on Place {\n    id\n    name\n    address\n    locality\n    adminArea\n    countryCode\n    latitude\n    longitude\n    category {\n      code\n      name\n      iconKey\n    }\n  }\n": types.PlaceCardFieldsFragmentDoc,
    "\n  query NearbyPlaces($position: PositionInput!, $query: String) {\n    nearbyPlaces(position: $position, query: $query) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n": types.NearbyPlacesDocument,
    "\n  query PlaceCard($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n    }\n  }\n": types.PlaceCardDocument,
    "\n  query PlaceDetail($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n      provinceCode\n      photo {\n        url\n        attribution\n      }\n      grantsBadge\n      obtainableBadges {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      viewerVisitCount\n      viewerFirstVisitAt\n      viewerLastVisitAt\n    }\n  }\n": types.PlaceDetailDocument,
    "\n  query PlaceCheckIns($placeId: ID!, $after: String) {\n    placeCheckIns(placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.PlaceCheckInsDocument,
    "\n  fragment ProfileFields on User {\n    id\n    username\n    firstName\n    lastName\n    bio\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    cover {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    isPrivate\n    hometown {\n      code\n      name\n      artworkKey\n    }\n    followersCount\n    followingCount\n    uniquePlacesCount\n    checkInsCount\n    earnedBadgesCount\n    totalPoints\n    socialLinks {\n      platform\n      url\n    }\n    viewerRelationship\n    isContentHidden\n  }\n": types.ProfileFieldsFragmentDoc,
    "\n  fragment AccountFields on Account {\n    id\n    email\n    username\n    role\n    emailVerified\n    firstName\n    lastName\n    language\n    createdAt\n  }\n": types.AccountFieldsFragmentDoc,
    "\n  query OwnProfile {\n    me {\n      ...AccountFields\n      profile {\n        ...ProfileFields\n      }\n    }\n  }\n": types.OwnProfileDocument,
    "\n  query Provinces {\n    provinces {\n      code\n      name\n      artworkKey\n    }\n  }\n": types.ProvincesDocument,
    "\n  mutation UpdateProfile($input: UpdateProfileInput!) {\n    updateProfile(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": types.UpdateProfileDocument,
    "\n  mutation SetProfilePrivacy($input: SetProfilePrivacyInput!) {\n    setProfilePrivacy(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": types.SetProfilePrivacyDocument,
    "\n  mutation SetHometown($input: SetHometownInput!) {\n    setHometown(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": types.SetHometownDocument,
    "\n  mutation SetSocialLinks($input: SetSocialLinksInput!) {\n    setSocialLinks(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": types.SetSocialLinksDocument,
    "\n  mutation SetLanguage($input: SetLanguageInput!) {\n    setLanguage(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n": types.SetLanguageDocument,
    "\n  fragment BlockTestCounts on User {\n    id\n    followersCount\n    followingCount\n  }\n": types.BlockTestCountsFragmentDoc,
    "\n  fragment BlockPayloadFields on BlockPayload {\n    userId\n    isBlocked\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n": types.BlockPayloadFieldsFragmentDoc,
    "\n  mutation BlockUser($input: BlockUserInput!) {\n    blockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n": types.BlockUserDocument,
    "\n  mutation UnblockUser($input: UnblockUserInput!) {\n    unblockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n": types.UnblockUserDocument,
    "\n  query BlockedUsers($after: String) {\n    blockedUsers(after: $after) {\n      edges {\n        cursor\n        node {\n          id\n          username\n          firstName\n          lastName\n          avatar {\n            id\n            url\n            thumbnailUrl\n            width\n            height\n          }\n          blockedAt\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.BlockedUsersDocument,
    "\n  mutation ReportContent($input: ReportContentInput!) {\n    reportContent(input: $input) {\n      reportId\n      status\n      alreadyReported\n    }\n  }\n": types.ReportContentDocument,
    "\n  query SearchUsers($text: String!, $after: String) {\n    searchUsers(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.SearchUsersDocument,
    "\n  fragment CityRowFields on City {\n    code\n    name\n    countryCode\n    placesCount\n  }\n": types.CityRowFieldsFragmentDoc,
    "\n  query SearchCities($text: String!, $after: String) {\n    searchCities(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CityRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.SearchCitiesDocument,
    "\n  query SearchPlaces($text: String!) {\n    searchPlaces(text: $text) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n": types.SearchPlacesDocument,
    "\n  query NotificationPreferences {\n    notificationPreferences {\n      type\n      pushEnabled\n    }\n  }\n": types.NotificationPreferencesDocument,
    "\n  mutation UpdateNotificationPreference($input: UpdateNotificationPreferenceInput!) {\n    updateNotificationPreference(input: $input) {\n      preferences {\n        type\n        pushEnabled\n      }\n    }\n  }\n": types.UpdateNotificationPreferenceDocument,
    "\n  query StaticPage($slug: StaticPageSlug!) {\n    staticPage(slug: $slug) {\n      slug\n      title\n      body\n      updatedAt\n    }\n  }\n": types.StaticPageDocument,
    "\n  mutation SendFeedback($input: SendFeedbackInput!) {\n    sendFeedback(input: $input) {\n      success\n    }\n  }\n": types.SendFeedbackDocument,
    "\n  fragment FollowStateFields on User {\n    id\n    viewerRelationship\n    followsViewer\n    hasRequestedViewer\n    isContentHidden\n    followersCount\n    followingCount\n  }\n": types.FollowStateFieldsFragmentDoc,
    "\n  fragment RelationshipField on User {\n    id\n    viewerRelationship\n  }\n": types.RelationshipFieldFragmentDoc,
    "\n  fragment FollowPayloadFields on FollowPayload {\n    user {\n      ...FollowStateFields\n    }\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n": types.FollowPayloadFieldsFragmentDoc,
    "\n  query UserProfile($userId: ID!) {\n    user(id: $userId) {\n      ...ProfileFields\n      ...FollowStateFields\n    }\n  }\n": types.UserProfileDocument,
    "\n  mutation Follow($input: FollowInput!) {\n    follow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": types.FollowDocument,
    "\n  mutation Unfollow($input: UnfollowInput!) {\n    unfollow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": types.UnfollowDocument,
    "\n  mutation RemoveFollower($input: RemoveFollowerInput!) {\n    removeFollower(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": types.RemoveFollowerDocument,
    "\n  mutation CancelFollowRequest($input: CancelFollowRequestInput!) {\n    cancelFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": types.CancelFollowRequestDocument,
    "\n  mutation AcceptFollowRequest($input: AcceptFollowRequestInput!) {\n    acceptFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": types.AcceptFollowRequestDocument,
    "\n  mutation RejectFollowRequest($input: RejectFollowRequestInput!) {\n    rejectFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n": types.RejectFollowRequestDocument,
    "\n  query Followers($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    followers(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.FollowersDocument,
    "\n  query Following($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    following(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.FollowingDocument,
    "\n  query IncomingFollowRequests($after: String) {\n    incomingFollowRequests(after: $after) {\n      edges {\n        cursor\n        node {\n          createdAt\n          user {\n            ...UserRowFields\n            ...FollowStateFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.IncomingFollowRequestsDocument,
    "\n  query IncomingFollowRequestCount {\n    incomingFollowRequestCount\n  }\n": types.IncomingFollowRequestCountDocument,
    "\n  fragment CheckInSocialFields on CheckIn {\n    id\n    likeCount\n    commentCount\n    viewerHasLiked\n  }\n": types.CheckInSocialFieldsFragmentDoc,
    "\n  mutation LikeCheckIn($input: LikeCheckInInput!) {\n    likeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": types.LikeCheckInDocument,
    "\n  mutation UnlikeCheckIn($input: UnlikeCheckInInput!) {\n    unlikeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": types.UnlikeCheckInDocument,
    "\n  fragment UserRowFields on User {\n    id\n    username\n    firstName\n    lastName\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    viewerRelationship\n    followsViewer\n  }\n": types.UserRowFieldsFragmentDoc,
    "\n  query CheckInLikers($checkInId: ID!, $after: String) {\n    checkInLikers(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.CheckInLikersDocument,
    "\n  fragment CommentFields on Comment {\n    id\n    checkInId\n    body\n    createdAt\n    viewerCanDelete\n    author {\n      ...UserRowFields\n    }\n  }\n": types.CommentFieldsFragmentDoc,
    "\n  query Comments($checkInId: ID!, $after: String) {\n    comments(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CommentFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n": types.CommentsDocument,
    "\n  query CommentRules {\n    commentRules {\n      maxLength\n    }\n  }\n": types.CommentRulesDocument,
    "\n  mutation AddComment($input: AddCommentInput!) {\n    addComment(input: $input) {\n      comment {\n        ...CommentFields\n      }\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": types.AddCommentDocument,
    "\n  mutation DeleteComment($input: DeleteCommentInput!) {\n    deleteComment(input: $input) {\n      success\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n": types.DeleteCommentDocument,
    "\n  query UserStatistics($userId: ID!) {\n    userStatistics(userId: $userId) {\n      totalCheckIns\n      uniquePlaces\n      citiesVisited\n      countriesVisited\n      totalPoints\n      monthlyPoints\n      month\n      badgesEarned\n      challengesCompleted\n      longestStreakDays\n      mostVisitedPlace {\n        visitCount\n        place {\n          id\n          name\n        }\n      }\n      mostVisitedCity {\n        key\n        name\n        provinceCode\n        countryCode\n        visitCount\n      }\n      categoryDistribution {\n        placesCount\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      provinces {\n        visited\n        total\n        visitedCodes\n      }\n    }\n  }\n": types.UserStatisticsDocument,
    "\n  query Ping {\n    ping\n    appInfo {\n      serverVersion\n    }\n  }\n": types.PingDocument,
};

/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 *
 *
 * @example
 * ```ts
 * const query = graphql(`query GetUser($id: ID!) { user(id: $id) { name } }`);
 * ```
 *
 * The query argument is unknown!
 * Please regenerate the types.
 */
export function graphql(source: string): unknown;

/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Register($input: RegisterInput!) {\n    register(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n"): (typeof documents)["\n  mutation Register($input: RegisterInput!) {\n    register(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation VerifyEmail($input: VerifyEmailInput!) {\n    verifyEmail(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation VerifyEmail($input: VerifyEmailInput!) {\n    verifyEmail(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ResendVerificationCode($input: ResendVerificationCodeInput!) {\n    resendVerificationCode(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n"): (typeof documents)["\n  mutation ResendVerificationCode($input: ResendVerificationCodeInput!) {\n    resendVerificationCode(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Login($input: LoginInput!) {\n    login(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation Login($input: LoginInput!) {\n    login(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RefreshSession($input: RefreshSessionInput!) {\n    refreshSession(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation RefreshSession($input: RefreshSessionInput!) {\n    refreshSession(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Logout($input: LogoutInput!) {\n    logout(input: $input) {\n      success\n    }\n  }\n"): (typeof documents)["\n  mutation Logout($input: LogoutInput!) {\n    logout(input: $input) {\n      success\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RequestPasswordReset($input: RequestPasswordResetInput!) {\n    requestPasswordReset(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n"): (typeof documents)["\n  mutation RequestPasswordReset($input: RequestPasswordResetInput!) {\n    requestPasswordReset(input: $input) {\n      email\n      resendCooldownSeconds\n      codeTtlMinutes\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ResetPassword($input: ResetPasswordInput!) {\n    resetPassword(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation ResetPassword($input: ResetPasswordInput!) {\n    resetPassword(input: $input) {\n      accessToken\n      accessTokenExpiresAt\n      refreshToken\n      refreshTokenExpiresAt\n      account {\n        id\n        email\n        username\n        role\n        emailVerified\n        firstName\n        lastName\n        language\n        createdAt\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Me {\n    me {\n      id\n      email\n      username\n      role\n      emailVerified\n      firstName\n      lastName\n      language\n      createdAt\n    }\n  }\n"): (typeof documents)["\n  query Me {\n    me {\n      id\n      email\n      username\n      role\n      emailVerified\n      firstName\n      lastName\n      language\n      createdAt\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ChangePassword($input: ChangePasswordInput!) {\n    changePassword(input: $input) {\n      success\n    }\n  }\n"): (typeof documents)["\n  mutation ChangePassword($input: ChangePasswordInput!) {\n    changePassword(input: $input) {\n      success\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteAccount($input: DeleteAccountInput!) {\n    deleteAccount(input: $input) {\n      success\n    }\n  }\n"): (typeof documents)["\n  mutation DeleteAccount($input: DeleteAccountInput!) {\n    deleteAccount(input: $input) {\n      success\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment UserBadgeFields on UserBadge {\n    isEarned\n    earnedAt\n    month\n    progress {\n      current\n      target\n    }\n    badge {\n      id\n      code\n      name\n      group\n      tier\n      artworkKey\n      rewardPoints\n      description\n      inCollection\n    }\n  }\n"): (typeof documents)["\n  fragment UserBadgeFields on UserBadge {\n    isEarned\n    earnedAt\n    month\n    progress {\n      current\n      target\n    }\n    badge {\n      id\n      code\n      name\n      group\n      tier\n      artworkKey\n      rewardPoints\n      description\n      inCollection\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BadgeCollection($userId: ID!) {\n    badgeCollection(userId: $userId) {\n      earnedCount\n      totalCount\n      isContentHidden\n      hometown {\n        code\n        name\n        artworkKey\n      }\n      badges {\n        ...UserBadgeFields\n      }\n      monthlyBadges {\n        ...UserBadgeFields\n      }\n    }\n  }\n"): (typeof documents)["\n  query BadgeCollection($userId: ID!) {\n    badgeCollection(userId: $userId) {\n      earnedCount\n      totalCount\n      isContentHidden\n      hometown {\n        code\n        name\n        artworkKey\n      }\n      badges {\n        ...UserBadgeFields\n      }\n      monthlyBadges {\n        ...UserBadgeFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BadgeDetail($id: ID!, $userId: ID, $month: String) {\n    badge(id: $id, userId: $userId, month: $month) {\n      isEarned\n      earnedAt\n      month\n      isContentHidden\n      progress {\n        current\n        target\n      }\n      condition {\n        rule\n        target\n        fromHour\n        toHour\n        text\n      }\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n        description\n        inCollection\n      }\n      relatedPlace {\n        id\n        name\n        locality\n        adminArea\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      relatedCity {\n        code\n        name\n      }\n    }\n  }\n"): (typeof documents)["\n  query BadgeDetail($id: ID!, $userId: ID, $month: String) {\n    badge(id: $id, userId: $userId, month: $month) {\n      isEarned\n      earnedAt\n      month\n      isContentHidden\n      progress {\n        current\n        target\n      }\n      condition {\n        rule\n        target\n        fromHour\n        toHour\n        text\n      }\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n        description\n        inCollection\n      }\n      relatedPlace {\n        id\n        name\n        locality\n        adminArea\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      relatedCity {\n        code\n        name\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ChallengeCardFields on ChallengeSummary {\n    id\n    title\n    description\n    ruleType\n    unit\n    current\n    target\n    status\n    startsAt\n    endsAt\n    completedAt\n    remainingSeconds\n    periodMonth\n    rewardPoints\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n"): (typeof documents)["\n  fragment ChallengeCardFields on ChallengeSummary {\n    id\n    title\n    description\n    ruleType\n    unit\n    current\n    target\n    status\n    startsAt\n    endsAt\n    completedAt\n    remainingSeconds\n    periodMonth\n    rewardPoints\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Challenges($section: ChallengeSection!, $first: Int, $after: String) {\n    challenges(section: $section, first: $first, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ChallengeCardFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query Challenges($section: ChallengeSection!, $first: Int, $after: String) {\n    challenges(section: $section, first: $first, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ChallengeCardFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CheckInRules {\n    checkInRules {\n      maxPhotos\n      captionMaxLength\n      maxUploadBytes\n    }\n  }\n"): (typeof documents)["\n  query CheckInRules {\n    checkInRules {\n      maxPhotos\n      captionMaxLength\n      maxUploadBytes\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment BadgeSummaryFields on BadgeSummary {\n    id\n    code\n    name\n    group\n    tier\n    artworkKey\n    rewardPoints\n    description\n  }\n"): (typeof documents)["\n  fragment BadgeSummaryFields on BadgeSummary {\n    id\n    code\n    name\n    group\n    tier\n    artworkKey\n    rewardPoints\n    description\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ChallengeSummaryFields on ChallengeSummary {\n    id\n    title\n    current\n    target\n    status\n    rewardPoints\n    endsAt\n    description\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n"): (typeof documents)["\n  fragment ChallengeSummaryFields on ChallengeSummary {\n    id\n    title\n    current\n    target\n    status\n    rewardPoints\n    endsAt\n    description\n    rewardBadge {\n      ...BadgeSummaryFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CreateCheckIn($input: CreateCheckInInput!) {\n    createCheckIn(input: $input) {\n      isReplay\n      scoringEligible\n      nonScoringReason\n      points {\n        total\n        lines {\n          reason\n          amount\n        }\n      }\n      checkIn {\n        id\n        caption\n        createdAt\n        place {\n          ...PlaceCardFields\n        }\n        photos {\n          id\n          url\n          thumbnailUrl\n          width\n          height\n        }\n      }\n      newBadges {\n        ...BadgeSummaryFields\n      }\n      completedChallenges {\n        ...ChallengeSummaryFields\n      }\n      challengeProgress {\n        ...ChallengeSummaryFields\n      }\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation CreateCheckIn($input: CreateCheckInInput!) {\n    createCheckIn(input: $input) {\n      isReplay\n      scoringEligible\n      nonScoringReason\n      points {\n        total\n        lines {\n          reason\n          amount\n        }\n      }\n      checkIn {\n        id\n        caption\n        createdAt\n        place {\n          ...PlaceCardFields\n        }\n        photos {\n          id\n          url\n          thumbnailUrl\n          width\n          height\n        }\n      }\n      newBadges {\n        ...BadgeSummaryFields\n      }\n      completedChallenges {\n        ...ChallengeSummaryFields\n      }\n      challengeProgress {\n        ...ChallengeSummaryFields\n      }\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CheckInFields on CheckIn {\n    id\n    caption\n    createdAt\n    editedAt\n    viewerCanEdit\n    viewerCanDelete\n    likeCount\n    commentCount\n    viewerHasLiked\n    author {\n      id\n      username\n      firstName\n      lastName\n      avatar {\n        id\n        url\n        thumbnailUrl\n        width\n        height\n      }\n    }\n    place {\n      ...PlaceCardFields\n    }\n    photos {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n  }\n"): (typeof documents)["\n  fragment CheckInFields on CheckIn {\n    id\n    caption\n    createdAt\n    editedAt\n    viewerCanEdit\n    viewerCanDelete\n    likeCount\n    commentCount\n    viewerHasLiked\n    author {\n      id\n      username\n      firstName\n      lastName\n      avatar {\n        id\n        url\n        thumbnailUrl\n        width\n        height\n      }\n    }\n    place {\n      ...PlaceCardFields\n    }\n    photos {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CheckIn($id: ID!) {\n    checkIn(id: $id) {\n      ...CheckInFields\n    }\n  }\n"): (typeof documents)["\n  query CheckIn($id: ID!) {\n    checkIn(id: $id) {\n      ...CheckInFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UserCheckIns($userId: ID!, $after: String) {\n    userCheckIns(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query UserCheckIns($userId: ID!, $after: String) {\n    userCheckIns(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateCheckIn($input: UpdateCheckInInput!) {\n    updateCheckIn(input: $input) {\n      checkIn {\n        ...CheckInFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation UpdateCheckIn($input: UpdateCheckInInput!) {\n    updateCheckIn(input: $input) {\n      checkIn {\n        ...CheckInFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteCheckIn($input: DeleteCheckInInput!) {\n    deleteCheckIn(input: $input) {\n      success\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation DeleteCheckIn($input: DeleteCheckInInput!) {\n    deleteCheckIn(input: $input) {\n      success\n      user {\n        ...ProfileFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query City($code: String!) {\n    city(code: $code) {\n      code\n      name\n      provinceCode\n      countryCode\n      placesCount\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      placeGroups {\n        group\n        placesCount\n      }\n    }\n  }\n"): (typeof documents)["\n  query City($code: String!) {\n    city(code: $code) {\n      code\n      name\n      provinceCode\n      countryCode\n      placesCount\n      badge {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      placeGroups {\n        group\n        placesCount\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CityPlaces($code: String!, $group: CityPlaceGroup!, $after: String) {\n    city(code: $code) {\n      code\n      places(group: $group, after: $after) {\n        edges {\n          cursor\n          node {\n            ...PlaceCardFields\n          }\n        }\n        pageInfo {\n          hasNextPage\n          endCursor\n        }\n      }\n    }\n  }\n"): (typeof documents)["\n  query CityPlaces($code: String!, $group: CityPlaceGroup!, $after: String) {\n    city(code: $code) {\n      code\n      places(group: $group, after: $after) {\n        edges {\n          cursor\n          node {\n            ...PlaceCardFields\n          }\n        }\n        pageInfo {\n          hasNextPage\n          endCursor\n        }\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ExplorePlaceFields on ExplorePlace {\n    distanceMeters\n    recentCheckInCount\n    place {\n      ...PlaceCardFields\n    }\n  }\n"): (typeof documents)["\n  fragment ExplorePlaceFields on ExplorePlace {\n    distanceMeters\n    recentCheckInCount\n    place {\n      ...PlaceCardFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExploreSections($position: PositionInput) {\n    exploreSections(position: $position) {\n      kind\n      hasMore\n      places {\n        ...ExplorePlaceFields\n      }\n    }\n  }\n"): (typeof documents)["\n  query ExploreSections($position: PositionInput) {\n    exploreSections(position: $position) {\n      kind\n      hasMore\n      places {\n        ...ExplorePlaceFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query ExploreSection($kind: ExploreSectionKind!, $position: PositionInput, $after: String) {\n    exploreSection(kind: $kind, position: $position, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ExplorePlaceFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query ExploreSection($kind: ExploreSectionKind!, $position: PositionInput, $after: String) {\n    exploreSection(kind: $kind, position: $position, after: $after) {\n      edges {\n        cursor\n        node {\n          ...ExplorePlaceFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query HomeFeed($after: String) {\n    homeFeed(after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query HomeFeed($after: String) {\n    homeFeed(after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Leaderboard(\n    $audience: LeaderboardAudience!\n    $period: LeaderboardPeriod!\n    $first: Int\n    $after: String\n  ) {\n    leaderboard(audience: $audience, period: $period, first: $first, after: $after) {\n      audience\n      period\n      month\n      edges {\n        cursor\n        node {\n          rank\n          points\n          user {\n            ...UserRowFields\n          }\n          specialBadge {\n            ...UserBadgeFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n      viewer {\n        isRanked\n        rank\n        points\n        specialBadge {\n          ...UserBadgeFields\n        }\n      }\n    }\n  }\n"): (typeof documents)["\n  query Leaderboard(\n    $audience: LeaderboardAudience!\n    $period: LeaderboardPeriod!\n    $first: Int\n    $after: String\n  ) {\n    leaderboard(audience: $audience, period: $period, first: $first, after: $after) {\n      audience\n      period\n      month\n      edges {\n        cursor\n        node {\n          rank\n          points\n          user {\n            ...UserRowFields\n          }\n          specialBadge {\n            ...UserBadgeFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n      viewer {\n        isRanked\n        rank\n        points\n        specialBadge {\n          ...UserBadgeFields\n        }\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query VisitMap($userId: ID!) {\n    user(id: $userId) {\n      id\n      isContentHidden\n    }\n    visitedPlaces(userId: $userId) {\n      placeId\n      name\n      category\n      latitude\n      longitude\n      visitCount\n      firstVisitAt\n      lastVisitAt\n    }\n    visitedRegions(userId: $userId) {\n      cities {\n        key\n        name\n        provinceCode\n        countryCode\n        placesCount\n        lastVisitAt\n      }\n      countries {\n        countryCode\n        name\n        placesCount\n        lastVisitAt\n      }\n    }\n  }\n"): (typeof documents)["\n  query VisitMap($userId: ID!) {\n    user(id: $userId) {\n      id\n      isContentHidden\n    }\n    visitedPlaces(userId: $userId) {\n      placeId\n      name\n      category\n      latitude\n      longitude\n      visitCount\n      firstVisitAt\n      lastVisitAt\n    }\n    visitedRegions(userId: $userId) {\n      cities {\n        key\n        name\n        provinceCode\n        countryCode\n        placesCount\n        lastVisitAt\n      }\n      countries {\n        countryCode\n        name\n        placesCount\n        lastVisitAt\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UserPlaceCheckIns($userId: ID!, $placeId: ID!, $after: String) {\n    userCheckIns(userId: $userId, placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query UserPlaceCheckIns($userId: ID!, $placeId: ID!, $after: String) {\n    userCheckIns(userId: $userId, placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment NotificationFields on Notification {\n    id\n    type\n    target\n    createdAt\n    readAt\n    isRead\n    month\n    actor {\n      ...UserRowFields\n    }\n    checkIn {\n      id\n      place {\n        id\n        name\n      }\n    }\n    comment {\n      id\n    }\n    badge {\n      id\n      name\n    }\n    challenge {\n      id\n      title\n    }\n  }\n"): (typeof documents)["\n  fragment NotificationFields on Notification {\n    id\n    type\n    target\n    createdAt\n    readAt\n    isRead\n    month\n    actor {\n      ...UserRowFields\n    }\n    checkIn {\n      id\n      place {\n        id\n        name\n      }\n    }\n    comment {\n      id\n    }\n    badge {\n      id\n      name\n    }\n    challenge {\n      id\n      title\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Notifications($after: String) {\n    notifications(first: 20, after: $after) {\n      edges {\n        cursor\n        node {\n          ...NotificationFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query Notifications($after: String) {\n    notifications(first: 20, after: $after) {\n      edges {\n        cursor\n        node {\n          ...NotificationFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Notification($id: ID!) {\n    notification(id: $id) {\n      ...NotificationFields\n    }\n  }\n"): (typeof documents)["\n  query Notification($id: ID!) {\n    notification(id: $id) {\n      ...NotificationFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UnreadNotificationCount {\n    unreadNotificationCount\n  }\n"): (typeof documents)["\n  query UnreadNotificationCount {\n    unreadNotificationCount\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation MarkNotificationRead($input: MarkNotificationReadInput!) {\n    markNotificationRead(input: $input) {\n      notification {\n        id\n        readAt\n        isRead\n      }\n      unreadCount\n    }\n  }\n"): (typeof documents)["\n  mutation MarkNotificationRead($input: MarkNotificationReadInput!) {\n    markNotificationRead(input: $input) {\n      notification {\n        id\n        readAt\n        isRead\n      }\n      unreadCount\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation MarkAllNotificationsRead {\n    markAllNotificationsRead {\n      unreadCount\n    }\n  }\n"): (typeof documents)["\n  mutation MarkAllNotificationsRead {\n    markAllNotificationsRead {\n      unreadCount\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RegisterPushToken($input: RegisterPushTokenInput!) {\n    registerPushToken(input: $input) {\n      success\n    }\n  }\n"): (typeof documents)["\n  mutation RegisterPushToken($input: RegisterPushTokenInput!) {\n    registerPushToken(input: $input) {\n      success\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UnregisterPushToken($input: UnregisterPushTokenInput!) {\n    unregisterPushToken(input: $input) {\n      success\n    }\n  }\n"): (typeof documents)["\n  mutation UnregisterPushToken($input: UnregisterPushTokenInput!) {\n    unregisterPushToken(input: $input) {\n      success\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment PlaceCardFields on Place {\n    id\n    name\n    address\n    locality\n    adminArea\n    countryCode\n    latitude\n    longitude\n    category {\n      code\n      name\n      iconKey\n    }\n  }\n"): (typeof documents)["\n  fragment PlaceCardFields on Place {\n    id\n    name\n    address\n    locality\n    adminArea\n    countryCode\n    latitude\n    longitude\n    category {\n      code\n      name\n      iconKey\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NearbyPlaces($position: PositionInput!, $query: String) {\n    nearbyPlaces(position: $position, query: $query) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n"): (typeof documents)["\n  query NearbyPlaces($position: PositionInput!, $query: String) {\n    nearbyPlaces(position: $position, query: $query) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PlaceCard($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n    }\n  }\n"): (typeof documents)["\n  query PlaceCard($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PlaceDetail($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n      provinceCode\n      photo {\n        url\n        attribution\n      }\n      grantsBadge\n      obtainableBadges {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      viewerVisitCount\n      viewerFirstVisitAt\n      viewerLastVisitAt\n    }\n  }\n"): (typeof documents)["\n  query PlaceDetail($id: ID!) {\n    place(id: $id) {\n      ...PlaceCardFields\n      provinceCode\n      photo {\n        url\n        attribution\n      }\n      grantsBadge\n      obtainableBadges {\n        id\n        code\n        name\n        group\n        tier\n        artworkKey\n        rewardPoints\n      }\n      viewerVisitCount\n      viewerFirstVisitAt\n      viewerLastVisitAt\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query PlaceCheckIns($placeId: ID!, $after: String) {\n    placeCheckIns(placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query PlaceCheckIns($placeId: ID!, $after: String) {\n    placeCheckIns(placeId: $placeId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CheckInFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment ProfileFields on User {\n    id\n    username\n    firstName\n    lastName\n    bio\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    cover {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    isPrivate\n    hometown {\n      code\n      name\n      artworkKey\n    }\n    followersCount\n    followingCount\n    uniquePlacesCount\n    checkInsCount\n    earnedBadgesCount\n    totalPoints\n    socialLinks {\n      platform\n      url\n    }\n    viewerRelationship\n    isContentHidden\n  }\n"): (typeof documents)["\n  fragment ProfileFields on User {\n    id\n    username\n    firstName\n    lastName\n    bio\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    cover {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    isPrivate\n    hometown {\n      code\n      name\n      artworkKey\n    }\n    followersCount\n    followingCount\n    uniquePlacesCount\n    checkInsCount\n    earnedBadgesCount\n    totalPoints\n    socialLinks {\n      platform\n      url\n    }\n    viewerRelationship\n    isContentHidden\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment AccountFields on Account {\n    id\n    email\n    username\n    role\n    emailVerified\n    firstName\n    lastName\n    language\n    createdAt\n  }\n"): (typeof documents)["\n  fragment AccountFields on Account {\n    id\n    email\n    username\n    role\n    emailVerified\n    firstName\n    lastName\n    language\n    createdAt\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query OwnProfile {\n    me {\n      ...AccountFields\n      profile {\n        ...ProfileFields\n      }\n    }\n  }\n"): (typeof documents)["\n  query OwnProfile {\n    me {\n      ...AccountFields\n      profile {\n        ...ProfileFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Provinces {\n    provinces {\n      code\n      name\n      artworkKey\n    }\n  }\n"): (typeof documents)["\n  query Provinces {\n    provinces {\n      code\n      name\n      artworkKey\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateProfile($input: UpdateProfileInput!) {\n    updateProfile(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation UpdateProfile($input: UpdateProfileInput!) {\n    updateProfile(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetProfilePrivacy($input: SetProfilePrivacyInput!) {\n    setProfilePrivacy(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation SetProfilePrivacy($input: SetProfilePrivacyInput!) {\n    setProfilePrivacy(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetHometown($input: SetHometownInput!) {\n    setHometown(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation SetHometown($input: SetHometownInput!) {\n    setHometown(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetSocialLinks($input: SetSocialLinksInput!) {\n    setSocialLinks(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation SetSocialLinks($input: SetSocialLinksInput!) {\n    setSocialLinks(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SetLanguage($input: SetLanguageInput!) {\n    setLanguage(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation SetLanguage($input: SetLanguageInput!) {\n    setLanguage(input: $input) {\n      user {\n        ...ProfileFields\n      }\n      account {\n        ...AccountFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment BlockTestCounts on User {\n    id\n    followersCount\n    followingCount\n  }\n"): (typeof documents)["\n  fragment BlockTestCounts on User {\n    id\n    followersCount\n    followingCount\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment BlockPayloadFields on BlockPayload {\n    userId\n    isBlocked\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n"): (typeof documents)["\n  fragment BlockPayloadFields on BlockPayload {\n    userId\n    isBlocked\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation BlockUser($input: BlockUserInput!) {\n    blockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation BlockUser($input: BlockUserInput!) {\n    blockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UnblockUser($input: UnblockUserInput!) {\n    unblockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation UnblockUser($input: UnblockUserInput!) {\n    unblockUser(input: $input) {\n      ...BlockPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query BlockedUsers($after: String) {\n    blockedUsers(after: $after) {\n      edges {\n        cursor\n        node {\n          id\n          username\n          firstName\n          lastName\n          avatar {\n            id\n            url\n            thumbnailUrl\n            width\n            height\n          }\n          blockedAt\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query BlockedUsers($after: String) {\n    blockedUsers(after: $after) {\n      edges {\n        cursor\n        node {\n          id\n          username\n          firstName\n          lastName\n          avatar {\n            id\n            url\n            thumbnailUrl\n            width\n            height\n          }\n          blockedAt\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation ReportContent($input: ReportContentInput!) {\n    reportContent(input: $input) {\n      reportId\n      status\n      alreadyReported\n    }\n  }\n"): (typeof documents)["\n  mutation ReportContent($input: ReportContentInput!) {\n    reportContent(input: $input) {\n      reportId\n      status\n      alreadyReported\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchUsers($text: String!, $after: String) {\n    searchUsers(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query SearchUsers($text: String!, $after: String) {\n    searchUsers(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CityRowFields on City {\n    code\n    name\n    countryCode\n    placesCount\n  }\n"): (typeof documents)["\n  fragment CityRowFields on City {\n    code\n    name\n    countryCode\n    placesCount\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchCities($text: String!, $after: String) {\n    searchCities(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CityRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query SearchCities($text: String!, $after: String) {\n    searchCities(text: $text, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CityRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query SearchPlaces($text: String!) {\n    searchPlaces(text: $text) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n"): (typeof documents)["\n  query SearchPlaces($text: String!) {\n    searchPlaces(text: $text) {\n      distanceMeters\n      place {\n        ...PlaceCardFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query NotificationPreferences {\n    notificationPreferences {\n      type\n      pushEnabled\n    }\n  }\n"): (typeof documents)["\n  query NotificationPreferences {\n    notificationPreferences {\n      type\n      pushEnabled\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UpdateNotificationPreference($input: UpdateNotificationPreferenceInput!) {\n    updateNotificationPreference(input: $input) {\n      preferences {\n        type\n        pushEnabled\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation UpdateNotificationPreference($input: UpdateNotificationPreferenceInput!) {\n    updateNotificationPreference(input: $input) {\n      preferences {\n        type\n        pushEnabled\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query StaticPage($slug: StaticPageSlug!) {\n    staticPage(slug: $slug) {\n      slug\n      title\n      body\n      updatedAt\n    }\n  }\n"): (typeof documents)["\n  query StaticPage($slug: StaticPageSlug!) {\n    staticPage(slug: $slug) {\n      slug\n      title\n      body\n      updatedAt\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation SendFeedback($input: SendFeedbackInput!) {\n    sendFeedback(input: $input) {\n      success\n    }\n  }\n"): (typeof documents)["\n  mutation SendFeedback($input: SendFeedbackInput!) {\n    sendFeedback(input: $input) {\n      success\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment FollowStateFields on User {\n    id\n    viewerRelationship\n    followsViewer\n    hasRequestedViewer\n    isContentHidden\n    followersCount\n    followingCount\n  }\n"): (typeof documents)["\n  fragment FollowStateFields on User {\n    id\n    viewerRelationship\n    followsViewer\n    hasRequestedViewer\n    isContentHidden\n    followersCount\n    followingCount\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment RelationshipField on User {\n    id\n    viewerRelationship\n  }\n"): (typeof documents)["\n  fragment RelationshipField on User {\n    id\n    viewerRelationship\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment FollowPayloadFields on FollowPayload {\n    user {\n      ...FollowStateFields\n    }\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n"): (typeof documents)["\n  fragment FollowPayloadFields on FollowPayload {\n    user {\n      ...FollowStateFields\n    }\n    viewer {\n      id\n      followersCount\n      followingCount\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UserProfile($userId: ID!) {\n    user(id: $userId) {\n      ...ProfileFields\n      ...FollowStateFields\n    }\n  }\n"): (typeof documents)["\n  query UserProfile($userId: ID!) {\n    user(id: $userId) {\n      ...ProfileFields\n      ...FollowStateFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Follow($input: FollowInput!) {\n    follow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation Follow($input: FollowInput!) {\n    follow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation Unfollow($input: UnfollowInput!) {\n    unfollow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation Unfollow($input: UnfollowInput!) {\n    unfollow(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RemoveFollower($input: RemoveFollowerInput!) {\n    removeFollower(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation RemoveFollower($input: RemoveFollowerInput!) {\n    removeFollower(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation CancelFollowRequest($input: CancelFollowRequestInput!) {\n    cancelFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation CancelFollowRequest($input: CancelFollowRequestInput!) {\n    cancelFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AcceptFollowRequest($input: AcceptFollowRequestInput!) {\n    acceptFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation AcceptFollowRequest($input: AcceptFollowRequestInput!) {\n    acceptFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation RejectFollowRequest($input: RejectFollowRequestInput!) {\n    rejectFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"): (typeof documents)["\n  mutation RejectFollowRequest($input: RejectFollowRequestInput!) {\n    rejectFollowRequest(input: $input) {\n      ...FollowPayloadFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Followers($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    followers(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query Followers($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    followers(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Following($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    following(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query Following($userId: ID!, $after: String) {\n    user(id: $userId) {\n      id\n      viewerRelationship\n      isContentHidden\n    }\n    following(userId: $userId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query IncomingFollowRequests($after: String) {\n    incomingFollowRequests(after: $after) {\n      edges {\n        cursor\n        node {\n          createdAt\n          user {\n            ...UserRowFields\n            ...FollowStateFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query IncomingFollowRequests($after: String) {\n    incomingFollowRequests(after: $after) {\n      edges {\n        cursor\n        node {\n          createdAt\n          user {\n            ...UserRowFields\n            ...FollowStateFields\n          }\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query IncomingFollowRequestCount {\n    incomingFollowRequestCount\n  }\n"): (typeof documents)["\n  query IncomingFollowRequestCount {\n    incomingFollowRequestCount\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CheckInSocialFields on CheckIn {\n    id\n    likeCount\n    commentCount\n    viewerHasLiked\n  }\n"): (typeof documents)["\n  fragment CheckInSocialFields on CheckIn {\n    id\n    likeCount\n    commentCount\n    viewerHasLiked\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation LikeCheckIn($input: LikeCheckInInput!) {\n    likeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation LikeCheckIn($input: LikeCheckInInput!) {\n    likeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation UnlikeCheckIn($input: UnlikeCheckInInput!) {\n    unlikeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation UnlikeCheckIn($input: UnlikeCheckInInput!) {\n    unlikeCheckIn(input: $input) {\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment UserRowFields on User {\n    id\n    username\n    firstName\n    lastName\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    viewerRelationship\n    followsViewer\n  }\n"): (typeof documents)["\n  fragment UserRowFields on User {\n    id\n    username\n    firstName\n    lastName\n    avatar {\n      id\n      url\n      thumbnailUrl\n      width\n      height\n    }\n    viewerRelationship\n    followsViewer\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CheckInLikers($checkInId: ID!, $after: String) {\n    checkInLikers(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query CheckInLikers($checkInId: ID!, $after: String) {\n    checkInLikers(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...UserRowFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  fragment CommentFields on Comment {\n    id\n    checkInId\n    body\n    createdAt\n    viewerCanDelete\n    author {\n      ...UserRowFields\n    }\n  }\n"): (typeof documents)["\n  fragment CommentFields on Comment {\n    id\n    checkInId\n    body\n    createdAt\n    viewerCanDelete\n    author {\n      ...UserRowFields\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Comments($checkInId: ID!, $after: String) {\n    comments(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CommentFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"): (typeof documents)["\n  query Comments($checkInId: ID!, $after: String) {\n    comments(checkInId: $checkInId, after: $after) {\n      edges {\n        cursor\n        node {\n          ...CommentFields\n        }\n      }\n      pageInfo {\n        hasNextPage\n        endCursor\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query CommentRules {\n    commentRules {\n      maxLength\n    }\n  }\n"): (typeof documents)["\n  query CommentRules {\n    commentRules {\n      maxLength\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation AddComment($input: AddCommentInput!) {\n    addComment(input: $input) {\n      comment {\n        ...CommentFields\n      }\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation AddComment($input: AddCommentInput!) {\n    addComment(input: $input) {\n      comment {\n        ...CommentFields\n      }\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  mutation DeleteComment($input: DeleteCommentInput!) {\n    deleteComment(input: $input) {\n      success\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"): (typeof documents)["\n  mutation DeleteComment($input: DeleteCommentInput!) {\n    deleteComment(input: $input) {\n      success\n      checkIn {\n        ...CheckInSocialFields\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query UserStatistics($userId: ID!) {\n    userStatistics(userId: $userId) {\n      totalCheckIns\n      uniquePlaces\n      citiesVisited\n      countriesVisited\n      totalPoints\n      monthlyPoints\n      month\n      badgesEarned\n      challengesCompleted\n      longestStreakDays\n      mostVisitedPlace {\n        visitCount\n        place {\n          id\n          name\n        }\n      }\n      mostVisitedCity {\n        key\n        name\n        provinceCode\n        countryCode\n        visitCount\n      }\n      categoryDistribution {\n        placesCount\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      provinces {\n        visited\n        total\n        visitedCodes\n      }\n    }\n  }\n"): (typeof documents)["\n  query UserStatistics($userId: ID!) {\n    userStatistics(userId: $userId) {\n      totalCheckIns\n      uniquePlaces\n      citiesVisited\n      countriesVisited\n      totalPoints\n      monthlyPoints\n      month\n      badgesEarned\n      challengesCompleted\n      longestStreakDays\n      mostVisitedPlace {\n        visitCount\n        place {\n          id\n          name\n        }\n      }\n      mostVisitedCity {\n        key\n        name\n        provinceCode\n        countryCode\n        visitCount\n      }\n      categoryDistribution {\n        placesCount\n        category {\n          code\n          name\n          iconKey\n        }\n      }\n      provinces {\n        visited\n        total\n        visitedCodes\n      }\n    }\n  }\n"];
/**
 * The graphql function is used to parse GraphQL queries into a document that can be used by GraphQL clients.
 */
export function graphql(source: "\n  query Ping {\n    ping\n    appInfo {\n      serverVersion\n    }\n  }\n"): (typeof documents)["\n  query Ping {\n    ping\n    appInfo {\n      serverVersion\n    }\n  }\n"];

export function graphql(source: string) {
  return (documents as any)[source] ?? {};
}

export type DocumentType<TDocumentNode extends DocumentNode<any, any>> = TDocumentNode extends DocumentNode<  infer TType,  any>  ? TType  : never;