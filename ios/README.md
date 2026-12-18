# FlexiCList for iOS

A native SwiftUI app for iPhone and iPad, with iOS 17 or later as the
deployment target. It has no third-party package dependencies and shares
the Android app's bundled Markdown checklists directly from source.

The app icon uses the Android launcher's vector paths and background.
The opaque 1024-pixel asset is included in the source. After changing the
Android icon, regenerate it with `python3 ios/generate-icon.py` from the
repository root. Regeneration needs `rsvg-convert` and ImageMagick;
ordinary Xcode builds use the included asset. iOS applies its own mask.

## Use

Open a checklist and a topic to start with the first unchecked item.
Topics with subtopics open a list of their own items and child topics.
Tap a direct item to start at that item. Each group's count and colored
progress include all its descendants. Use Back to return to its parent.
Flat checklists open the item screen directly. Tap an item to mark it
passed and move to the next unchecked item, wrapping around if needed.
After the last unchecked item, the app returns to the previous screen.
Back and Forward move without changing progress. Passed unchecks the
current item and advances. Reset clears the whole checklist's progress
after confirmation.

The main menu creates a checklist, imports a file or HTTPS URL, and opens
Settings or Help. Use Edit in the library to reorder checklists. The menu
beside each checklist shows its **Info** and lets you edit, export,
share, or delete it. The editor uses the Markdown format documented in
the [main guide](../README.md).
About is a separate menu entry with the version, the Android app's
description, maintainer contact, source link, and privacy/license documents.
Omit all `##` headings to make a flat list.
Use `###` through `######` for subtopics, adding one `#` per level without
skipping levels. A topic can contain both direct items and subtopics.
Export and editing preserve this hierarchy. Older saved libraries and
their progress remain compatible with this format.

Files imports and Open in copy the selected document into the library.
Save as Markdown exports a `.md` file. Share sends a Markdown document
through the system share sheet. Neither exports progress or settings.
Imported text must be UTF-8 and at most 1 MiB. URL imports accept direct
HTTPS file links, follow only HTTPS redirects, and have a 30-second
resource timeout. Addresses without a scheme use HTTPS.

Settings controls list and item colors, text size, topic counts, and RTL
navigation. Text responds to Dynamic Type; long items scroll. The first
strong letter of an item determines its text and optional button order.
The general application interface is English.

Default colors match Android: teal lists, red unchecked topics with green
progress filling from the left, and dark blue items with cyan descriptions
and yellow actions. Navigation buttons are red with yellow text. The
first iOS version's system color defaults are upgraded automatically;
custom colors and checklist progress are retained. Restore default
appearance in Settings restores the Android palette.

Checklists, order, and progress are stored atomically in
`Application Support/FlexiCList/library.json`. Settings use UserDefaults.
Disk operations run on a separate actor. Failed saves keep the previous
state and show an error. An unreadable library is left unchanged.
New writes use library format version 2 for nested topics; version 1
libraries still load without rewriting them. Earlier app versions reject
version 2 instead of flattening its hierarchy on a downgrade.
Unchanged item text retains its progress after edits; repeated topics and
items have distinct identities based on their text and occurrence order.
Changing the text or topic of an item gives it a new progress identity.

## Build

Install Xcode with the iOS SDK and XcodeGen. From the repository root:

```sh
xcodegen generate --spec ios/project.yml
caffeinate -i xcodebuild \
  -project ios/FlexiCList.xcodeproj -scheme FlexiCList \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath /tmp/flexiclist-derived \
  CODE_SIGNING_ALLOWED=NO build
```

Open `ios/FlexiCList.xcodeproj` in Xcode, select an iPhone or iPad
simulator, and run the FlexiCList scheme. The generated project is ignored;
change `project.yml` and regenerate it when target settings change.

A physical device needs your own local signing configuration. Do not put
team IDs, certificates, device identifiers, or profiles in tracked files.
This change does not include signing, device installation, or publication.

## Verification

Run the model, import-address, and storage tests on the Mac:

```sh
caffeinate -i swift test --package-path ios
```

These cover the bundled checklists, Unicode, flat and topic Markdown,
invalid input, size boundaries, duplicate identities, edit preservation,
concurrent progress updates, reload, reset, deletion, corrupt storage,
and failed writes.

Run UI tests against an installed simulator runtime; choose an available
name and OS shown by `xcrun simctl list devices available`:

```sh
caffeinate -i xcodebuild \
  -project ios/FlexiCList.xcodeproj -scheme FlexiCList \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro,OS=26.4' \
  -derivedDataPath /tmp/flexiclist-derived \
  -parallel-testing-enabled NO CODE_SIGNING_ALLOWED=NO test
```

UI tests create their own named checklists and cover nested navigation,
mixed direct items and subtopics, aggregate counts, completion, progress
after relaunch and edits, reset, invalid input, and flat lists. They also
open Hebrew text in landscape with an accessibility text size.
They add data to the simulator app, so use a development simulator.

## Platform differences and remaining checks

- The iOS importer accepts Markdown. Convert Android's older saved format
  to Markdown with Android export first.
- URL directory browsing and unencrypted HTTP import are not implemented.
- There is no dedicated Share extension, account, cross-device sync, or
  voice mode. Files can be imported or opened through document handling.
- Live URL servers, external file providers, and share destinations need
  manual integration checks. Simulator tests do not verify a real device.
- Review the [release requirements](../RELEASING.md), including the
  bundled checklist permissions, before distributing the app.

The iOS [privacy policy](Privacy.md) and [notices](THIRD_PARTY_NOTICES.txt)
are included in Help, together with the repository license.
