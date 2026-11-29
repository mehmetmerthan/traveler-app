# Push notifications: adapters and the Expo switch

Push delivery runs behind the `PushSender` port (BR-15.6, ARCHITECTURE section 7, D-014). It starts only after the commit of the
transaction that caused the notification, and a failure never fails that operation. Two adapters exist.

| Adapter | Selected when | Needs |
|---|---|---|
| Logging (default) | `gezgin.push.sender` is `log` or unset | nothing; it logs how many messages it was given and sends none |
| Expo push service | `gezgin.push.sender=expo` | a built app with Expo push tokens (HUMAN_TODO H-003, H-004, H-005) |

An unknown value stops the start-up. Dev and the tests always use the logging adapter (the tests replace it with a recording sender).

## Switching Expo on

| Variable | Meaning |
|---|---|
| `GEZGIN_PUSH_SENDER` | `expo` to send through the Expo push service, `log` or unset for the logging adapter |
| `GEZGIN_PUSH_EXPO_ACCESS_TOKEN` | optional: the access token of "enhanced push security" of the Expo project, sent as `Authorization: Bearer`. Blank when the project does not use it. A secret: only in the environment, never in a file |
| `GEZGIN_PUSH_EXPO_BASE_URL` | optional, default `https://exp.host` |
| `GEZGIN_PUSH_ASYNC` | optional, default `true`: deliveries run on their own virtual threads after the commit |

Also optional: `gezgin.push.expo.connect-timeout` (3 s) and `read-timeout` (10 s), and `gezgin.notification.register-per-hour`
(30 token registrations per user and hour) and `gezgin.notification.like-renotify-hours` (24, BR-14.2).

What the adapter sends: `POST /--/api/v2/push/send` with a JSON array of at most 100 messages (`to`, `title`, `body`,
`data: { notificationId, type }`, `sound: default`, `priority: high`); larger sets go in several requests. A ticket with
`details.error = DeviceNotRegistered` removes that token; any other ticket error, an HTTP error, a timeout or an unreadable answer is logged
by type (never a token, a text or the access token) and the message is dropped. Receipts are not polled (a follow-up: a scheduled job that
reads `getReceipts` about 15 minutes after sending would catch devices that vanish after the ticket).

## For the owner

Expo push needs, besides the switch, a project in the Expo account and FCM (Android) and APNs (iOS) credentials uploaded to it (H-003 to
H-005); the mobile app asks for its token with the project id. Nothing here needs those until the app is built for a device.
