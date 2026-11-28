import { zodResolver } from '@hookform/resolvers/zod';
import { router, useLocalSearchParams } from 'expo-router';
import { useRef, useState } from 'react';
import {
  useForm,
  useWatch,
  type FieldValues,
  type Path,
  type UseFormSetError,
} from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { normalizeError, useErrorMessage } from '@/lib/api';
import { routes } from '@/lib/routes';
import { Button, FormField, Text, useTheme } from '@/ui';

import { AuthFormScreen, FormBanner, ResendCode } from './auth-form-parts';
import { useAuth } from './auth-provider';
import {
  forgotPasswordSchema,
  loginSchema,
  looksLikeEmail,
  registerSchema,
  resetPasswordSchema,
  sanitizeCode,
  verifyEmailSchema,
  type ForgotPasswordForm,
  type LoginForm,
  type RegisterForm,
  type ResetPasswordForm,
  type VerifyEmailForm,
} from './auth-schemas';
import { mapSubmitError } from './submit-errors';

/**
 * Submit handling shared by the forms: one request at a time, field errors on their fields,
 * everything else in the banner, values kept so the user can retry.
 */
function useSubmit<TValues extends FieldValues>(
  setError: UseFormSetError<TValues>,
  fieldNames: readonly string[],
) {
  const message = useErrorMessage();
  const [busy, setBusy] = useState(false);
  const [banner, setBanner] = useState<string | null>(null);
  const [lastCode, setLastCode] = useState<string | null>(null);
  const inFlight = useRef(false);

  async function run(action: () => Promise<void>, onError?: (error: unknown) => boolean) {
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setBanner(null);
    setLastCode(null);
    try {
      await action();
    } catch (error) {
      if (onError?.(error)) return;
      const mapped = mapSubmitError(error, fieldNames);
      for (const [field, key] of Object.entries(mapped.fields)) {
        setError(field as Path<TValues>, { type: 'server', message: key });
      }
      if (mapped.banner) {
        setBanner(message(error));
        setLastCode(normalizeError(error).code);
      }
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  return { run, busy, banner, lastCode };
}

function Footer({
  prompt,
  label,
  to,
}: {
  prompt: string;
  label: string;
  to: 'signIn' | 'register';
}) {
  return (
    <>
      <Text variant="body" color="textSecondary">
        {prompt}
      </Text>
      <Button
        label={label}
        variant="ghost"
        onPress={() => router.replace(to === 'signIn' ? routes.signIn : routes.register)}
      />
    </>
  );
}

export function SignInScreen() {
  const { t } = useTranslation();
  const auth = useAuth();
  const { control, handleSubmit, setError, getValues } = useForm<LoginForm>({
    resolver: zodResolver(loginSchema),
    mode: 'onTouched',
    defaultValues: { login: '', password: '' },
  });
  const { run, busy, banner } = useSubmit(setError, ['login', 'password']);

  const submit = handleSubmit((values) =>
    run(
      () => auth.login(values.login.trim(), values.password),
      (error) => {
        const { code, details } = normalizeError(error);
        if (code !== 'EMAIL_NOT_VERIFIED') return false;
        // The server does not echo the address; a typed email is used, otherwise Verify asks.
        const typed = getValues('login').trim();
        const known =
          typeof details.email === 'string' ? details.email : looksLikeEmail(typed) ? typed : '';
        router.push(known ? routes.verifyEmailFor(known) : routes.verifyEmail);
        return true;
      },
    ),
  );

  return (
    <AuthFormScreen
      testID="screen-signIn"
      title={t('auth.signIn.title')}
      subtitle={t('auth.signIn.subtitle')}
      footer={
        <Footer
          prompt={t('auth.signIn.noAccount')}
          label={t('authLinks.toRegister')}
          to="register"
        />
      }
    >
      <FormField
        control={control}
        name="login"
        label={t('auth.fields.login')}
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="username"
        textContentType="username"
        keyboardType="email-address"
        returnKeyType="next"
      />
      <FormField
        control={control}
        name="password"
        label={t('auth.fields.password')}
        secure
        autoCapitalize="none"
        autoComplete="current-password"
        textContentType="password"
        returnKeyType="go"
        onSubmitEditing={() => void submit()}
      />
      <View style={{ alignItems: 'flex-end' }}>
        <Button
          label={t('authLinks.toForgot')}
          variant="ghost"
          size="sm"
          onPress={() => router.push(routes.forgotPassword)}
        />
      </View>
      <FormBanner message={banner} />
      <Button
        testID="submit"
        label={t('auth.signIn.submit')}
        size="lg"
        fullWidth
        loading={busy}
        onPress={() => void submit()}
      />
    </AuthFormScreen>
  );
}

export function RegisterScreen() {
  const { t } = useTranslation();
  const auth = useAuth();
  const { control, handleSubmit, setError, trigger, getValues, formState } = useForm<RegisterForm>({
    resolver: zodResolver(registerSchema),
    mode: 'onTouched',
    defaultValues: {
      firstName: '',
      lastName: '',
      username: '',
      email: '',
      password: '',
      passwordConfirmation: '',
    },
  });
  const { run, busy, banner } = useSubmit(setError, [
    'firstName',
    'lastName',
    'username',
    'email',
    'password',
    'passwordConfirmation',
  ]);

  const submit = handleSubmit((values) =>
    run(async () => {
      const sent = await auth.register({
        ...values,
        firstName: values.firstName.trim(),
        lastName: values.lastName.trim(),
        username: values.username.trim().toLowerCase(),
        email: values.email.trim(),
      });
      router.push(routes.verifyEmailFor(sent.email));
    }),
  );

  return (
    <AuthFormScreen
      testID="screen-register"
      title={t('auth.register.title')}
      subtitle={t('auth.register.subtitle')}
      footer={
        <Footer
          prompt={t('auth.register.haveAccount')}
          label={t('authLinks.toSignIn')}
          to="signIn"
        />
      }
    >
      <FormField
        control={control}
        name="firstName"
        label={t('auth.fields.firstName')}
        autoComplete="given-name"
        textContentType="givenName"
        autoCapitalize="words"
        returnKeyType="next"
      />
      <FormField
        control={control}
        name="lastName"
        label={t('auth.fields.lastName')}
        autoComplete="family-name"
        textContentType="familyName"
        autoCapitalize="words"
        returnKeyType="next"
      />
      <FormField
        control={control}
        name="username"
        label={t('auth.fields.username')}
        helper={t('auth.fields.usernameHelper')}
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="username-new"
        textContentType="username"
        returnKeyType="next"
      />
      <FormField
        control={control}
        name="email"
        label={t('auth.fields.email')}
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="email"
        textContentType="emailAddress"
        keyboardType="email-address"
        returnKeyType="next"
      />
      <FormField
        control={control}
        name="password"
        label={t('auth.fields.password')}
        helper={t('auth.fields.passwordHelper')}
        secure
        autoCapitalize="none"
        autoComplete="new-password"
        textContentType="newPassword"
        returnKeyType="next"
        onChangeValue={() => {
          if (getValues('passwordConfirmation') && formState.touchedFields.passwordConfirmation) {
            void trigger('passwordConfirmation');
          }
        }}
      />
      <FormField
        control={control}
        name="passwordConfirmation"
        label={t('auth.fields.passwordConfirmation')}
        secure
        autoCapitalize="none"
        autoComplete="new-password"
        textContentType="newPassword"
        returnKeyType="go"
        onSubmitEditing={() => void submit()}
      />
      <FormBanner message={banner} />
      <Button
        testID="submit"
        label={t('auth.register.submit')}
        size="lg"
        fullWidth
        loading={busy}
        onPress={() => void submit()}
      />
    </AuthFormScreen>
  );
}

export function VerifyEmailScreen() {
  const { t } = useTranslation();
  const auth = useAuth();
  const params = useLocalSearchParams<{ email?: string }>();
  const knownEmail =
    typeof params.email === 'string' && looksLikeEmail(params.email) ? params.email : '';
  const { control, handleSubmit, setError } = useForm<VerifyEmailForm>({
    resolver: zodResolver(verifyEmailSchema),
    mode: 'onTouched',
    defaultValues: { email: knownEmail, code: '' },
  });
  const { run, busy, banner, lastCode } = useSubmit(setError, ['email', 'code']);
  const email = useWatch({ control, name: 'email' });

  // Success signs the user in; the auth gate then replaces this screen with Home.
  const submit = handleSubmit((values) =>
    run(() => auth.verifyEmail(values.email.trim(), values.code)),
  );
  const resendNeeded = lastCode === 'CODE_EXPIRED' || lastCode === 'TOO_MANY_ATTEMPTS';

  return (
    <AuthFormScreen
      testID="screen-verifyEmail"
      title={t('auth.verify.title')}
      subtitle={
        knownEmail
          ? t('auth.verify.subtitle', { email: knownEmail })
          : t('auth.verify.subtitleNoEmail')
      }
    >
      {knownEmail ? null : (
        <FormField
          control={control}
          name="email"
          label={t('auth.fields.email')}
          autoCapitalize="none"
          autoCorrect={false}
          autoComplete="email"
          textContentType="emailAddress"
          keyboardType="email-address"
        />
      )}
      <FormField
        control={control}
        name="code"
        label={t('auth.fields.code')}
        helper={t('auth.fields.codeHelper')}
        sanitize={sanitizeCode}
        keyboardType="number-pad"
        autoComplete="sms-otp"
        textContentType="oneTimeCode"
        autoCorrect={false}
        returnKeyType="go"
        onSubmitEditing={() => void submit()}
      />
      <FormBanner message={banner} />
      <Button
        testID="submit"
        label={t('auth.verify.submit')}
        size="lg"
        fullWidth
        loading={busy}
        onPress={() => void submit()}
      />
      <ResendCode
        kind="verify"
        email={email}
        canSend={looksLikeEmail(email)}
        prominent={resendNeeded}
      />
    </AuthFormScreen>
  );
}

export function ForgotPasswordScreen() {
  const { t } = useTranslation();
  const auth = useAuth();
  const { spacing } = useTheme();
  const [sent, setSent] = useState<{ email: string; codeTtlMinutes: number } | null>(null);
  const { control, handleSubmit, setError } = useForm<ForgotPasswordForm>({
    resolver: zodResolver(forgotPasswordSchema),
    mode: 'onTouched',
    defaultValues: { email: '' },
  });
  const { run, busy, banner } = useSubmit(setError, ['email']);

  const submit = handleSubmit((values) =>
    run(async () => {
      const result = await auth.requestPasswordReset(values.email.trim());
      setSent({ email: result.email, codeTtlMinutes: result.codeTtlMinutes });
    }),
  );

  if (sent) {
    return (
      <AuthFormScreen
        testID="screen-forgotPassword"
        title={t('auth.forgot.sentTitle')}
        subtitle={t('auth.forgot.sentBody', { email: sent.email, minutes: sent.codeTtlMinutes })}
      >
        <View style={{ gap: spacing.sm }}>
          <Button
            testID="continue"
            label={t('auth.forgot.enterCode')}
            size="lg"
            fullWidth
            onPress={() => router.replace(routes.resetPasswordFor(sent.email))}
          />
          <Button
            label={t('auth.forgot.useOtherEmail')}
            variant="ghost"
            fullWidth
            onPress={() => setSent(null)}
          />
        </View>
      </AuthFormScreen>
    );
  }

  return (
    <AuthFormScreen
      testID="screen-forgotPassword"
      title={t('auth.forgot.title')}
      subtitle={t('auth.forgot.subtitle')}
      footer={
        <Footer prompt={t('auth.forgot.remembered')} label={t('authLinks.toSignIn')} to="signIn" />
      }
    >
      <FormField
        control={control}
        name="email"
        label={t('auth.fields.email')}
        autoCapitalize="none"
        autoCorrect={false}
        autoComplete="email"
        textContentType="emailAddress"
        keyboardType="email-address"
        returnKeyType="go"
        onSubmitEditing={() => void submit()}
      />
      <FormBanner message={banner} />
      <Button
        testID="submit"
        label={t('auth.forgot.submit')}
        size="lg"
        fullWidth
        loading={busy}
        onPress={() => void submit()}
      />
    </AuthFormScreen>
  );
}

export function ResetPasswordScreen() {
  const { t } = useTranslation();
  const auth = useAuth();
  const params = useLocalSearchParams<{ email?: string }>();
  const knownEmail =
    typeof params.email === 'string' && looksLikeEmail(params.email) ? params.email : '';
  const { control, handleSubmit, setError } = useForm<ResetPasswordForm>({
    resolver: zodResolver(resetPasswordSchema),
    mode: 'onTouched',
    defaultValues: { email: knownEmail, code: '', newPassword: '' },
  });
  const { run, busy, banner, lastCode } = useSubmit(setError, ['email', 'code', 'newPassword']);
  const email = useWatch({ control, name: 'email' });

  const submit = handleSubmit((values) =>
    run(() => auth.resetPassword(values.email.trim(), values.code, values.newPassword)),
  );
  const resendNeeded = lastCode === 'CODE_EXPIRED' || lastCode === 'TOO_MANY_ATTEMPTS';

  return (
    <AuthFormScreen
      testID="screen-resetPassword"
      title={t('auth.reset.title')}
      subtitle={
        knownEmail
          ? t('auth.reset.subtitle', { email: knownEmail })
          : t('auth.reset.subtitleNoEmail')
      }
    >
      {knownEmail ? null : (
        <FormField
          control={control}
          name="email"
          label={t('auth.fields.email')}
          autoCapitalize="none"
          autoCorrect={false}
          autoComplete="email"
          textContentType="emailAddress"
          keyboardType="email-address"
        />
      )}
      <FormField
        control={control}
        name="code"
        label={t('auth.fields.code')}
        helper={t('auth.fields.codeHelper')}
        sanitize={sanitizeCode}
        keyboardType="number-pad"
        autoComplete="sms-otp"
        textContentType="oneTimeCode"
        autoCorrect={false}
      />
      <FormField
        control={control}
        name="newPassword"
        label={t('auth.fields.newPassword')}
        helper={t('auth.fields.passwordHelper')}
        secure
        autoCapitalize="none"
        autoComplete="new-password"
        textContentType="newPassword"
        returnKeyType="go"
        onSubmitEditing={() => void submit()}
      />
      <FormBanner message={banner} />
      <Button
        testID="submit"
        label={t('auth.reset.submit')}
        size="lg"
        fullWidth
        loading={busy}
        onPress={() => void submit()}
      />
      <ResendCode
        kind="reset"
        email={email}
        canSend={looksLikeEmail(email)}
        prominent={resendNeeded}
      />
    </AuthFormScreen>
  );
}
