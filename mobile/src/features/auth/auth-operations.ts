import { graphql } from '@/graphql';

export const RegisterDocument = graphql(`
  mutation Register($input: RegisterInput!) {
    register(input: $input) {
      email
      resendCooldownSeconds
      codeTtlMinutes
    }
  }
`);

export const VerifyEmailDocument = graphql(`
  mutation VerifyEmail($input: VerifyEmailInput!) {
    verifyEmail(input: $input) {
      accessToken
      accessTokenExpiresAt
      refreshToken
      refreshTokenExpiresAt
      account {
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
    }
  }
`);

export const ResendVerificationCodeDocument = graphql(`
  mutation ResendVerificationCode($input: ResendVerificationCodeInput!) {
    resendVerificationCode(input: $input) {
      email
      resendCooldownSeconds
      codeTtlMinutes
    }
  }
`);

export const LoginDocument = graphql(`
  mutation Login($input: LoginInput!) {
    login(input: $input) {
      accessToken
      accessTokenExpiresAt
      refreshToken
      refreshTokenExpiresAt
      account {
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
    }
  }
`);

export const RefreshSessionDocument = graphql(`
  mutation RefreshSession($input: RefreshSessionInput!) {
    refreshSession(input: $input) {
      accessToken
      accessTokenExpiresAt
      refreshToken
      refreshTokenExpiresAt
      account {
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
    }
  }
`);

export const LogoutDocument = graphql(`
  mutation Logout($input: LogoutInput!) {
    logout(input: $input) {
      success
    }
  }
`);

export const RequestPasswordResetDocument = graphql(`
  mutation RequestPasswordReset($input: RequestPasswordResetInput!) {
    requestPasswordReset(input: $input) {
      email
      resendCooldownSeconds
      codeTtlMinutes
    }
  }
`);

export const ResetPasswordDocument = graphql(`
  mutation ResetPassword($input: ResetPasswordInput!) {
    resetPassword(input: $input) {
      accessToken
      accessTokenExpiresAt
      refreshToken
      refreshTokenExpiresAt
      account {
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
    }
  }
`);

export const MeDocument = graphql(`
  query Me {
    me {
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
  }
`);

export const ChangePasswordDocument = graphql(`
  mutation ChangePassword($input: ChangePasswordInput!) {
    changePassword(input: $input) {
      success
    }
  }
`);

export const DeleteAccountDocument = graphql(`
  mutation DeleteAccount($input: DeleteAccountInput!) {
    deleteAccount(input: $input) {
      success
    }
  }
`);
