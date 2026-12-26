# FlexiCList Privacy Policy

This policy describes the Android app. The native iOS app has a separate
[privacy policy](ios/Privacy.md), also included in its Help screen.

FlexiCList is maintained by Alex Rezinsky. Contact alexrez@gmail.com with privacy questions or requests.

## Checklists, progress, and settings

FlexiCList stores saved checklists, checklist order, passed items,
editor drafts, and settings in Android’s private app storage. It may
cache a temporary copy of a checklist opened from another app and
associate preview checkmarks in memory with local hashes of the document
identifier and checklist revision. The latest opened revision and any
revisions still open can retain checkmarks for the current app session.

FlexiCList has no accounts, ads, analytics, or crash-reporting service. The maintainer receives information you choose to send when you contact them.

## URL import

When you open the prepared checklist list, FlexiCList fetches the public
index from GitHub’s raw HTTPS endpoint. After you confirm an import, it
fetches the selected file. GitHub receives the requested paths and
connection information such as your IP address.

When you import a checklist from a URL or browse its directory,
FlexiCList connects directly to the server you select and may follow
redirects to other servers. Those servers receive the requested path and
query and ordinary connection information such as your IP address.
For addresses without a protocol, the app tries HTTPS first. Before
using unencrypted HTTP, it shows the destination host and asks for
permission. Explicit HTTPS addresses use encrypted connections.

## Open, save, and share

Android’s file picker and share menu give FlexiCList access to individual files or destinations you select. Your document provider or receiving app may store or transmit a copy under its own terms. A shared export can leave a temporary copy in FlexiCList’s private cache.

## Retention, backups, and deletion

FlexiCList keeps saved checklists, settings, and progress until you delete or reset them. Delete a saved checklist from its menu, use Reset all progress to clear passed items, or clear FlexiCList’s storage in Android Settings to remove its local data. You can clear temporary copies in Android Settings under the app’s cache controls.

If Android backup or device transfer is enabled, Android can include
saved checklists, progress, and settings. FlexiCList clears checkmarks
on installation or upgrade. Drafts stay on the device and
are excluded from backup and transfer. FlexiCList checks for abandoned
drafts older than seven days during library access, at most once an hour
after a successful check. It retries failed cleanup on later library
access. Manage backups through Android and your backup provider and
exported copies at their destinations.
