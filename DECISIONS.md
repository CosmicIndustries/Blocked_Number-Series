# Decisions

## 2026-12-24 — Location rules instead of blocking 941 and 774 outright
Blocking just those two codes would miss the next pair the spammers pick, and blocking any area code also blocks real people there. The location rules apply only to **unknown** callers (not contacts, not on the allow list), and a soft-blocked number that calls again within 3 minutes rings, so a real person who tries twice gets through.

## 2026-12-24 — Home area codes and state are set in the app, not in the repo
The repo is public and the phone owner moves; nothing about where they live is committed. Until both are entered the location rules stay idle.

## 2026-12-24 — "Out of state" treats toll-free as not out of state
Toll-free and other non-geographic codes have no state, so the out-of-state rule lets them ring; the stricter "outside my area codes" rule still blocks them. International numbers and unassigned area codes count as out of state.

## 2026-12-24 — Area code data from libphonenumber
nationalnanpa.com wasn't reachable from the build machine. libphonenumber's geocoding data is maintained by Google and widely used; the generator script makes the table reproducible.

## 2026-12-24 — App source rebuilt, not restored
NumberBlock 1.1 lived only in a chat download. 1.2 keeps its design and preference names (`bounce`, `bounce_spoofed`, `enabled_categories`, `blocked_call_count`) and is now committed so it can't be lost again.

## 2026-12-24 — No CI job for the Java tests yet
A workflow can't be run before pushing, so none was added. `android/build.sh test` is the check to run.
