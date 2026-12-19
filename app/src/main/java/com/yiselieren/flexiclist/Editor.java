package com.yiselieren.flexiclist;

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
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;

public class Editor extends AppCompatActivity implements TextWatcher {
    private static final String DRAFT_TEXT = "draftText";
    private static final String SELECTION_START = "selectionStart";
    private static final String SELECTION_END = "selectionEnd";
    private static final String TOP_OFFSET = "topOffset";
    private static final int MAX_SAVED_DRAFT_CHARS = 128 * 1024;

    private ChecklistEditorViewModel editor;
    private EditText editText;
    private Toolbar toolbar;
    private MenuItem saveItem;
    private View progress;
    private String originalText;
    private boolean edited;
    private boolean saving;
    private ChecklistEditorViewModel.Draft restoredDraft;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme.load(this).applyTo(this, false);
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
        toolbar.setNavigationOnClickListener(view -> requestClose());
        saveItem = toolbar.getMenu().findItem(R.id.edit_save);
        saveItem.setEnabled(false);
        saveItem.setOnMenuItemClickListener(menuItem -> {
            editor.save(editText.getText().toString());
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
        editText.setEnabled(false);
        editor = new ViewModelProvider(this).get(ChecklistEditorViewModel.class);
        restoredDraft = editor.draft();
        if (restoredDraft == null && savedInstanceState != null) {
            restoredDraft = new ChecklistEditorViewModel.Draft(
                    savedInstanceState.getString(DRAFT_TEXT),
                    savedInstanceState.getInt(SELECTION_START),
                    savedInstanceState.getInt(SELECTION_END),
                    savedInstanceState.getInt(TOP_OFFSET));
        }
        editor.state().observe(this, this::render);
        editor.open(new File(getFilesDir(), filename));
    }

    private void render(ChecklistEditorViewModel.State state) {
        switch (state.status()) {
            case READ_FAILED:
                Toast.makeText(this, R.string.checklist_read_error, Toast.LENGTH_LONG).show();
                finish();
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
        saving = state.status() == ChecklistEditorViewModel.Status.SAVING;
        boolean busy = saving || state.status() == ChecklistEditorViewModel.Status.LOADING;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        editText.setEnabled(originalText != null && !busy);
        updateSaveAction();

        if (state.status() == ChecklistEditorViewModel.Status.SAVE_FAILED
                || state.status() == ChecklistEditorViewModel.Status.CONFLICT) {
            showSaveError(state);
            editor.clearSaveError();
        }
    }

    private void showDocument(ChecklistEditorViewModel.Document document) {
        originalText = document.markdown();
        toolbar.setTitle(document.title());
        ChecklistEditorViewModel.Draft draft = restoredDraft;
        edited = draft != null && draft.text() != null;
        editText.setText(edited ? draft.text() : originalText);
        if (draft != null) {
            editText.setSelection(safeOffset(draft.selectionStart()), safeOffset(draft.selectionEnd()));
            editText.post(() -> {
                Layout layout = editText.getLayout();
                if (layout != null) {
                    int line = layout.getLineForOffset(safeOffset(draft.topOffset()));
                    editText.scrollTo(0, layout.getLineTop(line));
                }
            });
        }
        editText.addTextChangedListener(this);
        restoredDraft = null;
    }

    private int safeOffset(int offset) {
        return Math.min(Math.max(0, offset), editText.length());
    }

    private void updateSaveAction() {
        saveItem.setEnabled(originalText != null && edited && !saving);
    }

    private void showSaveError(ChecklistEditorViewModel.State state) {
        String message;
        if (state.errorLine() > 0) {
            message = getString(R.string.checklist_format_error, state.errorLine());
        } else if (state.status() == ChecklistEditorViewModel.Status.CONFLICT) {
            message = getString(R.string.editor_save_conflict);
        } else {
            Toast.makeText(this, R.string.checklist_save_error, Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.checklist_save_error)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void requestClose() {
        if (saving) {
            return;
        }
        if (!edited || TextUtils.equals(originalText, editText.getText())) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.editor_discard_changes)
                .setPositiveButton(R.string.editor_discard, (dialog, which) -> finish())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        ChecklistEditorViewModel.Draft draft = restoredDraft;
        if (originalText != null) {
            Layout layout = editText.getLayout();
            int offset = layout == null ? 0
                    : layout.getLineStart(layout.getLineForVertical(editText.getScrollY()));
            draft = new ChecklistEditorViewModel.Draft(
                    edited ? editText.getText().toString() : null,
                    editText.getSelectionStart(), editText.getSelectionEnd(), offset);
        }
        if (draft != null) {
            editor.retainDraft(draft);
            if (draft.text() != null && draft.text().length() <= MAX_SAVED_DRAFT_CHARS) {
                state.putString(DRAFT_TEXT, draft.text());
            }
            state.putInt(SELECTION_START, draft.selectionStart());
            state.putInt(SELECTION_END, draft.selectionEnd());
            state.putInt(TOP_OFFSET, draft.topOffset());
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
    }
}
