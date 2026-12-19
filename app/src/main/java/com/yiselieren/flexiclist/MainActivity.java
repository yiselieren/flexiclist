package com.yiselieren.flexiclist;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.content.IntentCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.Map;

import javax.net.ssl.SSLException;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "FlexiCList";
    private static final String EXPORT_NAME = "exportName";
    private static final String MARKDOWN_MIME_TYPE = "text/markdown";
    private static final String[] IMPORT_MIME_TYPES = {
            MARKDOWN_MIME_TYPE, "text/x-markdown", "application/x-markdown",
            "text/plain", "application/octet-stream"
    };

    private final ActivityResultLauncher<String[]> openDocument = registerForActivityResult(
            new ActivityResultContracts.OpenDocument() {
                @NonNull
                @Override
                public Intent createIntent(@NonNull Context context, @NonNull String[] mimeTypes) {
                    return super.createIntent(context, mimeTypes).addCategory(Intent.CATEGORY_OPENABLE);
                }
            }, this::onLocalFileSelected);
    private final ActivityResultLauncher<String> createDocument = registerForActivityResult(
            new ActivityResultContracts.CreateDocument(MARKDOWN_MIME_TYPE) {
                @NonNull
                @Override
                public Intent createIntent(@NonNull Context context, @NonNull String filename) {
                    return super.createIntent(context, filename).addCategory(Intent.CATEGORY_OPENABLE);
                }
            }, this::onExportDestinationSelected);
    private final ActivityResultLauncher<Intent> editDocument = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> refreshList());

    private DisplayTheme theme;
    private Toolbar toolbar;
    private ListView lv;
    private Adapter1 checklistAdapter;
    private String pendingExportName;
    private ChecklistTransferViewModel checklistTransfer;
    private Runnable closePreparedDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        theme = DisplayTheme.load(this);
        theme.applyTo(this, false);
        super.onCreate(savedInstanceState);
        checklistTransfer = new ViewModelProvider(this).get(ChecklistTransferViewModel.class);
        if (savedInstanceState != null) {
            pendingExportName = savedInstanceState.getString(EXPORT_NAME);
        }

        setContentView(theme.isClassic() ? R.layout.activity_main : R.layout.display_main);
        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setOnClickListener(view -> showGeneralHelp());
        ViewCompat.replaceAccessibilityAction(toolbar, AccessibilityActionCompat.ACTION_CLICK,
                getString(R.string.action_help), (view, arguments) -> view.performClick());
        toolbar.setNavigationOnClickListener(view -> {
            boolean enabled = ((FlexiCListApplication) getApplication()).toggleKeepScreenOn();
            updateKeepScreenOnButton(enabled);
            Toast.makeText(this, enabled ? R.string.keep_screen_on_enabled
                    : R.string.keep_screen_on_disabled, Toast.LENGTH_SHORT).show();
        });

        lv = findViewById(R.id.main_lv);
        TextView emptyView = findViewById(R.id.main_tv);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setText(getString(R.string.no_checklist, getString(R.string.action_import_prepared)));
        if (theme.isClassic()) {
            emptyView.setBackgroundColor(ContextCompat.getColor(this, R.color.main_no_cl_bg));
            emptyView.setTextColor(ContextCompat.getColor(this, R.color.main_no_cl_fg));
            emptyView.setTextSize(getResources().getDimension(R.dimen.main_nocl_fontsize));
        }
        lv.setEmptyView(emptyView);

        SharedPreferences installed = getSharedPreferences("bundled_checklists", MODE_PRIVATE);
        installBundledChecklist(installed, "C172-Hebrew-Normal.md", R.raw.c172_hebrew_normal,
                "C172-Hebrew.md", "c172_hebrew.md");
        installBundledChecklist(installed, "C172-Hebrew-Emergency.md", R.raw.c172_hebrew_emergency);
        installBundledChecklist(installed, "C172-English.md", R.raw.c172_english);
        refreshList();

        checklistTransfer.state().observe(this, this::onImportChanged);
        checklistTransfer.exportState().observe(this, this::onExportChanged);
        if (savedInstanceState == null) {
            handleIncomingChecklist(getIntent());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (DisplayTheme.load(this) != theme) {
            recreate();
            return;
        }
        updateKeepScreenOnButton(((FlexiCListApplication) getApplication()).isKeepScreenOnEnabled());
        if (theme.isClassic()) {
            ItemAppearance.ListColors colors = ItemAppearance.ListColors.load(this);
            lv.setBackgroundColor(colors.background);
            checklistAdapter.setListColors(colors);
        }
        checklistAdapter.notifyDataSetChanged();
    }

    /** Closes the open checklist screens and returns to the checklist list. */
    static void showFrom(Context context) {
        context.startActivity(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private void updateKeepScreenOnButton(boolean enabled) {
        toolbar.setNavigationIcon(enabled ? R.drawable.ic_screen_on : R.drawable.ic_screen_off);
        if (!theme.isClassic()) {
            toolbar.getNavigationIcon().mutate().setTint(DisplayTheme.color(this,
                    enabled ? R.attr.displayHeaderAccent : R.attr.displayOnHeader));
        }
        toolbar.setNavigationContentDescription(enabled ? R.string.disable_keep_screen_on
                : R.string.enable_keep_screen_on);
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

    private void installBundledChecklist(SharedPreferences installed, String filename, int resource,
                                         String... previousFilenames) {
        if (installed.getBoolean(filename, false)) {
            return;
        }
        File dir = getFilesDir();
        File destination = new File(dir, filename);
        try {
            boolean alreadySaved = destination.exists();
            for (String previousFilename : previousFilenames) {
                if (installed.getBoolean(previousFilename, false)
                        || new File(dir, previousFilename).exists()) {
                    alreadySaved = true;
                    break;
                }
            }
            if (!alreadySaved) {
                Utils.copyResource(this, resource, destination);
            }
            installed.edit().putBoolean(filename, true).apply();
        } catch (IOException e) {
            showFileError(R.string.checklist_save_error, e);
        }
    }

    private void refreshList() {
        showChecklists(Utils.savedChecklists(this));
    }

    private void showChecklists(Map<String, ChecklistProgress> checklists) {
        ArrayList<String> names = new ArrayList<>(checklists.keySet());
        checklistAdapter = new Adapter1(this, ChecklistOrder.load(this, names), checklists);
        lv.setAdapter(checklistAdapter);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem toggleNight = menu.findItem(R.id.action_toggle_night);
        toggleNight.setVisible(!theme.isClassic());
        if (!theme.isClassic()) {
            boolean night = theme == DisplayTheme.NIGHT;
            toggleNight.setTitle(night ? R.string.action_use_day : R.string.action_use_night);
            toggleNight.setIcon(night ? R.drawable.ic_display_day : R.drawable.ic_display_night);
        }
        boolean canImport = !checklistTransfer.isImporting();
        menu.findItem(R.id.action_import_url).setEnabled(canImport);
        menu.findItem(R.id.action_import_file).setEnabled(canImport);
        menu.findItem(R.id.action_import_prepared).setEnabled(canImport);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_toggle_night) {
            (theme == DisplayTheme.NIGHT ? DisplayTheme.DAY : DisplayTheme.NIGHT).save(this);
            recreate();
        } else if (id == R.id.action_appearance) {
            startActivity(new Intent(this, AppearanceActivity.class));
        } else if (id == R.id.action_settings) {
            startActivity(new Intent(this, ItemSettingsActivity.class));
        } else if (id == R.id.action_help) {
            showGeneralHelp();
        } else if (id == R.id.action_help_format) {
            showFormatHelp();
        } else if (id == R.id.action_about) {
            showAbout();
        } else if (id == R.id.action_create) {
            createChecklist();
        } else if (id == R.id.action_reset_all_progress) {
            ChecklistProgress.resetAll(this);
            checklistAdapter.notifyDataSetChanged();
        } else if (id == R.id.action_import_url) {
            importFromUrl();
        } else if (id == R.id.action_import_file) {
            importFromFile();
        } else if (id == R.id.action_import_prepared) {
            checklistTransfer.startPreparedList();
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
                .setMessage(getString(R.string.about_message, BuildConfig.VERSION_NAME))
                .setNeutralButton(R.string.legal_documents, (ignored, which) -> LegalDocuments.show(this))
                .setPositiveButton(R.string.ok, null)
                .show();
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            Linkify.addLinks(message, Linkify.EMAIL_ADDRESSES | Linkify.WEB_URLS);
        }
    }

    private void createChecklist() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.create_new_title)
                .setView(R.layout.create_checklist_dialog)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .show();
        EditText input = dialog.findViewById(R.id.create_checklist_filename);
        CheckBox useTopics = dialog.findViewById(R.id.create_checklist_use_topics);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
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
                int template = useTopics.isChecked() ? R.raw.template : R.raw.template_flat;
                Utils.copyResource(this, template, file);
                dialog.dismiss();
                editChecklist(file.getName());
            } catch (IOException e) {
                showFileError(R.string.checklist_save_error, e);
            }
        });
    }

    private void importFromFile() {
        try {
            openDocument.launch(IMPORT_MIME_TYPES);
        } catch (ActivityNotFoundException e) {
            showFileError(R.string.document_picker_unavailable, e);
        }
    }

    private void onLocalFileSelected(Uri uri) {
        if (uri != null) {
            importDocument(uri, ChecklistTransferViewModel.Source.LOCAL_FILE);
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
                    checklistTransfer.startFromUrl(url);
                }));
        dialog.show();
    }

    private void handleIncomingChecklist(Intent intent) {
        if (intent == null) {
            return;
        }

        ChecklistTransferViewModel.Source source;
        Uri uri;
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            source = ChecklistTransferViewModel.Source.OPEN;
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            source = ChecklistTransferViewModel.Source.SHARE;
            uri = sharedFileUri(intent);
        } else {
            return;
        }

        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            showImportError(getString(R.string.checklist_external_no_file));
        } else {
            importDocument(uri, source);
        }
    }

    private void importDocument(Uri uri, ChecklistTransferViewModel.Source source) {
        if (!checklistTransfer.startFromDocument(uri, source)) {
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

    private void updateTransferProgress() {
        boolean importing = checklistTransfer.isImporting();
        boolean busy = importing || checklistTransfer.isExporting();
        View progress = findViewById(R.id.checklist_transfer_progress);
        progress.setContentDescription(getString(importing
                ? R.string.checklist_import_in_progress : R.string.checklist_export_in_progress));
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void onImportChanged(ChecklistTransferViewModel.ImportState state) {
        dismissPreparedDialog();
        updateTransferProgress();
        supportInvalidateOptionsMenu();
        if (state != null && state.source == ChecklistTransferViewModel.Source.PREPARED) {
            if (checklistTransfer.isImporting()) {
                AlertDialog loading = new AlertDialog.Builder(this)
                        .setTitle(R.string.action_import_prepared)
                        .setMessage(R.string.prepared_loading)
                        .setNegativeButton(R.string.cancel,
                                (dialog, which) -> checklistTransfer.cancelPreparedImport())
                        .setOnCancelListener(dialog -> checklistTransfer.cancelPreparedImport())
                        .show();
                closePreparedDialog = loading::dismiss;
                return;
            }
            if (state.prepared != null) {
                closePreparedDialog = PreparedChecklistPicker.show(
                        this, state.prepared, checklistTransfer);
                return;
            }
        }
        if (state == null || checklistTransfer.isImporting()) {
            return;
        }
        if (state.error != null) {
            int title = state.source == ChecklistTransferViewModel.Source.OPEN
                    ? R.string.checklist_read_error : R.string.checklist_import_error;
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage(importError(state))
                    .setPositiveButton(R.string.ok, (dialog, which) -> checklistTransfer.goBack())
                    .setOnCancelListener(dialog -> checklistTransfer.goBack())
                    .show();
            return;
        }
        if (state.download.directory != null) {
            chooseRemoteFile(state.download.directory);
            return;
        }

        checklistTransfer.clearResult();
        if (state.source == ChecklistTransferViewModel.Source.OPEN) {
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

    private void dismissPreparedDialog() {
        if (closePreparedDialog != null) {
            closePreparedDialog.run();
            closePreparedDialog = null;
        }
    }

    @Override
    protected void onDestroy() {
        dismissPreparedDialog();
        super.onDestroy();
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
                .setNegativeButton(R.string.cancel, (dialog, which) -> checklistTransfer.clearResult())
                .setOnCancelListener(dialog -> checklistTransfer.goBack());
        if (checklistTransfer.canGoBack()) {
            picker.setNeutralButton(R.string.checklist_url_back, (dialog, which) -> checklistTransfer.goBack());
        }
        AlertDialog dialog = picker.show();
        dialog.getListView().setOnItemClickListener((list, row, position, id) -> {
            if (position == 0 && directory.parentUrl == null) {
                return;
            }
            dialog.dismiss();
            if (position == 0) {
                checklistTransfer.selectParent(directory);
            } else {
                checklistTransfer.select(directory, directory.entries.get(position - 1));
            }
        });
    }

    private String importError(ChecklistTransferViewModel.ImportState state) {
        Exception error = state.error;
        if (error instanceof PreparedChecklists.IndexUnavailableException) {
            return getString(R.string.prepared_index_unavailable);
        }
        if (error instanceof PreparedChecklists.InvalidIndexException) {
            return getString(R.string.prepared_index_invalid);
        }
        if (error instanceof Checklist.FormatException) {
            int message = state.source == ChecklistTransferViewModel.Source.URL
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
        if (state.source != ChecklistTransferViewModel.Source.URL
                && state.source != ChecklistTransferViewModel.Source.PREPARED) {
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

    void showChecklistInfo(String title, String info) {
        CharSequence formatted = ChecklistInfoFormatter.format(info);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(formatted.length() == 0 ? getString(R.string.checklist_no_info) : formatted)
                .setPositiveButton(R.string.ok, null)
                .show();
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        }
    }

    void editChecklist(String filename) {
        Intent intent = new Intent(this, Editor.class).putExtra("filename", filename);
        editDocument.launch(intent);
    }

    void confirmDeleteChecklist(String filename, String title) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.remove_cl)
                .setMessage(getString(R.string.checklist_delete_confirm, title, filename))
                .setPositiveButton(R.string.action_delete_checklist, (dialog, which) -> {
                    if (new File(getFilesDir(), filename).delete()) {
                        ChecklistProgress.forgetSaved(this, filename);
                        EmergencyChecklists.set(this, filename, false);
                        refreshList();
                    } else {
                        Toast.makeText(this, R.string.checklist_delete_error, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    void saveAsMarkdown(String filename) {
        if (checklistTransfer.isExporting()) {
            Toast.makeText(this, R.string.checklist_export_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        pendingExportName = filename;
        try {
            createDocument.launch(markdownExportName(filename));
        } catch (ActivityNotFoundException e) {
            pendingExportName = null;
            showFileError(R.string.document_picker_unavailable, e);
        }
    }

    private void onExportDestinationSelected(Uri destination) {
        String filename = pendingExportName;
        pendingExportName = null;
        if (destination != null && filename != null) {
            checklistTransfer.exportToDocument(filename, destination);
        }
    }

    private void onExportChanged(ChecklistTransferViewModel.ExportState state) {
        updateTransferProgress();
        if (state == null || checklistTransfer.isExporting()) {
            return;
        }
        checklistTransfer.clearExportResult();
        if (state.error == null) {
            Toast.makeText(this, R.string.checklist_export_success, Toast.LENGTH_SHORT).show();
        } else {
            showFileError(R.string.checklist_export_error, state.error);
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

    private void showFileError(int message, Exception error) {
        Log.e(TAG, getString(message) + " (" + error.getClass().getSimpleName() + ")");
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
