# Task 15-2 · App: readers of the same cached data share one request

**Repo:** App · **Closes:** — (bug found while testing) · **Size:** S

## Goal
When several parts of the app need the same stale data at the same moment, one request goes to the server
and all of them use its result.

## Business context
After an unlock the backend logged `GET /api/users/check-token` six times within a second. The call only
reads, so nothing breaks, but the extra requests are wasted mobile traffic and server work.

## Starting / resulting state
- **Start:**
  - `BaseRepository.networkBoundResource` decides staleness per collector and writes the cache metadata only
    after a successful response, so collectors that start together all fetch;
  - `UserRepository.getCurrentUser()` returns a cold flow, and `MainViewModel.userFlow` is collected three
    times (`tilesFlow`, `uiState`, and the `init` refresh). A new view model fetches up to three times; a
    return from the unlock screen restarts two of the collections;
  - every other repository built on `networkBoundResource` has the same gap.
- **Result:** at most one request is in flight per cache key, for all of these repositories.

## Data requirements
None. No schema change.

## Behavioral requirements
- A collector that finds its key stale while a request for that key is running waits for that request
  instead of starting another.
- Success: all of them continue with the stored result. Failure: all of them get the error. A later collector
  tries again.
- Leaving a screen must not cancel the request that other collectors are waiting for.
- Different keys (for example `get_store_details_$storeId` for two stores) do not wait for each other.
- An explicit refresh (`refreshCurrentUser`, used after a change on the server) still makes its own request:
  it must not reuse one that started before the change.
- Offline and missing-session behaviour stay as they are.

## API requirements
None.

## Open question
Six calls are only partly explained: the main screen accounts for two or three. The rest may be retries
(`fetchWithRetry` repeats a request up to twice after a connection error), but the server log has no status
codes, so this is **not confirmed**. Count the requests and their outcomes on the emulator before and after
the change, and record the answer in `## Status`. If retries turn out to be part of it, find out why the
first attempts fail.

## Testing requirements
Unit tests, written first:
- two collectors of a stale key cause one fetch, and both receive the data;
- one fetch failing reaches both, and the next collector fetches again;
- cancelling the collector that started the fetch leaves the other one served;
- different keys fetch independently.

Manual: leave the phone for more than five minutes (the cache lifetime), unlock it on the main screen, and
check that the backend logs one `check-token`.

## Non-goals
Changing the cache lifetime or the retry rules. Restructuring the view models.

## Depends on
—

## References
`app/src/main/java/com/zephyr/boreal/data/repository/BaseRepository.kt` (`networkBoundResource`,
`fetchWithRetry`), `UserRepository.kt`, `ui/screens/MainViewModel.kt` (`userFlow`).
Note: when `queryKey` is set, `shouldFetch` is ignored, although `getCurrentUser()` passes one.

## Manual test guide

Use the new build on the emulator, with a user who is activated and can log in.

1. **One request:** open the main screen, then leave the app for more than five minutes. Unlock it. The
   backend logs one `GET /api/users/check-token`.
2. **On a round:** do the same while a round is in progress. The items, price lists, partner lists and
   partners are also requested at most once each.
3. **Refresh after a change:** select a store, load it, and start and finish a round. Each screen shows the
   new state straight away, as before.
4. **Leaving early:** unlock with a stale cache and open a tile at once. The next screen still loads.
5. **Offline:** switch the network off and unlock. The cached data is shown.

## Status

Done (2026-12-14). App only.

- `InFlightFetches` holds the latest request per cache key. `networkBoundResource` joins a request that
  was still running when it judged the key stale, so there is one request for all collectors, and they all
  get its result or its error.
- The request runs to the end even if the screen that started it is left.
- A forced refresh always sends its own request. Code that clears the cache metadata calls
  `InFlightFetches.forget` / `forgetAll` first; a replaced or forgotten request stores its data but does not
  mark it fresh. **Do the same at any new place that clears cache metadata.**
- A collector that stops at the loading state (`first()`) starts no request, as before.

**The six calls:** the user tested on the emulator, and an unlock now logs two `check-token` calls. Where
the second one comes from was not established. The user accepted this, as a small GET costs little.

Verified: app unit tests (680), `ktlintCheck` and `detekt`.
