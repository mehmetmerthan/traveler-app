// Phase 6 journey: the whole account lifecycle and the profile and settings areas that Phases 2 to 5 do not touch
// (docs/architecture/TESTING.md section 1.4): registration rules, resend cooldown, password reset, password change, profile edits,
// privacy, hometown, social links, language, notification preferences, push tokens, static pages, feedback and account deletion.
// Two fresh users: U (the subject) and V (an outside viewer of U).
import {
  assert, assertEqual, gql, gqlOk, signUp, signIn, mailIds, waitForMailCode, tinyPng, uploadMedia, uniqueIdentity, letters,
} from './lib.mjs';

const CODE_REQUEST = 'email resendCooldownSeconds codeTtlMinutes';
const REGISTER = `mutation($i: RegisterInput!) { register(input: $i) { ${CODE_REQUEST} } }`;
const LOGIN = 'mutation($i: LoginInput!) { login(input: $i) { accessToken refreshToken account { id emailVerified } } }';
const ME = '{ me { id username language profile { firstName lastName bio isPrivate avatar { id } cover { id } hometown { code name } socialLinks { platform url } } } }';
const registration = (id, over = {}) => ({
  firstName: 'Ulas', lastName: 'Smoke', username: id.username, email: id.email, password: id.password, passwordConfirmation: id.password, ...over,
});
const EN = { 'Accept-Language': 'en' };

