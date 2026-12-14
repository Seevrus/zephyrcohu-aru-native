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
