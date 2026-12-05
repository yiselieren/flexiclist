package com.yiselieren.flexiclist;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;

public class Editor extends Activity implements TextWatcher {
    private EditText editText;
    private Button saveButton;
    private String originalText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String filename = getIntent().getStringExtra("filename");
        if (filename == null) {
            finish();
            return;
        }
        File file = new File(getFilesDir(), filename);
        Checklist checklist;
        try {
            checklist = Utils.readChecklist(file);
        } catch (IOException e) {
            Toast.makeText(this, R.string.checklist_read_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(R.layout.editor_layout);
        TextView title = findViewById(R.id.edit_title);
        title.setText(checklist.title);

        originalText = checklist.toMarkdown();
        editText = findViewById(R.id.edit_txt);
        editText.setText(originalText);

        saveButton = findViewById(R.id.edit_save);
        saveButton.setEnabled(false);
        saveButton.setOnClickListener(view -> saveChanges(file));
        editText.addTextChangedListener(this);

        findViewById(R.id.edit_cancel).setOnClickListener(view -> finish());
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {
    }

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable text) {
        saveButton.setEnabled(!originalText.contentEquals(text));
    }

    private void saveChanges(File file) {
        try (BufferedReader reader = new BufferedReader(new StringReader(editText.getText().toString()))) {
            Checklist checklist = Checklist.readMarkdown(reader);
            Utils.saveChecklist(file, checklist);
            setResult(RESULT_OK);
            finish();
        } catch (Checklist.FormatException e) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.checklist_save_error)
                    .setMessage(getString(R.string.checklist_format_error, e.lineNumber))
                    .setPositiveButton(R.string.ok, null)
                    .show();
        } catch (IOException e) {
            Toast.makeText(this, R.string.checklist_save_error, Toast.LENGTH_LONG).show();
        }
    }
}
