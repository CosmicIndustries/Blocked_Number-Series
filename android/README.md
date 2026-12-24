# NumberBlock (Android)

A call screening app: it checks each incoming call before the phone rings, and either lets it ring, rejects it, or **bounces** it (answers silently and hangs up, so the caller can't leave a voicemail).

## Rules, first match wins
1. Emergency, crisis and service numbers (911, 988, 112, 933, 211–811, anything under 7 digits): always ring.
2. Your allow list, then saved contacts: ring.
3. Your block list, then rule set categories you switched on: blocked.
4. Caller ID that failed the carrier check (STIR/SHAKEN, Android 11+): blocked.
5. Hidden numbers: blocked only if you switch it on.
6. Outside your area codes / out of your state: blocked if switched on and set.

Rules 4–6 are soft: the same number calling again within the repeat window (default 3 minutes) rings.

## Build
See `build.sh`. `./build.sh test` runs the tests; `./build.sh apk` makes a signed APK.
