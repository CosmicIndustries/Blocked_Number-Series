# Rollback

## 2026-12-24 — NumberBlock 1.2 / area code table
Rollback point: commit `e76a508` (main before this change).

- Undo in the repo: `git revert <this commit>` and push. The app keeps working: a phone that already synced keeps its saved `nanp_area_codes.json`; a sync after the revert fails on the missing file and keeps the old files.
- Undo on the phone: in NumberBlock untick "Block unknown callers outside my area codes" and "…from out of state", tap Save. Or uninstall 1.2 and reinstall 1.1 (1.1 and 1.2 are signed with different keys, so uninstall first).
- Nothing outside this repo was changed.
