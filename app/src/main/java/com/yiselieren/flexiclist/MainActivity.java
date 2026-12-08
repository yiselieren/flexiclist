package com.yiselieren.flexiclist;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.BadParcelableException;
import android.os.Bundle;
import android.text.InputType;
import android.text.util.Linkify;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.core.content.IntentCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.ViewModelProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import javax.net.ssl.SSLException;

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
    private ChecklistImportViewModel checklistImport;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        checklistImport = new ViewModelProvider(this).get(ChecklistImportViewModel.class);
        if (savedInstanceState != null) {
            pendingExportName = savedInstanceState.getString(EXPORT_NAME);
        }

        setContentView(R.layout.activity_main);
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setOnClickListener(view -> showGeneralHelp());
        ViewCompat.replaceAccessibilityAction(toolbar, AccessibilityActionCompat.ACTION_CLICK,
                getString(R.string.action_help), (view, arguments) -> view.performClick());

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

        checklistImport.state().observe(this, this::onImportChanged);
        if (savedInstanceState == null) {
            handleIncomingChecklist(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingChecklist(intent);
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
        HashMap<String, String> titles = new HashMap<>();

        for (Map.Entry<File, String> checklist : checklists.entrySet()) {
            File file = checklist.getKey();
            names.add(file.getName());
            titles.put(file.getName(), checklist.getValue());
        }

        lv.setAdapter(new Adapter1(this, ChecklistOrder.load(this, names), titles));
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.findItem(R.id.action_import_url).setEnabled(!checklistImport.isImporting());
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_settings) {
            startActivity(new Intent(this, ItemSettingsActivity.class));
        } else if (id == R.id.action_help) {
            showGeneralHelp();
        } else if (id == R.id.action_help_format) {
            showFormatHelp();
        } else if (id == R.id.action_about) {
            showAbout();
        } else if (id == R.id.action_create) {
            createChecklist();
        } else if (id == R.id.action_import_url) {
            importFromUrl();
        } else if (id == R.id.action_import_file) {
            importFromFile();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    private void showGeneralHelp() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_help)
                .setMessage(R.string.general_help_message)
                .setNeutralButton(R.string.action_help_format, (dialog, which) -> showFormatHelp())
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void showFormatHelp() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.checklist_help_title)
                .setMessage(R.string.checklist_help_message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void showAbout() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.action_about)
                .setMessage(R.string.about_message)
                .setPositiveButton(R.string.ok, null)
                .show();
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            Linkify.addLinks(message, Linkify.EMAIL_ADDRESSES | Linkify.WEB_URLS);
        }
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
                        dialog.dismiss();
                        editChecklist(file.getName());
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

    private void importFromUrl() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint(R.string.checklist_url_hint);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.action_import_url)
                .setView(input)
                .setPositiveButton(R.string.checklist_import, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    URL url;
                    try {
                        url = ChecklistDownload.parseUrl(input.getText().toString());
                    } catch (MalformedURLException e) {
                        input.setError(getString(R.string.checklist_url_invalid));
                        return;
                    }
                    dialog.dismiss();
                    checklistImport.startFromUrl(url);
                }));
        dialog.show();
    }

    private void handleIncomingChecklist(Intent intent) {
        if (intent == null) {
            return;
        }

        ChecklistImportViewModel.Source source;
        Uri uri;
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            source = ChecklistImportViewModel.Source.OPEN;
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            source = ChecklistImportViewModel.Source.SHARE;
            uri = sharedFileUri(intent);
        } else {
            return;
        }

        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            showImportError(getString(R.string.checklist_external_no_file));
        } else if (!checklistImport.startFromDocument(this, uri, source)) {
            Toast.makeText(this, R.string.checklist_import_busy, Toast.LENGTH_SHORT).show();
        }
    }

    private static Uri sharedFileUri(Intent intent) {
        try {
            Uri uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri.class);
            ClipData clip = intent.getClipData();
            if (uri == null && clip != null && clip.getItemCount() > 0) {
                uri = clip.getItemAt(0).getUri();
            }
            return uri == null ? intent.getData() : uri;
        } catch (BadParcelableException | ClassCastException e) {
            return null;
        }
    }

    private void onImportChanged(ChecklistImportViewModel.ImportState state) {
        boolean importing = checklistImport.isImporting();
        findViewById(R.id.checklist_import_progress).setVisibility(importing ? View.VISIBLE : View.GONE);
        supportInvalidateOptionsMenu();
        if (state == null || importing) {
            return;
        }
        if (state.error != null) {
            int title = state.source == ChecklistImportViewModel.Source.OPEN
                    ? R.string.checklist_read_error : R.string.checklist_import_error;
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage(importError(state))
                    .setPositiveButton(R.string.ok, (dialog, which) -> checklistImport.goBack())
                    .setOnCancelListener(dialog -> checklistImport.goBack())
                    .show();
            return;
        }
        if (state.download.directory != null) {
            chooseRemoteFile(state.download.directory);
            return;
        }

        checklistImport.clearResult();
        if (state.source == ChecklistImportViewModel.Source.OPEN) {
            openChecklist(state.download.checklist, state.download.documentUri);
            return;
        }
        try {
            saveImportedChecklist(state.download.checklist, state.download.filename);
            Toast.makeText(this, R.string.checklist_import_success, Toast.LENGTH_SHORT).show();
        } catch (IOException e) {
            showFileError(R.string.checklist_save_error, e);
        }
    }

    private void openChecklist(Checklist checklist, Uri documentUri) {
        File preview = null;
        try {
            preview = File.createTempFile("opened-checklist-", ".md", getCacheDir());
            try (OutputStream output = new FileOutputStream(preview)) {
                Utils.writeMarkdown(output, checklist);
            }

            Intent viewer = new Intent(this, Items.class)
                    .setData(documentUri)
                    .putExtra("filename", preview.getName())
                    .putExtra(Items.TEMPORARY_CHECKLIST, true);
            startActivity(viewer);
        } catch (IOException | ActivityNotFoundException e) {
            if (preview != null) {
                preview.delete();
            }
            showFileError(R.string.checklist_read_error, e);
        }
    }

    private void chooseRemoteFile(ChecklistDirectory directory) {
        String[] labels = new String[directory.entries.size() + 1];
        labels[0] = "..";
        for (int index = 0; index < directory.entries.size(); index++) {
            ChecklistDirectory.Entry entry = directory.entries.get(index);
            labels[index + 1] = entry.directory ? entry.name + "/" : entry.name;
        }

        AlertDialog.Builder picker = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.checklist_url_choose_file, directory.path))
                .setItems(labels, null)
                .setNegativeButton(R.string.cancel, (dialog, which) -> checklistImport.clearResult())
                .setOnCancelListener(dialog -> checklistImport.goBack());
        if (checklistImport.canGoBack()) {
            picker.setNeutralButton(R.string.checklist_url_back, (dialog, which) -> checklistImport.goBack());
        }
        AlertDialog dialog = picker.show();
        dialog.getListView().setOnItemClickListener((list, row, position, id) -> {
            if (position == 0 && directory.parentUrl == null) {
                return;
            }
            dialog.dismiss();
            if (position == 0) {
                checklistImport.selectParent(directory);
            } else {
                checklistImport.select(directory, directory.entries.get(position - 1));
            }
        });
    }

    private String importError(ChecklistImportViewModel.ImportState state) {
        Exception error = state.error;
        if (error instanceof Checklist.FormatException) {
            int message = state.source == ChecklistImportViewModel.Source.URL
                    ? R.string.checklist_url_format_error : R.string.checklist_format_error;
            return getString(message, ((Checklist.FormatException) error).lineNumber);
        }
        if (error instanceof CharacterCodingException) {
            return getString(R.string.checklist_import_encoding_error);
        }
        if (error instanceof ChecklistDownload.HttpStatusException) {
            return getString(R.string.checklist_url_http_error,
                    ((ChecklistDownload.HttpStatusException) error).status);
        }
        if (error instanceof ChecklistDownload.SizeLimitException) {
            return getString(R.string.checklist_import_size_error);
        }
        if (state.source != ChecklistImportViewModel.Source.URL) {
            return getString(R.string.checklist_external_read_error);
        }
        if (error instanceof SSLException) {
            return getString(R.string.checklist_url_tls_error);
        }
        if (error instanceof SocketTimeoutException) {
            return getString(R.string.checklist_url_timeout);
        }
        return getString(R.string.checklist_url_download_error);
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
            saveImportedChecklist(checklist, Utils.getDisplayName(this, uri));
        } catch (Checklist.FormatException e) {
            showImportError(getString(R.string.checklist_format_error, e.lineNumber));
        } catch (IOException | SecurityException e) {
            showFileError(R.string.checklist_import_error, e);
        }
    }

    private void saveImportedChecklist(Checklist checklist, String name) throws IOException {
        File destination = Utils.uniqueImportFile(getFilesDir(), name);
        Utils.saveChecklist(destination, checklist);
        refreshList();
    }

    private void showImportError(String message) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.checklist_import_error)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    void editChecklist(String filename) {
        Intent intent = new Intent(this, Editor.class).putExtra("filename", filename);
        startActivityForResult(intent, EDIT_FILE);
    }

    void confirmDeleteChecklist(String filename, String title) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.remove_cl)
                .setMessage(getString(R.string.checklist_delete_confirm, title, filename))
                .setPositiveButton(R.string.action_delete_checklist, (dialog, which) -> {
                    if (new File(getFilesDir(), filename).delete()) {
                        ChecklistProgress.forgetSaved(this, filename);
                        refreshList();
                    } else {
                        Toast.makeText(this, R.string.checklist_delete_error, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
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
