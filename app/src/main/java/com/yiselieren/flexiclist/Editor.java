package com.yiselieren.flexiclist;

import android.graphics.text.LineBreaker;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.Layout;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.File;
import java.util.UUID;

public class Editor extends AppCompatActivity implements TextWatcher {
    private static final String DRAFT_ID = "draftId";
    private static final String SELECTION_START = "selectionStart";
    private static final String SELECTION_END = "selectionEnd";
    private static final String TOP_OFFSET = "topOffset";
    private static final String CLOSE_AFTER_LOAD = "closeAfterLoad";
    private static final String CONFLICT = "conflict";

    private ChecklistEditorViewModel editor;
    private EditText editText;
    private MaterialToolbar toolbar;
    private MenuItem saveItem;
    private MenuItem saveCopyItem;
    private View progress;
    private String originalText;
    private boolean edited;
    private boolean saving;
    private boolean loading = true;
    private boolean closeAfterLoad;
    private boolean conflict;
    private String draftId;
    private Bundle restoredUi;
    private final Runnable saveDraft = this::persistDraft;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme theme = DisplayTheme.load(this);
        theme.applyTo(this, false);
        super.onCreate(savedInstanceState);
        String filename = getIntent().getStringExtra("filename");
        if (filename == null) {
            finish();
            return;
        }

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.editor_layout);
        View root = findViewById(R.id.editor_screen);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        toolbar = findViewById(R.id.edit_toolbar);
        if (theme.isClassic()) {
            toolbar.setTitleTextAppearance(this, R.style.TextAppearance_FlexiCList_CustomToolbarTitle);
            toolbar.setTitleTextColor(ContextCompat.getColor(this, R.color.main_title_fg));
            toolbar.setTitleCentered(true);
        }
        toolbar.setNavigationOnClickListener(view -> requestClose());
        saveItem = toolbar.getMenu().findItem(R.id.edit_save);
        saveItem.setEnabled(false);
        saveItem.setOnMenuItemClickListener(menuItem -> {
            editor.save(editText.getText().toString());
            return true;
        });
        saveCopyItem = toolbar.getMenu().findItem(R.id.edit_save_copy);
        saveCopyItem.setOnMenuItemClickListener(menuItem -> {
            saveCopy();
            return true;
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                requestClose();
            }
        });

        progress = findViewById(R.id.edit_progress);
        editText = findViewById(R.id.edit_txt);
        if (Build.VERSION.SDK_INT >= 29) {
            editText.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE);
        }
        if (Build.VERSION.SDK_INT >= 23) {
            editText.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        }
        editText.setEnabled(false);
        editor = new ViewModelProvider(this).get(ChecklistEditorViewModel.class);
        restoredUi = savedInstanceState;
        closeAfterLoad = savedInstanceState != null && savedInstanceState.getBoolean(CLOSE_AFTER_LOAD);
        conflict = savedInstanceState != null && savedInstanceState.getBoolean(CONFLICT);
        draftId = savedInstanceState == null ? null : savedInstanceState.getString(DRAFT_ID);
        try {
            draftId = draftId == null ? UUID.randomUUID().toString() : UUID.fromString(draftId).toString();
        } catch (IllegalArgumentException e) {
            draftId = UUID.randomUUID().toString();
        }
        editor.state().observe(this, this::render);
        editor.draftFailed().observe(this, failed -> {
            if (Boolean.TRUE.equals(failed)) {
                Toast.makeText(this, R.string.editor_draft_save_error, Toast.LENGTH_LONG).show();
                editor.acknowledgeDraftFailure();
            }
        });
        editor.open(new File(getFilesDir(), filename), draftId,
                savedInstanceState == null ? null : savedInstanceState.getString("draftText"));
    }

    private void render(ChecklistEditorViewModel.State state) {
        loading = state.status() == ChecklistEditorViewModel.Status.LOADING;
        switch (state.status()) {
            case READ_FAILED:
                new AlertDialog.Builder(this)
                        .setTitle(R.string.checklist_read_error)
                        .setMessage(ChecklistErrors.read(this, state.error()))
                        .setPositiveButton(R.string.ok, (dialog, which) -> finish())
                        .setOnCancelListener(dialog -> finish())
                        .show();
                return;
            case SAVED:
                setResult(RESULT_OK);
                finish();
                return;
            default:
                break;
        }
        if (originalText == null && state.document() != null) {
            showDocument(state.document());
        }
        conflict |= state.status() == ChecklistEditorViewModel.Status.CONFLICT;
        saving = state.status() == ChecklistEditorViewModel.Status.SAVING;
        boolean busy = saving || loading;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        editText.setEnabled(originalText != null && !busy);
        updateSaveAction();

        if (closeAfterLoad && !busy) {
            closeAfterLoad = false;
            editor.clearSaveError();
            requestClose();
        } else if (state.status() == ChecklistEditorViewModel.Status.SAVE_FAILED
                || state.status() == ChecklistEditorViewModel.Status.CONFLICT
                || state.status() == ChecklistEditorViewModel.Status.PROGRESS_CHANGED) {
            showSaveError(state);
            editor.clearSaveError();
        }
    }

    private void showDocument(ChecklistEditorViewModel.Document document) {
        originalText = document.markdown();
        toolbar.setTitle(document.title());
        String draft = editor.retainedText() == null ? document.restoredText() : editor.retainedText();
        edited = draft != null;
        editText.setText(edited ? draft : originalText);
        Bundle ui = restoredUi;
        if (ui != null) {
            editText.setSelection(safeOffset(ui.getInt(SELECTION_START)),
                    safeOffset(ui.getInt(SELECTION_END)));
            editText.post(() -> {
                Layout layout = editText.getLayout();
                if (layout != null) {
                    int line = layout.getLineForOffset(safeOffset(ui.getInt(TOP_OFFSET)));
                    editText.scrollTo(0, layout.getLineTop(line));
                }
            });
        }
        editText.addTextChangedListener(this);
        restoredUi = null;
    }

    private int safeOffset(int offset) {
        return Math.min(Math.max(0, offset), editText.length());
    }

    private void updateSaveAction() {
        boolean canSave = originalText != null && edited && !saving && !loading;
        saveItem.setEnabled(canSave && !conflict);
        saveCopyItem.setVisible(edited);
        saveCopyItem.setEnabled(canSave);
    }

    private void saveCopy() {
        editor.saveCopy(editText.getText().toString());
    }

    private void showSaveError(ChecklistEditorViewModel.State state) {
        String message;
        if (state.status() == ChecklistEditorViewModel.Status.CONFLICT) {
            message = getString(R.string.editor_save_conflict);
        } else if (state.status() == ChecklistEditorViewModel.Status.PROGRESS_CHANGED) {
            message = getString(R.string.editor_progress_changed);
        } else if (state.error() instanceof Checklist.FormatException
                || state.error() instanceof Checklist.ItemLimitException
                || state.error() instanceof Checklist.TopicLimitException
                || state.error() instanceof ChecklistDownload.SizeLimitException) {
            message = ChecklistErrors.read(this, state.error());
        } else {
            Toast.makeText(this, R.string.checklist_save_error, Toast.LENGTH_LONG).show();
            return;
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.checklist_save_error)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null);
        if (conflict) {
            dialog.setNeutralButton(R.string.editor_save_copy, (window, which) -> saveCopy());
        }
        dialog.show();
    }

    private void requestClose() {
        if (loading) {
            closeAfterLoad = true;
            return;
        }
        if (saving) {
            return;
        }
        if (!edited) {
            finish();
            return;
        }
        if (!conflict && TextUtils.equals(originalText, editText.getText())) {
            editor.retainDraft(editText.getText().toString());
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.editor_discard_changes)
                .setPositiveButton(R.string.editor_discard, (dialog, which) -> {
                    editor.discardDraft();
                    finish();
                })
                .setNeutralButton(R.string.editor_save_copy, (dialog, which) -> saveCopy())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(DRAFT_ID, draftId);
        state.putBoolean(CLOSE_AFTER_LOAD, closeAfterLoad);
        state.putBoolean(CONFLICT, conflict);
        if (originalText != null) {
            Layout layout = editText.getLayout();
            int offset = layout == null ? 0
                    : layout.getLineStart(layout.getLineForVertical(editText.getScrollY()));
            state.putInt(SELECTION_START, editText.getSelectionStart());
            state.putInt(SELECTION_END, editText.getSelectionEnd());
            state.putInt(TOP_OFFSET, offset);
        }
    }

    @Override
    protected void onPause() {
        if (editText != null) {
            editText.removeCallbacks(saveDraft);
            persistDraft();
        }
        super.onPause();
    }

    private void persistDraft() {
        if (edited && !isFinishing() && !saving) {
            editor.retainDraft(editText.getText().toString());
        }
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {}

    @Override
    public void afterTextChanged(Editable text) {
        if (!edited) {
            edited = true;
            updateSaveAction();
        }
        editText.removeCallbacks(saveDraft);
        editText.postDelayed(saveDraft, 300);
    }
}
