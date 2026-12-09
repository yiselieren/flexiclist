# Flexible checklist

This is a general checklist application. Checklist itself can be imported from any external file or just created/edited in the application. One checklist (Cessna172, Hebrew version) is already included in application - if you don't need it just delete it in a main screen.

Tap the **FlexiCList** title bar or choose **Help** from the main menu for a guide to using the app. Choose **Help format** for the Markdown checklist format.

## Checklists editing
Open the **⋮** menu beside a checklist and choose **Edit**. To remove it from your list, choose **Delete** and confirm.

## Checklist order
Open the **⋮** menu beside a checklist and choose **Move up** or **Move down**. The app remembers your order and adds new checklists at the end.

## Checklists creation
Choose **Create new checklist** from the app menu and enter a filename. Clear **Use topics** to create a single list. The app opens a template in the editor, where you can set the checklist title and add items.

## Checklists import
Save your checklist as a UTF-8 Markdown file (`.md`). In the app menu, choose **Import checklist from local file** and select it in Android’s file picker.

You can also share a Markdown checklist from another app. Choose **FlexiCList** in the Android share menu to import the file into your checklist list.

To view a checklist directly from a file manager, choose **Open with → FlexiCList**. The app opens it using a temporary copy. Shared and opened files can be up to 1 MiB.

If the file is online, choose **Import checklist from url** and paste a file or directory address. You can leave out the scheme. The app tries HTTPS first and retries over HTTP if the HTTPS connection is unavailable. On GitHub, use the **Raw** link to the file.

If the server publishes a directory listing, select a `.md`, `.markdown`, or `.txt` file or open a subfolder. The `..` entry at the top goes up one level and appears even when the directory has no matching files. Selected files must contain UTF-8 Markdown in the format below and be at most 1 MiB. Open **Help format** in the app menu to see a Markdown example.

```markdown
# Example Checklist

## Engine Settings

- Mixture - Lean
- RPM 1000 - Set

## Paperwork

- Logbook - Update
```

Use one `#` heading for the title and a `- ` bullet for each item. Group every item under `##` topic headings or put all the bullets directly under the title for a single list.

```markdown
# Example checklist without topics

- Mixture - Lean
- RPM 1000 - Set
- Logbook - Update
```

The first ` - ` in an item separates its description and action. An item with only a description can omit the action. The app displays the action on a separate line.

## Save or share a checklist

Open the **⋮** menu beside a checklist. Choose **Save as markdown** to pick where to save the `.md` file, or **Share as markdown** to send the file to another app.

You can open, edit, save, and share checklists already stored in the older format. Saving an edit writes Markdown.

## Checklist progress

Tap an item to mark it passed and jump to the next unchecked item, wrapping to the beginning if needed. When every item in the topic or single-layer checklist has passed, the app returns to the previous screen. **Forward** advances one item without changing progress and returns to the previous screen from the last item. A green frame and the **Passed (tap to uncheck)** button identify passed items. Tap the button to uncheck the item and advance.

Progress is saved between app sessions. The main screen shows a progress bar and a passed/total count across each whole checklist. On the topic list, green fills each row from the left in proportion to the items passed, with red on the right for the items still unchecked. Partly completed topics show a passed/total badge when item counts are enabled and open at the first unchecked item. A checklist without topics opens straight to its first unchecked item, or to its first item if all have passed. **Reset all** is at the top of the topic list or the item screen for a checklist without topics.

## Item appearance

Open **Settings** to change the item screen’s maximum font size, background color, and the text colors for descriptions and actions. Leave the size blank to use automatic sizing. Enter colors as hex values such as `#404080` and use the preview before saving.

Turn off **Show item counts in topics** and tap **Save** to hide the count badges on the topic list.

By default, right-to-left items show **Forward** on the left and **Back** on the right. To keep **Back** on the left for every item, turn off **Swap Back and Forward for right-to-left text** in **Settings** and tap **Save**.

## Thanks to:

*   Follow files:
**    FileListFragment.java
**    FileLoader.java
**    FileChooserActivity.java
**    FileUtils.java
**    LocalStorageProvider.java
**    FileListAdapter.java
**    open_file_dialog_item_layout.xml
are borrowed from the https://github.com/iPaulPro/aFileChooser.git project. See
    LICENSE-aFileChooser.txt
    README-aFileChooser.md
    LICENSE-IANLAKE.txt
for details

* AutoResizeTextView.java based on this thread in stackoverflow.com
https://stackoverflow.com/questions/5033012/auto-scale-textview-text-to-fit-within-bounds
