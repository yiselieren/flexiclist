package com.yiselieren.flexiclist;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "FlexiCList";
    private static final int IMPORT_FILE = 56;
    static final int EDIT_FILE = 57;
    private static final int EXPORT_FILE = 58;
    private static final String EXPORT_NAME = "exportName";
    private static final String MARKDOWN_MIME_TYPE = "text/markdown";
    private static final String[] IMPORT_MIME_TYPES = {
            MARKDOWN_MIME_TYPE, "text/x-markdown", "application/x-markdown",
            "text/plain", "application/octet-stream"
    };

    private ListView lv;
    private String pendingExportName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingExportName = savedInstanceState.getString(EXPORT_NAME);
        }

        setContentView(R.layout.activity_main);
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        lv = findViewById(R.id.main_lv);
        lv.setBackgroundColor(getResources().getColor(R.color.main_cl_bg));
        TextView emptyView = findViewById(R.id.main_tv);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setText(R.string.no_checklist);
        emptyView.setBackgroundColor(getResources().getColor(R.color.main_no_cl_bg));
        emptyView.setTextColor(getResources().getColor(R.color.main_no_cl_fg));
        emptyView.setTextSize(getResources().getDimension(R.dimen.main_nocl_fontsize));
        lv.setEmptyView(emptyView);

        File dir = getFilesDir();
        File bundledChecklist = new File(dir, "c172_hebrew.md");
        Map<File, String> checklists = Utils.checklistTitles(dir);
        if (checklists.isEmpty() && !bundledChecklist.exists()) {
            try {
                Utils.copyResource(this, R.raw.c172_hebrew, bundledChecklist);
                checklists = Utils.checklistTitles(dir);
            } catch (IOException e) {
                showFileError(R.string.checklist_save_error, e);
            }
        }
        showChecklists(checklists);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString(EXPORT_NAME, pendingExportName);
        super.onSaveInstanceState(outState);
    }

    private void refreshList() {
        showChecklists(Utils.checklistTitles(getFilesDir()));
    }

    private void showChecklists(Map<File, String> checklists) {
        ArrayList<String> names = new ArrayList<>();
        ArrayList<String> stems = new ArrayList<>();
        HashMap<String, String> titles = new HashMap<>();

        for (Map.Entry<File, String> checklist : checklists.entrySet()) {
            File file = checklist.getKey();
            names.add(file.getName());
            stems.add(Utils.fileStem(file.getName()));
            titles.put(file.getName(), checklist.getValue());
        }

        lv.setAdapter(new Adapter1(this, stems, names, titles));
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_settings) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.nothing_to_set_title)
                    .setMessage(R.string.nothing_to_set_text)
                    .setPositiveButton(R.string.ok, null)
                    .show();
        } else if (id == R.id.action_create) {
            createChecklist();
        } else if (id == R.id.action_import_url) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.not_implemented_title)
                    .setMessage(R.string.not_implemented_url)
                    .setPositiveButton(R.string.ok, null)
                    .show();
        } else if (id == R.id.action_import_file) {
            importFromFile();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    private void createChecklist() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.create_new_title)
                .setView(input)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || name.equals(".") || name.equals("..")
                            || name.equalsIgnoreCase(".md") || name.indexOf('/') >= 0
                            || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0) {
                        input.setError(getString(R.string.invalid_checklist_name));
                        return;
                    }

                    File file = new File(getFilesDir(), Utils.markdownFileName(name));
                    if (file.exists() || new File(getFilesDir(), name).exists()) {
                        input.setError(getString(R.string.already_exists_text));
                        return;
                    }

                    try {
                        Utils.copyResource(this, R.raw.template, file);
                        Intent intent = new Intent(this, Editor.class);
                        intent.putExtra("filename", file.getName());
                        dialog.dismiss();
                        startActivityForResult(intent, EDIT_FILE);
                    } catch (IOException e) {
                        showFileError(R.string.checklist_save_error, e);
                    }
                }));
        dialog.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Uri uri = resultCode == RESULT_OK && data != null ? data.getData() : null;
        if (requestCode == EDIT_FILE) {
            refreshList();
        } else if (requestCode == IMPORT_FILE && uri != null) {
            importChecklist(uri);
        } else if (requestCode == EXPORT_FILE) {
            String source = pendingExportName;
            pendingExportName = null;
            if (uri != null && source != null) {
                writeExport(source, uri);
            }
        }
    }

    private void importFromFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, IMPORT_MIME_TYPES);
        try {
            startActivityForResult(intent, IMPORT_FILE);
        } catch (ActivityNotFoundException e) {
            showFileError(R.string.document_picker_unavailable, e);
        }
    }

    private void importChecklist(Uri uri) {
        try {
            Checklist checklist;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) {
                    throw new IOException("Document provider did not open the file");
                }
                try (BufferedReader reader = Utils.utf8Reader(input)) {
                    checklist = Checklist.readMarkdown(reader);
                }
            }
            File destination = Utils.uniqueImportFile(getFilesDir(), Utils.getDisplayName(this, uri));
            Utils.saveChecklist(destination, checklist);
            refreshList();
        } catch (Checklist.FormatException e) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.checklist_import_error)
                    .setMessage(getString(R.string.checklist_format_error, e.lineNumber))
                    .setPositiveButton(R.string.ok, null)
                    .show();
        } catch (IOException | SecurityException e) {
            showFileError(R.string.checklist_import_error, e);
        }
    }

    void saveAsMarkdown(String filename) {
        pendingExportName = filename;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(MARKDOWN_MIME_TYPE)
                .putExtra(Intent.EXTRA_TITLE, markdownExportName(filename));
        try {
            startActivityForResult(intent, EXPORT_FILE);
        } catch (ActivityNotFoundException e) {
            pendingExportName = null;
            showFileError(R.string.document_picker_unavailable, e);
        }
    }

    void shareMarkdown(String filename) {
        File attachment = null;
        try {
            Checklist checklist = Utils.readChecklist(new File(getFilesDir(), filename));
            File directory = new File(getCacheDir(), "shared-checklists");
            if (!directory.isDirectory() && !directory.mkdirs()) {
                throw new IOException("Unable to create the checklist sharing directory");
            }

            attachment = File.createTempFile("checklist-", ".md", directory);
            try (OutputStream output = new FileOutputStream(attachment)) {
                Utils.writeMarkdown(output, checklist);
            }

            String displayName = markdownExportName(filename);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".checklistshare",
                    attachment, displayName);
            Intent share = new Intent(Intent.ACTION_SEND)
                    .setType(MARKDOWN_MIME_TYPE)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            share.setClipData(ClipData.newRawUri(displayName, uri));
            startActivity(Intent.createChooser(share, null));
        } catch (IOException | ActivityNotFoundException | IllegalArgumentException
                 | SecurityException e) {
            if (attachment != null) {
                attachment.delete();
            }
            showFileError(R.string.checklist_share_error, e);
        }
    }

    private static String markdownExportName(String filename) {
        return Utils.markdownFileName(Utils.fileStem(filename));
    }

    private void writeExport(String source, Uri destination) {
        try {
            Checklist checklist = Utils.readChecklist(new File(getFilesDir(), source));
            try (OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                if (output == null) {
                    throw new IOException("Document provider did not open the destination");
                }
                Utils.writeMarkdown(output, checklist);
            }
            Toast.makeText(this, R.string.checklist_export_success, Toast.LENGTH_SHORT).show();
        } catch (IOException | SecurityException e) {
            showFileError(R.string.checklist_export_error, e);
        }
    }

    private void showFileError(int message, Exception error) {
        Log.e(TAG, getString(message), error);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
