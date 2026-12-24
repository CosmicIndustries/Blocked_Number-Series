# Changelog

## 2026-12-24 — NumberBlock 1.2 and the area code table

**Why:** spam calls started coming from 941 (Florida) and 774 (Massachusetts) numbers. Asked for: block out-of-state and out-of-area-code callers, update both the app and the rule set.

### Rule set (repo root, synced by the app)
- Added `nanp_area_codes.json`: every NANP area code (463) mapped to its US state, Canadian province or country code; toll-free and other non-geographic codes have `region: null`. 941 = FL, 774 = MA; Georgia = 229 404 470 478 678 706 762 770 912 943.
- Added `scripts/gen_area_codes.py`, which rebuilds that file from libphonenumber's geocoding data (`pip install phonenumbers`, then `python3 scripts/gen_area_codes.py nanp_area_codes.json`).
- `blocked_numbers.json` is unchanged.

### App (`android/`, new in this repo)
- NumberBlock 1.2 source, versionCode 3. Rebuilt from the 1.1 design (CallScreeningService, bounce = answer and hang up so no voicemail, failed-caller-ID check, rule set sync) because the 1.1 source was never committed.
- New: block unknown callers outside your area codes, and/or from out of state. Both settings are on, and do nothing until you enter your area codes and state in the app.
- New: contacts always ring (checked with READ_CONTACTS as well as by Android itself), allow list and block list (numbers or prefixes; `478` alone allows that whole area code), repeat-call pass (same number calling again within 3 minutes rings), test-a-number box, recent blocked calls log.
- Emergency, crisis and N11 numbers (911, 988, 112, 933, 211-811) and any code under 7 digits are never blocked.
- Sync now downloads both `blocked_numbers.json` and `nanp_area_codes.json`, and keeps the old files if either is bad.
- `android/build.sh` builds without Gradle or the Google SDK download; `android/test/MatcherTest.java` has 66 checks.

### Tests run
- `ANDROID_ALL_JAR=… android/build.sh test` → 66 passed, 0 failed (decision logic and both data files).
- `android/build.sh apk` → signed APK (v3 signature), `aapt dump badging` shows package, versions and permissions as above.
- `scripts/gen_area_codes.py` re-run gives an identical table; flake8 syntax checks pass.
- Not run: the app on a phone or emulator.
