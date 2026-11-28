import { graphql } from '@/graphql';

export const NotificationPreferencesDocument = graphql(`
  query NotificationPreferences {
    notificationPreferences {
      type
      pushEnabled
    }
  }
`);

export const UpdateNotificationPreferenceDocument = graphql(`
  mutation UpdateNotificationPreference($input: UpdateNotificationPreferenceInput!) {
    updateNotificationPreference(input: $input) {
      preferences {
        type
        pushEnabled
      }
    }
  }
`);

export const StaticPageDocument = graphql(`
  query StaticPage($slug: StaticPageSlug!) {
    staticPage(slug: $slug) {
      slug
      title
      body
      updatedAt
    }
  }
`);

export const SendFeedbackDocument = graphql(`
  mutation SendFeedback($input: SendFeedbackInput!) {
    sendFeedback(input: $input) {
      success
    }
  }
`);
