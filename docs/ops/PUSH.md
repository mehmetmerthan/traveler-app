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
by type (never a token, a text or the access token) and the message is dropped. The ticket id of an accepted message is kept for the receipt poll below.

## Receipts (D-071, P6-05)

An accepted message gets a ticket id, but a device can still turn out to be gone after that. So the sender port has a second call,
`receipts(ids)`, and the backend follows up every accepted ticket:

1. After a delivery, each `SENT` outcome that carries a ticket id is stored in `push_receipt (receipt_id, token, sent_at)` (migration V18).
   The logging adapter has no ticket ids, so nothing is stored for it.
2. A scheduled job (`PushReceiptJob`, every `gezgin.push.receipts.interval`, 5 minutes) asks the Expo service
   (`POST /--/api/v2/push/getReceipts`, at most 1000 ids per request) for the tickets older than `gezgin.push.receipts.delay`
   (15 minutes, as Expo advises).
3. A receipt with `details.error = DeviceNotRegistered` deletes that token from `push_token`; any receipt (ok or error) ends the follow-up
   of its ticket. An id missing from the answer is not ready yet and is asked again at the next run, until `gezgin.push.receipts.max-age`
   (24 hours, the time Expo keeps receipts) has passed and the ticket is dropped. A request that fails leaves the tickets for the next run.
4. Tickets whose token no longer exists (signed out, account deleted) are dropped without a request. One run at a time holds a PostgreSQL
   advisory lock, so several instances do not repeat each other.

| Variable | Default | Meaning |
|---|---|---|
| `GEZGIN_PUSH_RECEIPTS_DELAY` | `PT15M` | first receipt request this long after sending |
| `GEZGIN_PUSH_RECEIPTS_INTERVAL` | `PT5M` | pause between polls |
| `GEZGIN_PUSH_RECEIPTS_MAX_AGE` | `PT24H` | drop a ticket without a receipt after this long |
| `GEZGIN_PUSH_RECEIPTS_BATCH_SIZE` | `1000` | tickets per run (1 to 1000) |

Tests: `ExpoPushSenderTest` (request and answer shapes, batches of 1000, the access token) and `PushReceiptIT` (delay, removal of a gone
token, not-ready tickets, maximum age) with a recording sender and the controlled clock. Logs carry counts and error codes only.

## For the owner

Expo push needs, besides the switch, a project in the Expo account and FCM (Android) and APNs (iOS) credentials uploaded to it (H-003 to
H-005); the mobile app asks for its token with the project id. Nothing here needs those until the app is built for a device.

For production (all variables, the check that a push arrives, the receipt check) see `docs/ops/DEPLOYMENT.md` sections 2.6 and 7.3.
