# FlexiCList

FlexiCList has Android and native iOS apps for creating, importing,
editing, and following Markdown checklists. The bundled examples are
C172-Hebrew-Normal, C172-Hebrew-Emergency, and C172-English. Each example
is added once and can be edited or deleted.
For flight operations, use the approved procedures for the specific
aircraft.

The sections below describe Android. The [iOS guide](ios/README.md)
describes the SwiftUI app, its build, tests, and platform differences.

Tap the **FlexiCList** title bar or choose **Help** from the main menu for a guide to using the app. Choose **Help format** for the Markdown checklist format.

The lightbulb at the left of the title starts off. Tap it to keep the
screen awake while using FlexiCList. Tap it again to restore the normal
screen timeout.

## Themes

Choose **Themes** from the main menu. Tap a choice to apply it and
return to the checklist list.

- **Day theme** uses dark text on a white background for bright sun. It
  is the default.
- **Night theme** uses dim colors on black for a dark cockpit.
- **Custom theme** uses your saved color palette. Choose **Customize
  colors** inside the card to edit and save the palette. Its screen
  titles use the same yellow text and purple bar as the checklist list.
  Topic and item screens share a layout across all three themes.

In Day and Night, tap the moon or sun in the title bar to switch between
them. Switching keeps your checklists and progress.

Tap the house in the title bar to return to the checklist list from any
topic or item.

In Day and Night, started topics are amber and completed topics are green
with a check mark. To show a checklist in red, open its **⋮** menu and
choose **Mark as emergency**. The mark stays on this device and is not
part of the Markdown file.

## Checklists editing

Open the **⋮** menu beside a checklist and choose **Edit**. Edit the
Markdown in the scrollable text field and tap **Save** in the top bar.
Flick up or down to scroll with momentum. The editor keeps your text
visible above the keyboard. If you go back with unsaved changes,
FlexiCList asks whether to discard them.

Editing requires clearing any progress on that checklist. FlexiCList asks
before clearing it. The editor keeps a private draft for Android to
restore with the editor screen, and checks the original file revision
before saving a restored draft. If the original changed or is missing,
choose **Save a copy** to save the draft as a new checklist. Drafts stay
on the device. The app checks for drafts inactive for seven days when
you open or refresh the checklist library.

Choose **Info** from the same menu to read the checklist’s notes.
An unavailable saved checklist keeps its place in the list. Tap it for
error details, then retry or save a copy for recovery. When a file is
missing, **Restore from file** fills the existing entry and clears its
checkmarks. The replacement and reset must both finish before the
restored checklist opens. Tap **Retry** on a pending row to resume an
interrupted restore or deletion. If a restore cannot be verified, use
**Cancel restore** to keep any available files as recovery copies. New
imports use a different filename while the missing entry exists.

To remove a checklist from your list, choose **Delete** and confirm.

## Checklist order
Open the **⋮** menu beside a checklist and choose **Move up** or **Move down**. The app remembers your order and adds new checklists at the end.
If the saved order becomes unreadable, **Recover order** saves the
displayed order as the new starting point.

## Checklists creation
Choose **Create new checklist** from the app menu and enter a filename. Clear **Use topics** to create a single list. The app opens a template in the editor, where you can set the checklist title and add items.

## Checklists import

Choose **Import from prepared list** to browse the public checklist
index. Each time you open the list, the app fetches it from GitHub Raw
on the `prepared-checklists` branch. Tap a folder to open it, then use
**Up** or Android’s Back control to return to its parent. Folder rows show
the folder name and any folder info. Checklist rows show the Markdown
title, file name, and any checklist info. Tap a checklist and choose
**OK** to download and import it, or choose **Cancel** to keep browsing.

### Publishing prepared checklists

Add UTF-8 Markdown files with `#` titles to `Checklists/` or any of its
subfolders. To describe a folder, add an optional UTF-8 file called
`INFO` without an extension. For example, `Checklists/Megido/INFO` could
contain `Megido Cessna 172`. Folder info supports `<br>`, `**bold**`, and
`&nbsp;`, just like checklist info.

An optional `order.json` lists the names of files and folders directly
inside its folder. The generator puts unlisted entries after those names
in alphabetical order. See [the root order file](Checklists/order.json)
for an example.

When a push to `master` changes files in `Checklists/` or its subfolders,
**Regenerate checklist index** publishes `index.json` and copies the
listed checklist files to `Checklists/` on the `prepared-checklists`
branch. The branch also carries a flat `Checklists/index.json` of
top-level checklists for older APKs. You can start publication manually
from the **Actions** tab.

To preview the index locally, run this from the repository root.

```sh
python3 generate-checklist-index.py
```

The script writes `build/prepared-checklists/index.json` and prints the
relative file paths, titles, and total number of checklists.

### Other ways to import

Save your checklist as a UTF-8 Markdown file (`.md`). In the app menu, choose **Import checklist from local file** and select it in Android’s file picker. FlexiCList saves a copy in its checklist list.

You can also share a Markdown checklist from another app. Choose
**FlexiCList** in the Android share menu, review the title, filename, and
source provider, then choose **Import**, **Preview**, or **Cancel**.
FlexiCList warns when the library already contains the same title.

To view a checklist directly from a file manager, choose **Open with →
FlexiCList**. The app opens it using a temporary copy.

If the file is online, choose **Import checklist from url** and paste a
file or directory address. An explicit HTTPS address stays on HTTPS.
If you leave out the scheme, FlexiCList tries HTTPS first. The app shows
the destination host and asks for permission before using HTTP, including
for explicit HTTP addresses. On GitHub, use the **Raw** link to the file.

