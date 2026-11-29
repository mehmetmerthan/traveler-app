// Phase 2 journey: identity, profile, settings and media (docs/architecture/TESTING.md section 1.4).
import {
  assert, assertEqual, gql, gqlOk, waitForMailCode, tinyPng, uploadMedia, download, uniqueIdentity,
} from './lib.mjs';

const ACCOUNT = 'id email username emailVerified firstName lastName';
const AUTH = `accessToken refreshToken account { ${ACCOUNT} }`;

// SMOKE_SABOTAGE=1 makes one assertion expect a wrong value, to prove the runner reports FAIL.
const sabotage = process.env.SMOKE_SABOTAGE === '1';

export const steps = [
  {
    name: 'appInfo and ping without a token',
    async run() {
      const d = await gqlOk('{ ping appInfo { serverVersion defaultLanguage supportedLanguages serverTime } }');
      assertEqual(d.ping, sabotage ? 'ping' : 'pong', 'ping');
      assert(d.appInfo.serverVersion.length > 0, 'appInfo.serverVersion is empty');
      assertEqual(d.appInfo.defaultLanguage, 'TR', 'appInfo.defaultLanguage');
    },
  },
  {
    name: 'register',
    async run(ctx) {
      ctx.user = uniqueIdentity();
      const d = await gqlOk(
        'mutation($i: RegisterInput!) { register(input: $i) { email resendCooldownSeconds codeTtlMinutes } }',
        {
          i: {
            firstName: 'Smoke', lastName: 'Tester', username: ctx.user.username, email: ctx.user.email,
            password: ctx.user.password, passwordConfirmation: ctx.user.password,
          },
        },
      );
      assertEqual(d.register.email, ctx.user.email, 'register.email');
    },
  },
  {
    name: 'read the verification code from Mailpit',
    async run(ctx) {
      ctx.code = await waitForMailCode(ctx.user.email);
    },
  },
  {
    name: 'verifyEmail starts a session',
    async run(ctx) {
      const d = await gqlOk(
        `mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { ${AUTH} } }`,
        { i: { email: ctx.user.email, code: ctx.code, device: { label: 'api-smoke', platform: 'ANDROID' } } },
      );
      ctx.a = d.verifyEmail;
      assertEqual(ctx.a.account.username, ctx.user.username, 'verified account username');
      assertEqual(ctx.a.account.emailVerified, true, 'emailVerified');
    },
  },
  {
    name: 'login by username starts a second session',
    async run(ctx) {
      const d = await gqlOk(
        `mutation($i: LoginInput!) { login(input: $i) { ${AUTH} } }`,
        { i: { login: ctx.user.username, password: ctx.user.password, device: { label: 'api-smoke 2', platform: 'IOS' } } },
      );
      ctx.b = d.login;
      assert(ctx.b.accessToken !== ctx.a.accessToken, 'the second session reuses the first access token');
    },
  },
  {
    name: 'refreshSession rotates and rejects the old refresh token',
    async run(ctx) {
      const old = ctx.b.refreshToken;
      const d = await gqlOk(
        `mutation($i: RefreshSessionInput!) { refreshSession(input: $i) { ${AUTH} } }`,
        { i: { refreshToken: old } },
      );
      ctx.b = d.refreshSession;
      assert(ctx.b.refreshToken !== old, 'refresh token was not rotated');
      const me = await gqlOk('{ me { username } }', {}, ctx.b.accessToken);
      assertEqual(me.me.username, ctx.user.username, 'me after refresh');
      const replay = await gql(
        'mutation($i: RefreshSessionInput!) { refreshSession(input: $i) { accessToken } }',
        { i: { refreshToken: old } },
      );
      assertEqual(replay.code, 'UNAUTHENTICATED', 'replayed old refresh token (BR-16.8)');
      // BR-16.8 + D-047: the replay revokes the whole session family, so the access token that
      // the legitimate rotation produced is dead as well.
      const dead = await gql('{ me { id } }', {}, ctx.b.accessToken);
      assertEqual(dead.code, 'UNAUTHENTICATED', 'access token of the revoked session family (BR-16.8, D-047)');
    },
  },
  {
    name: 'me',
    async run(ctx) {
      const d = await gqlOk('{ me { id email username emailVerified role } }', {}, ctx.a.accessToken);
      assertEqual(d.me.email, ctx.user.email, 'me.email');
      assertEqual(d.me.role, 'USER', 'me.role');
    },
  },
  {
    name: 'updateProfile and setHometown, read back through Account.profile',
    async run(ctx) {
      const t = ctx.a.accessToken;
      await gqlOk(
        'mutation($i: UpdateProfileInput!) { updateProfile(input: $i) { user { id } } }',
        { i: { bio: 'Smoke bio', firstName: 'Smokey', lastName: 'Runner' } }, t,
      );
      await gqlOk(
        'mutation($i: SetHometownInput!) { setHometown(input: $i) { user { hometown { code } } } }',
        { i: { provinceCode: '06' } }, t,
      );
      const d = await gqlOk('{ me { lastName profile { bio firstName hometown { code name } } } }', {}, t);
      assertEqual(d.me.profile.bio, 'Smoke bio', 'profile.bio');
      assertEqual(d.me.profile.firstName, 'Smokey', 'profile.firstName');
      assertEqual(d.me.lastName, 'Runner', 'account.lastName');
      assertEqual(d.me.profile.hometown?.code, '06', 'profile.hometown.code');
    },
  },
  {
    name: 'avatar upload, attach and authenticated download',
    async run(ctx) {
      const t = ctx.a.accessToken;
      const up = await uploadMedia(tinyPng(), t);
      assertEqual(up.status, 201, 'upload status');
      const m = up.body ?? {};
      assert(m.id && m.url && m.thumbnailUrl, 'upload response lacks id, url or thumbnailUrl');
      assert(Number.isInteger(m.width) && Number.isInteger(m.height), 'upload response lacks width or height');
      const anon = await uploadMedia(tinyPng(), null);
      assertEqual(anon.status, 401, 'upload without a token');
      await gqlOk(
        'mutation($i: UpdateProfileInput!) { updateProfile(input: $i) { user { id } } }',
        { i: { avatarMediaId: m.id } }, t,
      );
      const d = await gqlOk('{ me { profile { avatar { id url thumbnailUrl } } } }', {}, t);
      const avatar = d.me.profile.avatar;
      assertEqual(avatar?.id, m.id, 'profile.avatar.id');
      const withToken = await download(avatar.url, t);
      assertEqual(withToken.status, 200, 'avatar download with token');
      assertEqual(withToken.type, 'image/jpeg', 'avatar content type');
      assert(withToken.bytes.length > 0, 'avatar body is empty');
      const without = await download(avatar.url);
      assertEqual(without.status, 401, 'avatar download without token');
    },
  },
  {
    name: 'logout revokes only the current session',
    async run(ctx) {
      const d = await gqlOk(
        `mutation($i: LoginInput!) { login(input: $i) { ${AUTH} } }`,
        { i: { login: ctx.user.username, password: ctx.user.password, device: { label: 'api-smoke 3', platform: 'ANDROID' } } },
      );
      const c = d.login;
      await gqlOk('{ me { id } }', {}, c.accessToken);
      await gqlOk(
        'mutation($i: LogoutInput!) { logout(input: $i) { success } }',
        { i: { refreshToken: ctx.a.refreshToken } }, ctx.a.accessToken,
      );
      const r = await gql('{ me { id } }', {}, ctx.a.accessToken);
      assertEqual(r.code, 'UNAUTHENTICATED', 'me with the signed-out session access token (BR-16.9, D-047)');
      const other = await gqlOk('{ me { id } }', {}, c.accessToken);
      assert(other.me.id, 'another live session must stay valid after logout (BR-16.9)');
    },
  },
];