export const steps = [
  {
    name: 'phase 6: registration rules (taken names, confirmation, weak password), unverified login, wrong code, resend cooldown',
    async run(ctx) {
      const p = (ctx.p6 = {});
      p.v = await signUp('Vera', 'Viewer', { label: 'api-smoke p6 v' });
      const id = uniqueIdentity();
      p.u = { ...id };
      const first = await gqlOk(REGISTER, { i: registration(id) });
      assertEqual(first.register.email, id.email, 'register.email');
      assertEqual(first.register.resendCooldownSeconds, 60, 'resendCooldownSeconds (BR-2 auth.codeResendCooldownSeconds)');
      assertEqual(first.register.codeTtlMinutes, 15, 'codeTtlMinutes (BR-2 auth.codeTtlMinutes)');
      const other = uniqueIdentity();
      assertEqual((await gql(REGISTER, { i: registration(other, { username: id.username }) })).code, 'USERNAME_TAKEN', 'duplicate username');
      assertEqual((await gql(REGISTER, { i: registration(other, { email: id.email }) })).code, 'EMAIL_TAKEN', 'duplicate email');
      const mismatch = await gql(REGISTER, { i: registration(other, { passwordConfirmation: 'Different-1a' }) });
      assertEqual(mismatch.code, 'VALIDATION_FAILED', 'password confirmation mismatch');
      assertEqual(mismatch.errors[0].extensions.fields[0].field, 'passwordConfirmation', 'mismatch field');
      const weak = await gql(REGISTER, { i: registration(other, { password: 'short', passwordConfirmation: 'short' }) });
      assertEqual(weak.code, 'VALIDATION_FAILED', 'weak password');
      const unverified = await gql(LOGIN, { i: { login: id.username, password: id.password } });
      assertEqual(unverified.code, 'EMAIL_NOT_VERIFIED', 'login before verification (BR-16.6)');
      const wrong = await gql('mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken } }', { i: { email: id.email, code: '000000' } });
      assertEqual(wrong.code, 'INVALID_CODE', 'a wrong code');
      const resend = await gql('mutation($i: ResendVerificationCodeInput!) { resendVerificationCode(input: $i) { email } }', { i: { email: id.email } });
      assertEqual(resend.code, 'RATE_LIMITED', 'resend inside the cooldown');
      assertEqual(resend.errors[0].extensions.retryAfterSeconds, 60, 'retryAfterSeconds of the cooldown');
    },
  },
  {
    name: 'phase 6: verifyEmail with the mailed code starts a session; a verified login works',
    async run(ctx) {
      const { u } = ctx.p6;
      const code = await waitForMailCode(u.email);
      const d = await gqlOk(
        'mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken refreshToken account { id emailVerified username } } }',
        { i: { email: u.email, code, device: { label: 'api-smoke p6', platform: 'IOS' } } },
      );
      assertEqual(d.verifyEmail.account.emailVerified, true, 'emailVerified');
      assertEqual(d.verifyEmail.account.username, u.username, 'username');
      u.id = d.verifyEmail.account.id;
      u.token = d.verifyEmail.accessToken;
      const reuse = await gql('mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken } }', { i: { email: u.email, code, device: {} } });
      assertEqual(reuse.code, 'INVALID_CODE', 'a code is used once');
      const s = await signIn(u.email, u.password, 'api-smoke p6 email login');
      assertEqual(s.id, u.id, 'login by email gives the same account');
    },
  },
  {
    name: 'phase 6: password reset (BR-16.3 identical answer, BR-16.10 sessions revoked) and change (other sessions revoked)',
    async run(ctx) {
      const { u } = ctx.p6;
      const unknown = await gqlOk(
        `mutation($i: RequestPasswordResetInput!) { requestPasswordReset(input: $i) { ${CODE_REQUEST} } }`,
        { i: { email: `nobody-${u.username}@smoke.gezgin.local` } },
      );
      assertEqual(unknown.requestPasswordReset.resendCooldownSeconds, 60, 'the answer for an unknown email looks the same');
      const seen = await mailIds(u.email);
      const known = await gqlOk(
        `mutation($i: RequestPasswordResetInput!) { requestPasswordReset(input: $i) { ${CODE_REQUEST} } }`, { i: { email: u.email } },
      );
      assertEqual(JSON.stringify(Object.keys(known.requestPasswordReset)), JSON.stringify(Object.keys(unknown.requestPasswordReset)), 'same shape');
      const code = await waitForMailCode(u.email, { exclude: seen });
      const reset = (c, pw) => gql(
        `mutation($i: ResetPasswordInput!) { resetPassword(input: $i) { accessToken account { id emailVerified } } }`,
        { i: { email: u.email, code: c, newPassword: pw, device: { label: 'api-smoke reset', platform: 'ANDROID' } } },
      );
      const newPassword = `${u.password}-reset`;
      assertEqual((await reset('000000', newPassword)).code, 'INVALID_CODE', 'a wrong reset code');
      assertEqual((await reset(code, 'short')).code, 'VALIDATION_FAILED', 'a weak new password');
      const ok = await reset(code, newPassword);
      assertEqual(ok.errors.length, 0, 'resetPassword with the mailed code');
      assertEqual(ok.data.resetPassword.account.id, u.id, 'reset account');
      const dead = await gql('{ me { id } }', {}, u.token);
      assertEqual(dead.code, 'UNAUTHENTICATED', 'the session of before the reset is revoked (BR-16.10)');
      assertEqual((await gql(LOGIN, { i: { login: u.username, password: u.password } })).code, 'INVALID_CREDENTIALS', 'the old password');
      u.password = newPassword;
      u.token = ok.data.resetPassword.accessToken;
      assertEqual((await reset(code, `${newPassword}-again`)).code, 'INVALID_CODE', 'a reset code is used once');

      // changePassword: the other session ends, the current one stays.
      const a = await signIn(u.username, u.password, 'api-smoke p6 a');
      const b = await signIn(u.username, u.password, 'api-smoke p6 b');
      const change = (cur, next, token) => gql(
        'mutation($i: ChangePasswordInput!) { changePassword(input: $i) { success } }', { i: { currentPassword: cur, newPassword: next } }, token,
      );
      assertEqual((await change('Wrong-password-1', 'Other-pass-1x', a.token)).code, 'INVALID_CREDENTIALS', 'wrong current password');
      assertEqual((await change(u.password, 'weak', a.token)).code, 'VALIDATION_FAILED', 'weak new password');
      const next = `${u.password}-changed`;
      assertEqual((await change(u.password, next, a.token)).data.changePassword.success, true, 'changePassword');
      assertEqual((await gql('{ me { id } }', {}, b.token)).code, 'UNAUTHENTICATED', 'the other session is revoked (BR-16.10)');
      assertEqual((await gqlOk('{ me { id } }', {}, a.token)).me.id, u.id, 'the current session stays valid');
      u.password = next;
      const s = await signIn(u.username, u.password, 'api-smoke p6 main');
      u.token = s.token;
    },
  },
  {
    name: 'phase 6: profile edits, privacy, hometown, social links and images, read back by an outside viewer',
    async run(ctx) {
      const { u, v } = ctx.p6;
      const t = u.token;
      const upd = (i) => gql('mutation($i: UpdateProfileInput!) { updateProfile(input: $i) { user { id username firstName lastName bio avatar { id } cover { id } } account { username } } }', { i }, t);
      assertEqual((await upd({ firstName: '   ' })).code, 'VALIDATION_FAILED', 'an empty first name');
      assertEqual((await upd({ username: v.username })).code, 'USERNAME_TAKEN', 'a taken username');
      assertEqual((await upd({ avatarMediaId: '00000000-0000-0000-0000-000000000000' })).errors.length > 0, true, 'an unknown media id');
      const renamed = `${u.username}x`.slice(0, 30);
      const e = await upd({ username: renamed, firstName: 'Ulaş', lastName: 'Çelik', bio: 'Bio of phase 6' });
      assertEqual(e.errors.length, 0, `updateProfile: ${JSON.stringify(e.errors[0] ?? '')}`);
      assertEqual(e.data.updateProfile.account.username, renamed, 'renamed username');
      assertEqual(e.data.updateProfile.user.bio, 'Bio of phase 6', 'bio');
      u.username = renamed;
      // Images: an avatar and a cover are separate uploads.
      const avatar = await uploadMedia(tinyPng(), t);
      const cover = await uploadMedia(tinyPng(), t);
      assertEqual(avatar.status, 201, 'avatar upload');
      assertEqual(cover.status, 201, 'cover upload');
      const both = await upd({ avatarMediaId: avatar.body.id, coverMediaId: cover.body.id });
      assertEqual(both.data.updateProfile.user.avatar.id, avatar.body.id, 'avatar attached');
      assertEqual(both.data.updateProfile.user.cover.id, cover.body.id, 'cover attached');
      const conflict = await upd({ avatarMediaId: avatar.body.id, clearAvatar: true });
      assertEqual(conflict.code, 'VALIDATION_FAILED', 'both a media id and its clear flag');
      const cleared = await upd({ clearAvatar: true, clearCover: true });
      assertEqual(cleared.data.updateProfile.user.avatar, null, 'avatar cleared');
      assertEqual(cleared.data.updateProfile.user.cover, null, 'cover cleared');

      // Hometown and the province list.
      const provinces = (await gqlOk('{ provinces { code name artworkKey } }', {}, t)).provinces;
      assertEqual(provinces.length, 81, 'province count');
      assertEqual(provinces[0].code, '01', 'first province');
      assertEqual(provinces[80].code, '81', 'last province');
      assert(provinces.some((p) => p.code === '34' && p.name === 'İstanbul'), 'province 34 is İstanbul');
      const home = (code) => gql('mutation($c: String) { setHometown(input: { provinceCode: $c }) { user { hometown { code name } } } }', { c: code }, t);
      assertEqual((await home('99')).code, 'VALIDATION_FAILED', 'an unknown province');
      assertEqual((await home('35')).data.setHometown.user.hometown.code, '35', 'hometown set');

      // Social links.
      const links = (l) => gql('mutation($l: [SocialLinkInput!]!) { setSocialLinks(input: { links: $l }) { user { socialLinks { platform url } } } }', { l }, t);
      assertEqual((await links([{ platform: 'INSTAGRAM', url: 'not a url' }])).code, 'VALIDATION_FAILED', 'a bad link');
      assertEqual((await links([{ platform: 'X', url: 'https://x.com/a' }, { platform: 'X', url: 'https://x.com/b' }])).code, 'VALIDATION_FAILED', 'a duplicate platform');
      const set = await links([{ platform: 'WEBSITE', url: 'https://example.com/ulas' }, { platform: 'INSTAGRAM', url: 'https://instagram.com/ulas' }]);
      assertEqual(set.data.setSocialLinks.user.socialLinks.length, 2, 'two links saved');

      // An outside viewer sees the public profile, including the links and the hometown (BR-12).
      const seen = await gqlOk(
        'query($id: ID!) { user(id: $id) { username firstName lastName bio isPrivate hometown { code } socialLinks { platform } avatar { id } viewerRelationship } }',
        { id: u.id }, v.token,
      );
      assertEqual(seen.user.firstName, 'Ulaş', 'viewer sees the first name');
      assertEqual(seen.user.hometown.code, '35', 'viewer sees the hometown');
      assertEqual(seen.user.socialLinks.length, 2, 'viewer sees the links of a public profile');
      assertEqual(seen.user.viewerRelationship, 'NONE', 'viewer relationship');

      // Privacy: a private profile hides its links from a stranger and shows again when public.
      assertEqual((await gqlOk('mutation { setProfilePrivacy(input: { isPrivate: true }) { user { isPrivate } } }', {}, t)).setProfilePrivacy.user.isPrivate, true, 'private');
      const hidden = await gqlOk('query($id: ID!) { user(id: $id) { isPrivate isContentHidden socialLinks { platform } hometown { code } } }', { id: u.id }, v.token);
      assertEqual(hidden.user.isContentHidden, true, 'content hidden from a stranger (BR-12.7)');
      assertEqual(hidden.user.socialLinks.length, 0, 'links hidden from a stranger');
      await gqlOk('mutation { setProfilePrivacy(input: { isPrivate: false }) { user { isPrivate } } }', {}, t);
      assertEqual((await home(null)).data.setHometown.user.hometown, null, 'hometown cleared');
      assertEqual((await links([])).data.setSocialLinks.user.socialLinks.length, 0, 'links cleared');
      const me = await gqlOk(ME, {}, t);
      assertEqual(me.me.profile.isPrivate, false, 'public again');
      assertEqual(me.me.profile.lastName, 'Çelik', 'me.profile.lastName');
    },
  },
  {
    name: 'phase 6: language (Accept-Language and the stored account language), notification preferences, push tokens',
    async run(ctx) {
      const { u } = ctx.p6;
      const t = u.token;
      const cats = (h) => gqlOk('{ placeCategories { code name } }', {}, t, h).then((d) => Object.fromEntries(d.placeCategories.map((c) => [c.code, c.name])));
      const tr = await cats({});
      const en = await cats(EN);
      assertEqual(tr.MUSEUM, 'Müze', 'category in Turkish (the default)');
      assertEqual(en.MUSEUM, 'Museum', 'category with Accept-Language en');
      assertEqual((await gqlOk('{ staticPage(slug: HELP) { title } }', {}, t, EN)).staticPage.title, 'Help', 'HELP title in English');
      assertEqual((await gqlOk('{ staticPage(slug: HELP) { title } }', {}, t)).staticPage.title, 'Yardım', 'HELP title in Turkish');
      assertEqual((await gqlOk('{ me { language } }', {}, t)).me.language, 'TR', 'stored language of a new account');
      const set = await gqlOk('mutation { setLanguage(input: { language: EN }) { account { language } } }', {}, t);
      assertEqual(set.setLanguage.account.language, 'EN', 'setLanguage');
      assertEqual((await gqlOk('{ me { language } }', {}, t)).me.language, 'EN', 'stored language read back');
      await gqlOk('mutation { setLanguage(input: { language: TR }) { account { language } } }', {}, t);

      // Notification preferences (BR-15.3): all eight types, on by default.
      const prefs = await gqlOk('{ notificationPreferences { type pushEnabled } }', {}, t);
      assertEqual(prefs.notificationPreferences.length, 8, 'eight notification types');
      assert(prefs.notificationPreferences.every((p) => p.pushEnabled), 'every type is on by default');
      const off = await gqlOk(
        'mutation { updateNotificationPreference(input: { type: CHECKIN_LIKED, pushEnabled: false }) { preferences { type pushEnabled } } }', {}, t,
      );
      assertEqual(off.updateNotificationPreference.preferences.find((p) => p.type === 'CHECKIN_LIKED').pushEnabled, false, 'CHECKIN_LIKED off');
      assertEqual(off.updateNotificationPreference.preferences.filter((p) => !p.pushEnabled).length, 1, 'only one type is off');
      const back = await gqlOk('{ notificationPreferences { type pushEnabled } }', {}, t);
      assertEqual(back.notificationPreferences.find((p) => p.type === 'CHECKIN_LIKED').pushEnabled, false, 'the preference persists');
      await gqlOk('mutation { updateNotificationPreference(input: { type: CHECKIN_LIKED, pushEnabled: true }) { preferences { type } } }', {}, t);

      // Push tokens: register (also a repeat), refuse a bad format, unregister (also a repeat).
      const token = `ExponentPushToken[${letters(u.username)}abcdefghij]`;
      const reg = () => gql('mutation($t: String!) { registerPushToken(input: { token: $t, platform: ANDROID }) { success } }', { t: token }, t);
      assertEqual((await reg()).data.registerPushToken.success, true, 'registerPushToken');
      assertEqual((await reg()).data.registerPushToken.success, true, 'registering the same token again');
      assertEqual((await gql('mutation { registerPushToken(input: { token: "x", platform: IOS }) { success } }', {}, t)).code, 'VALIDATION_FAILED', 'a bad token format');
      const unreg = () => gql('mutation($t: String!) { unregisterPushToken(input: { token: $t }) { success } }', { t: token }, t);
      assertEqual((await unreg()).data.unregisterPushToken.success, true, 'unregisterPushToken');
      assertEqual((await unreg()).data.unregisterPushToken.success, true, 'unregistering again');
    },
  },
  {
    name: 'phase 6: static pages in both languages and feedback (kept for the administrator)',
    async run(ctx) {
      const { u } = ctx.p6;
      const t = u.token;
      for (const slug of ['HELP', 'PRIVACY_POLICY', 'TERMS_OF_USE']) {
        const tr = (await gqlOk('query($s: StaticPageSlug!) { staticPage(slug: $s) { slug title body updatedAt } }', { s: slug }, t)).staticPage;
        const en = (await gqlOk('query($s: StaticPageSlug!) { staticPage(slug: $s) { slug title body updatedAt } }', { s: slug }, t, EN)).staticPage;
        assertEqual(tr.slug, slug, 'slug');
        assert(tr.title.length > 0 && tr.body.length > 40 && en.title.length > 0 && en.body.length > 40, `${slug} has a title and a body in both languages`);
        assert(tr.title !== en.title || tr.body !== en.body, `${slug} differs between the languages`);
      }
      ctx.p6.feedbackText = `Smoke feedback ${u.username}`;
      const send = (text) => gql('mutation($t: String!) { sendFeedback(input: { text: $t, appVersion: "1.0.0-smoke" }) { success } }', { t: text }, t);
      assertEqual((await send('   ')).code, 'VALIDATION_FAILED', 'an empty feedback text');
      assertEqual((await send(ctx.p6.feedbackText)).data.sendFeedback.success, true, 'sendFeedback');
    },
  },
  {
    name: 'phase 6: deleteAccount (wrong password refused; then the account, its sessions and its profile are gone)',
    async run(ctx) {
      const { u, v } = ctx.p6;
      const del = (pw) => gql('mutation($p: String!) { deleteAccount(input: { password: $p }) { success } }', { p: pw }, u.token);
      assertEqual((await del('Wrong-password-1')).code, 'INVALID_CREDENTIALS', 'deleteAccount with a wrong password');
      assertEqual((await gqlOk('{ me { id } }', {}, u.token)).me.id, u.id, 'the account is still there');
      assertEqual((await del(u.password)).data.deleteAccount.success, true, 'deleteAccount (BR-16.11)');
      assertEqual((await gql('{ me { id } }', {}, u.token)).code, 'UNAUTHENTICATED', 'the session is gone');
      assertEqual((await gql(LOGIN, { i: { login: u.username, password: u.password } })).code, 'INVALID_CREDENTIALS', 'login after deletion');
      assertEqual((await gql('query($id: ID!) { user(id: $id) { id } }', { id: u.id }, v.token)).code, 'NOT_FOUND', 'the deleted profile');
      const found = await gqlOk('query($t: String!) { searchUsers(text: $t) { edges { node { id } } } }', { t: u.username }, v.token);
      assertEqual(found.searchUsers.edges.length, 0, 'the deleted user is not searchable');
    },
  },
];
