import { useTranslation } from 'react-i18next';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';

/** Placeholders of P1-03; P2-04 and P2-05 build the real forms behind the same routes. */

export function SignInScreen() {
  const { t } = useTranslation();
  return (
    <PlaceholderScreen
      id="signIn"
      icon="login"
      actions={[
        { label: t('authLinks.toRegister'), href: routes.register, variant: 'secondary' },
        { label: t('authLinks.toForgot'), href: routes.forgotPassword },
      ]}
    />
  );
}

export function RegisterScreen() {
  const { t } = useTranslation();
  return (
    <PlaceholderScreen
      id="register"
      icon="account-plus-outline"
      actions={[{ label: t('authLinks.toSignIn'), href: routes.signIn, variant: 'secondary' }]}
    />
  );
}

export function VerifyEmailScreen() {
  return <PlaceholderScreen id="verifyEmail" icon="email-check-outline" />;
}

export function ForgotPasswordScreen() {
  const { t } = useTranslation();
  return (
    <PlaceholderScreen
      id="forgotPassword"
      icon="lock-reset"
      actions={[{ label: t('authLinks.toSignIn'), href: routes.signIn, variant: 'secondary' }]}
    />
  );
}

export function ResetPasswordScreen() {
  const { t } = useTranslation();
  return (
    <PlaceholderScreen
      id="resetPassword"
      icon="lock-check-outline"
      actions={[{ label: t('authLinks.toSignIn'), href: routes.signIn, variant: 'secondary' }]}
    />
  );
}
