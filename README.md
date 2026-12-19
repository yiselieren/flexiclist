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

## Appearance

Choose **Appearance** from the main menu to pick a look:

- **Day** uses dark text on a white background for bright sun. It is the
  default.
- **Night** uses dim colors on black for a dark cockpit.
- **Classic** is the original FlexiCList design, including the colors set
  in **Settings**.

In Day and Night, tap the moon or sun in the title bar to switch between
them. Switching keeps your checklists and progress.

In Day and Night, tap the house in the title bar to return to the
checklist list from any topic or item.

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

Choose **Info** from the same menu to read the checklist’s notes.

To remove a checklist from your list, choose **Delete** and confirm.

## Checklist order
Open the **⋮** menu beside a checklist and choose **Move up** or **Move down**. The app remembers your order and adds new checklists at the end.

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

You can also share a Markdown checklist from another app. Choose **FlexiCList** in the Android share menu to import the file into your checklist list.

To view a checklist directly from a file manager, choose **Open with → FlexiCList**. The app opens it using a temporary copy. Shared and opened files can be up to 1 MiB.

If the file is online, choose **Import checklist from url** and paste a file or directory address. You can leave out the scheme. The app tries HTTPS first and retries over HTTP if the HTTPS connection is unavailable. On GitHub, use the **Raw** link to the file.

If the server publishes a directory listing, select a `.md`, `.markdown`, or `.txt` file or open a subfolder. The `..` entry at the top goes up one level and appears even when the directory has no matching files. Selected files must contain UTF-8 Markdown in the format below and be at most 1 MiB. Open **Help format** in the app menu to see a Markdown example.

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

You can open, edit, save, and share checklists already stored in the older format. Saving an edit writes Markdown.

## Checklist progress

Open a topic with subtopics to see its own items and its immediate subtopics. Tap an item in that list to open it, or tap a subtopic to go deeper. A topic without subtopics opens straight to its first unchecked item.

Tap an item to mark it passed and jump to the next unchecked item, wrapping to the beginning if needed. When every item in the topic or single-layer checklist has passed, the app returns to the previous screen. **Forward** advances one item without changing progress and returns to the previous screen from the last item. In Classic, a green frame and the **Passed (tap to uncheck)** button identify passed items. In Day and Night, the whole card turns green and the button reads **Passed, tap to uncheck**. Tap the button to uncheck the item and advance.

Swipe right across the item to return to the previous screen without
changing progress. Swipe left when the item text is right to left.

Progress is saved between app sessions. The main screen shows checklist
titles, with a progress bar followed by a count such as `3/8 passed`.

In Classic, the passed color fills each topic row from the left in
proportion to the items passed, with the unchecked color on the right.
Day and Night show a progress bar in each topic card instead.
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

The colors in **Settings** apply to the Classic appearance. The font size,
item counts, and Back and Forward order apply to every appearance.

Open **Settings** to change the item screen’s maximum font size, background color, and the text colors for descriptions and actions. Leave the size blank to use automatic sizing. Enter a hex value such as `#404080` or tap **Choose color** and select a swatch. Tap **Custom color** in the palette to adjust the hue, saturation, and brightness. Check the preview before saving.

Settings also lets you change the general list background and the colors used for unchecked and passed topics.

Turn off **Show item counts in topics** and tap **Save** to hide the count badges on the topic list.

By default, right-to-left items show **Forward** on the left and **Back** on the right. To keep **Back** on the left for every item, turn off **Swap Back and Forward for right-to-left text** in **Settings** and tap **Save**.

## Build

With JDK 17 and Android SDK Platform 35 installed, run `./gradlew assembleDebug` from the project root. Set `ANDROID_HOME` to the SDK directory. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## License and privacy

The original project was published with the GNU General Public License version 2 text. Bundled libraries carry their own licenses and attributions. See the [project license](LICENSE), [third-party notices](THIRD_PARTY_NOTICES.txt), and [release instructions](RELEASING.md) for the terms and outstanding permissions for public distribution.

The [privacy policy](PRIVACY.md) explains local storage, file sharing, URL imports, and Android backup. It is also available offline in the app under **About → Privacy and licenses**.
