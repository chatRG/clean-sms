# Keeping this fork upstream-friendly

This repository is a fork of [praveenpuglia/clean-sms](https://github.com/praveenpuglia/clean-sms).
Its `main` carries the fork's own changes (UI fixes) on top of the upstream history, so upstream
releases can be pulled in at any time.

## Remotes

| remote | points at | purpose |
| --- | --- | --- |
| `origin` | `https://github.com/chatRG/clean-sms` | this fork; `main` publishes here |
| `upstream` | `https://github.com/praveenpuglia/clean-sms` | the original repo; `main` (and feature branches) |

## Pulling upstream changes

Run the helper script from the repo root:

```bash
scripts/sync-upstream.sh            # fetch upstream and merge upstream/main into main
scripts/sync-upstream.sh --check    # only fetch and report how far behind/ahead main is
```

Or do it by hand:

```bash
git fetch upstream --tags
git checkout main
git merge upstream/main
```

Resolve any conflicts (see below), run `./gradlew testDebugUnitTest lintDebug`, then
`git push origin main`.

Rules that keep this working:

- **Never rebase or force-push `main`.** New work lands as normal commits on top of upstream's
  history; upstream commits stay in the ancestry, so a future `git merge upstream/main` is a real
  merge, not a history rewrite.
- **Keep the diff additive.** New shared pieces live in new files (`ui/components/`,
  `ui/theme/Spacing.kt`, `ui/theme/MoneyColors.kt`, `ui/DateFormats.kt`, `ui/RowClickable.kt`,
  `ui/adaptive/Adaptive.kt`) and new strings live in new `res/values/strings_ui_*.xml` files, so
  upstream edits to existing files mostly merge cleanly. Only touch existing files where the fix
  belongs there, and keep those edits small and local.
- **No build-system or dependency churn** unless a feature needs it; we currently add none.
- **Keep upstream test tags/strings working** unless the fix intentionally changes the copy or
  layout; update the matching test in the same commit.

## If a merge conflicts

`ui/inbox/InboxScreen.kt`, `ui/thread/ThreadDetailScreen.kt`, `ComposerBar.kt`, `SettingsActivity.kt`,
`ui/newmessage/NewMessageScreen.kt`, `ui/highlights/HighlightsScreen.kt` and `MainActivity.kt` are the
files upstream also edits most often. Resolve by keeping upstream's new feature code and re-applying
our local fix on top of it; the audit fixes they carry are listed in the commit messages. After
resolving:

```bash
./gradlew testDebugUnitTest lintDebug
git add -A && git commit --no-edit
```
