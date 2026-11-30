# Place data: adapters, Google switch and storage policy

Place search runs behind the `PlaceProvider` port (BR-18.2, ARCHITECTURE section 7). Two adapters exist.

| Adapter | Selected when | Needs |
|---|---|---|
| Database (default) | `gezgin.places.provider` is `database` (default), or `google` without a key | nothing; serves the 25 seeded landmarks and every place stored earlier |
| Google Places API (New) | `gezgin.places.provider=google` and an API key | a server-side key with billing (HUMAN_TODO H-001) |

## Switching Google on locally

Set two environment variables before starting the backend (never put the key in a file that is committed):

| Variable | Meaning |
|---|---|
| `GEZGIN_PLACES_PROVIDER` | `google` to use Google, anything else or unset for the database adapter |
| `GEZGIN_PLACES_GOOGLE_API_KEY` | the server key; blank keeps the database adapter and logs a warning at startup |

Optional (`application.yml` names): `gezgin.places.google.base-url` (default `https://places.googleapis.com`),
`gezgin.places.google.language-code` (default `tr`: names and addresses are stored in one language), connect and read
timeouts (`gezgin.places.google.connect-timeout`, `read-timeout`, defaults 3 s and 5 s) and the per-user search limit
`gezgin.places.limits.searches-per-user-per-minute` (default 60).

The key restriction for production: enable only the "Places API (New)" for the key and restrict it to the server's
addresses. The adapter sends the key in the `X-Goog-Api-Key` header only; it is never put in a URL or a log line.

Calls made: `POST /v1/places:searchNearby` (at most 20 results, radius at most 50 000 m), `POST /v1/places:searchText`
(page size at most 20) and `GET /v1/places/{id}` (refresh), each with an `X-Goog-FieldMask` of ids, names, addresses,
positions, types and address components only. No photos, reviews or opening hours are requested.

What was not verified: the adapter is unit-tested against the response and error shapes of the current documentation; there
is no key in this project, so a real call has never been made. The first run with a real key should check one nearby and one
text search and the region fields of a Turkish place (province code).

## Storage and refresh policy (BR-18.3)

Google's Places policies (checked in P3-02) allow storing place IDs without limit, caching latitude and longitude for at most
30 consecutive days, and caching other content only as the Service Specific Terms permit; they advise storing the place ID and
requesting fresh details when a user interacts with a place, and require the attribution of photos and reviews. The policy of
the app:

- A Google place is stored with its id, name, address, position, category and region fields so that a check-in has an internal
  place id (D-056). Every row carries `last_synced_at`.
- `places.cacheRefreshDays` (default 30) is the longest a stored Google place is used without a refresh. Nearby and text
  search leave out stored provider places older than that; reading one place (`place(id)`) refreshes it from Google first and
  stamps it. A place the provider returns again in a search is refreshed by the same upsert.
- No photos, reviews, ratings or opening hours are stored, so no photo or review attribution is needed. If a later task shows
  Google data in the app, the Google Maps attribution text or logo must appear next to it.
- Open point for the owner (HUMAN_TODO): confirm with the current Google Maps Platform Service Specific Terms that storing the
  name and address of a place for the lifetime of a check-in (the check-in history shows the place) is acceptable; if not, the
  fallback is to store only the id and position, and fetch name and address on demand.

## Seeded landmarks

The 25 landmark places are in migration `V7__seed_landmark_places.sql` (provider `SEED`, external id = landmark code, check-in
radius = zone radius). Their positions were checked against Wikidata and OpenStreetMap in P3-02; the two that differed from the
catalog baseline by more than 100 m are recorded in DECISIONS.

## In production

The production variables, the key restriction and the check that a real search stores a Turkish place with its province code are in
`docs/ops/DEPLOYMENT.md` sections 2.5 and 7.1. With `SPRING_PROFILES_ACTIVE=prod` the backend refuses to start when
`GEZGIN_PLACES_PROVIDER=google` is set without `GEZGIN_PLACES_GOOGLE_API_KEY` (the silent fall-back to the database adapter is only for development).
