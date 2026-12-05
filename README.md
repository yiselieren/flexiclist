# Flexible checklist

This is a general checklist application. Checklist itself can be imported from any external file or just created/edited in the application. One checklist (Cessna172, Hebrew version) is already included in application - if you don't need it just delete it in a main screen.

## Checklists editing
Use "Edit" icon in right of a checklist name in order to edit it

## Checklists creation
Use "Menu" -> "Create new checklist" and specify name (this is only a filename, title you can specify in a checklist itself). The empty template for a checklist will be created. Just edit it using edit button

## Checklists import
Save your checklist as a UTF-8 Markdown file (`.md`). In the app menu, choose **Import checklist from file** and select it.

```markdown
# Example Checklist

## Engine Settings

- Mixture - Lean
- RPM 1000 - Set

## Paperwork

- Logbook - Update
```

Use one `#` heading for the title, a `##` heading for each topic, and a `- ` bullet for each item. The first ` - ` in an item separates its description and action. An item with only a description can omit the action.

## Checklist export

Choose **Export checklist to file** in the app menu, select a checklist, and choose where to save the `.md` file. You can open, edit, and export checklists already saved in the older format. Saving an edit writes Markdown. Checked items are tracked in the app while you use a checklist.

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