If the server publishes a directory listing, select a `.md`,
`.markdown`, or `.txt` file or open a subfolder. The `..` entry goes up
one level and appears even when a folder has no matching files.

Imported and opened files must contain valid UTF-8 Markdown and fit
within 1 MiB, 10,000 items, and 10,000 topics. The 1 MiB limit also
applies to the Markdown the app writes. The app shows the error when
a file doesn't parse. Use **Cancel** to stop an import or file export.
Transfers automatically time out after 30 seconds.

```markdown
# Example Checklist

## Before leaving

- Keys - Pack

### Documents

- Tickets - Download

## On arrival

- Reservation - Confirm
```

Use one `#` heading for the title and a `- ` bullet for each item. Start topics with `##`. Use `###` for a subtopic and add one `#` for each deeper level, up to `######`. Put a topic’s own items before its first subtopic. For a single list, put all the bullets directly under the title.

```markdown
# Example checklist without topics

- Mixture - Lean
- RPM 1000 - Set
- Logbook - Update
```

The first ` - ` in an item separates its description and action. An item with only a description can omit the action. The app displays the action on a separate line.

### Checklist info

Add an optional Info block directly after the title. Put both markers on
their own lines. The text appears in **Info** and in the prepared list
when the checklist is published there. Ordinary whitespace collapses
to a single space. Use `<br>` for a line break, `**bold**` for bold text,
and `&nbsp;` for a nonbreaking space.

```markdown
# Example checklist

<!-- flexiclist-info
**Revision&nbsp;2**<br>
Notes about this checklist go here.
-->

- Logbook - Update
```

## Save or share a checklist

Open the **⋮** menu beside a checklist. Choose **Save as markdown** to pick where to save the `.md` file, or **Share as markdown** to send the file to another app.

After a canceled or failed export, check the destination for an empty or
incomplete file. The app keeps your saved checklist intact.

You can open, edit, save, and share checklists already stored in the older format. Saving an edit writes Markdown.

## Checklist progress

Open a topic with subtopics to see its own items and its immediate subtopics. Tap an item in that list to open it, or tap a subtopic to go deeper. A topic without subtopics opens straight to its first unchecked item.

Tap an item to mark it passed and jump to the next unchecked item,
wrapping to the beginning if needed. When every item in the topic or
single-layer checklist has passed, the app returns to the previous
screen. **Forward** advances one item without changing progress and
returns to the previous screen from the last item. Tap **Passed. Tap
here to uncheck** to uncheck an item and advance.

When a full instruction needs more room, scroll through it, then tap
**Check item** at the bottom. If a progress change cannot be saved, the
app shows an error with the option to retry.

Swipe right across the item to return to the previous screen without
changing progress. Swipe left when the item text is right to left.

Saved checklist progress survives ordinary launches. **Installation and
upgrades clear checkmarks.** Your checklist files and settings are kept.
The main screen shows a progress bar and count such as `3/8 passed`.
Temporary previews keep checkmarks for the latest opened revision and
any older revisions still open during the current app session. Preview
checkmarks start fresh when Android restarts the app process.
If saved progress becomes unreadable, you can still read and navigate
checklists. Choose **Reset all progress** to start fresh and preserve
the unreadable file for recovery.

If a checklist was edited while one of its topics was open, FlexiCList
reopens the topic when its heading path is still unique. When the topic
cannot be identified, the app returns to the current topic list.

Topic cards show a progress bar and display a check mark when complete.
Each topic’s progress and item count include any subtopics. Partly
completed topics show a passed/total badge when item counts are enabled.
A checklist without topics opens straight to its first unchecked item,
or to its first item if all have passed. **Reset all** is at the top of
the main topic list or the item screen for a checklist without topics.

## Item appearance

Checklist and topic names shrink to fit on one line. In Day and Night,
checklist names wrap at full size instead. When a name still
needs more space at the minimum font size, it wraps onto multiple lines.
In both lists, left-to-right titles align left and right-to-left titles
align right. The item count or progress summary sits on the opposite
side of each row.
A chevron marks topics with subtopics and points in the reading direction.

Open **Settings** to change the maximum item font size, topic item counts,
and Back and Forward order. These settings apply to every theme. Leave
the font size blank to use automatic sizing.

In **Themes → Customize colors**, set the item background and text
colors, the general list background, and the colors for unchecked,
partially checked, and checked topics. Enter a hex value such as
`#404080` or tap **Choose color** and select a swatch. Tap **Custom color**
to adjust hue, saturation, and brightness. Check the preview before
saving. The default partially checked color is `#FFFF80`. The unchecked
and checked colors also appear on item borders and status controls.

Turn off **Show item counts in topics** and tap **Save** to hide the count badges on the topic list.

By default, right-to-left items show **Forward** on the left and **Back** on the right. To keep **Back** on the left for every item, turn off **Swap Back and Forward for right-to-left text** in **Settings** and tap **Save**.

## Build

With JDK 17 and Android SDK Platform 35 installed, run `./gradlew assembleDebug` from the project root. Set `ANDROID_HOME` to the SDK directory. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Run `./gradlew :app:testDebugUnitTest :app:lintDebug` for the Android
regression tests and lint check.

## License and privacy

The original project was published with the GNU General Public License version 2 text. Bundled libraries carry their own licenses and attributions. See the [project license](LICENSE), [third-party notices](THIRD_PARTY_NOTICES.txt), and [release instructions](RELEASING.md) for the terms and outstanding permissions for public distribution.

The [privacy policy](PRIVACY.md) explains local storage, file sharing, URL imports, and Android backup. It is also available offline in the app under **About → Privacy and licenses**.
