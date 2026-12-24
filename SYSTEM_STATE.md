# System state

Last updated: 2026-12-24

- `blocked_numbers.json` (root): 70 rules — 31 emergency, 19 toll-free, 12 special, 4 premium, 2 reserved, 2 spam (numbers ending 0000). This is the file the app syncs. `data/blocked_numbers.json` uses an older schema the Python loader can't read.
- `nanp_area_codes.json` (root): 463 NANP area codes → state/province/country. Synced by the app.
- `android/`: NumberBlock 1.2 source (package `com.cosmicindustries.numberblock`, minSdk 29, targetSdk 34). The signing key is kept outside this repo; a build signed with a different key can't install over an existing one.
- Python package: known broken before this change. The `.py` files sit at the repo root but import `blocked_numbers`, so `pytest` fails at collection and the Python CI job fails. Not changed here.
