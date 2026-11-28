import { graphql } from '@/graphql';

/** Fields every profile operation selects, so one cache entry per user stays complete. */
export const ProfileFieldsFragment = graphql(`
  fragment ProfileFields on User {
    id
    username
    firstName
    lastName
    bio
    avatar {
      id
      url
      thumbnailUrl
      width
      height
    }
    cover {
      id
      url
      thumbnailUrl
      width
      height
    }
    isPrivate
    hometown {
      code
      name
      artworkKey
    }
    followersCount
    followingCount
    uniquePlacesCount
    checkInsCount
    earnedBadgesCount
    totalPoints
    socialLinks {
      platform
      url
    }
    viewerRelationship
    isContentHidden
  }
`);

export const AccountFieldsFragment = graphql(`
  fragment AccountFields on Account {
    id
    email
    username
    role
    emailVerified
    firstName
    lastName
    language
    createdAt
  }
`);

/** The signed-in account with its own profile (own profile, edit profile, settings). */
export const OwnProfileDocument = graphql(`
  query OwnProfile {
    me {
      ...AccountFields
      profile {
        ...ProfileFields
      }
    }
  }
`);

export const ProvincesDocument = graphql(`
  query Provinces {
    provinces {
      code
      name
      artworkKey
    }
  }
`);

/** Every profile mutation answers with the user and the account, so the cache refreshes both. */
export const UpdateProfileDocument = graphql(`
  mutation UpdateProfile($input: UpdateProfileInput!) {
    updateProfile(input: $input) {
      user {
        ...ProfileFields
      }
      account {
        ...AccountFields
      }
    }
  }
`);

export const SetProfilePrivacyDocument = graphql(`
  mutation SetProfilePrivacy($input: SetProfilePrivacyInput!) {
    setProfilePrivacy(input: $input) {
      user {
        ...ProfileFields
      }
      account {
        ...AccountFields
      }
    }
  }
`);

export const SetHometownDocument = graphql(`
  mutation SetHometown($input: SetHometownInput!) {
    setHometown(input: $input) {
      user {
        ...ProfileFields
      }
      account {
        ...AccountFields
      }
    }
  }
`);

export const SetSocialLinksDocument = graphql(`
  mutation SetSocialLinks($input: SetSocialLinksInput!) {
    setSocialLinks(input: $input) {
      user {
        ...ProfileFields
      }
      account {
        ...AccountFields
      }
    }
  }
`);

export const SetLanguageDocument = graphql(`
  mutation SetLanguage($input: SetLanguageInput!) {
    setLanguage(input: $input) {
      user {
        ...ProfileFields
      }
      account {
        ...AccountFields
      }
    }
  }
`);
