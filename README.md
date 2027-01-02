# Cleaner SMS

A fast, private, offline SMS app for Android — Material 3 Expressive, no accounts, no ads, no network access.

<table>
  <tr>
    <td><img src="docs/screenshots/inbox.png" alt="Inbox" width="220"/></td>
    <td><img src="docs/screenshots/reminders.png" alt="Reminders" width="220"/></td>
    <td><img src="docs/screenshots/search.png" alt="Bottom search" width="220"/></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/settings.png" alt="Settings" width="220"/></td>
    <td><img src="docs/screenshots/settings-inbox.png" alt="OTP auto-delete" width="220"/></td>
    <td><img src="docs/screenshots/stats.png" alt="Stats" width="220"/></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/thread.png" alt="Conversation" width="220"/></td>
    <td><img src="docs/screenshots/new-message.png" alt="New message" width="220"/></td>
    <td><img src="docs/screenshots/settings-about.png" alt="About and What's new" width="220"/></td>
  </tr>
</table>

## Features

- **Clean inbox** — All, personal, services and OTPs tabs; unread markers; pin, mute or block senders
- **On-device spam check** — suspected scam texts get an inline red warning on that exact message with a local “Looks fine” dismiss; nothing is auto-deleted or blocked
- **Block-list import** — bring blocked senders in from this phone, a pasted list or a text/CSV file; blocked messages stay in Blocked, never deleted
- **Reminders** — payment, delivery and expiry dates pulled from your messages into a date strip and timeline
- **OTP tools** — dedicated OTPs tab, standard-style OTP notifications with a “Copy 12345” action, inline auto-delete presets (12 hours to 30 days)
- **Bottom search** — the floating nav turns into a search box; fuzzy matching, sender filters, unread only
- **Stars, Trash & stats** — starred messages, a recycle bin with restore, and private on-device stats
- **Dual SIM** — choose SIM 1 or 2 per message, with SIM badges on every conversation
- **Private by design** — everything stays on your phone; no internet permission, local backup and restore
- **Material 3 Expressive** — Allo typeface, one blue palette, glass bottom bar, light and dark themes, snappy motion

## Install

Download the latest APK from the Releases page — Android 13 or newer. It needs SMS permissions and to be set as the default SMS app.

## Build

```bash
./gradlew assembleRelease
```
