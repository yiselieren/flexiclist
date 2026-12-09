package com.yiselieren.flexiclist;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.widget.EditText;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import java.util.Locale;

public final class ItemSettingsActivity extends AppCompatActivity {
    private SwitchCompat showTopicItemCounts;
    private SwitchCompat mirrorNavigationForRtl;
    private EditText fontSize;
    private EditText background;
    private EditText descriptionColor;
    private EditText actionColor;
    private AutoResizeTextView preview;
    private Checklist.Entry previewEntry;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.item_settings);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }
        showTopicItemCounts = findViewById(R.id.item_settings_show_topic_counts);
        mirrorNavigationForRtl = findViewById(R.id.item_settings_mirror_navigation_for_rtl);
        fontSize = findViewById(R.id.item_settings_font);
        background = findViewById(R.id.item_settings_background);
        descriptionColor = findViewById(R.id.item_settings_description_color);
        actionColor = findViewById(R.id.item_settings_action_color);
        preview = findViewById(R.id.item_settings_preview);
        previewEntry = new Checklist.Entry(getString(R.string.item_settings_preview_example));
        showValues(ItemAppearance.load(this));

        TextWatcher previewWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                updatePreview();
            }
        };
        fontSize.addTextChangedListener(previewWatcher);
        background.addTextChangedListener(previewWatcher);
        descriptionColor.addTextChangedListener(previewWatcher);
        actionColor.addTextChangedListener(previewWatcher);

        findViewById(R.id.item_settings_defaults)
                .setOnClickListener(view -> showValues(ItemAppearance.defaults(this)));
        findViewById(R.id.item_settings_save).setOnClickListener(view -> {
            ItemAppearance appearance = readFields(true);
            if (appearance != null) {
                appearance.save(this);
                finish();
            }
        });
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showValues(ItemAppearance appearance) {
        showTopicItemCounts.setChecked(appearance.showTopicItemCounts);
        mirrorNavigationForRtl.setChecked(appearance.mirrorNavigationForRtl);
        fontSize.setText(appearance.fontSizeSp == ItemAppearance.AUTO_FONT_SIZE
                ? "" : Integer.toString(appearance.fontSizeSp));
        background.setText(hexColor(appearance.background));
        descriptionColor.setText(hexColor(appearance.descriptionColor));
        actionColor.setText(hexColor(appearance.actionColor));
        updatePreview();
    }

    private void updatePreview() {
        ItemAppearance appearance = readFields(false);
        if (appearance != null) {
            appearance.applyTo(preview);
            preview.setText(appearance.formatEntry(previewEntry));
        }
    }

    private ItemAppearance readFields(boolean showErrors) {
        Integer size = readFontSize(showErrors);
        Integer bg = readColor(background, showErrors);
        Integer description = readColor(descriptionColor, showErrors);
        Integer action = readColor(actionColor, showErrors);
        if (size == null || bg == null || description == null || action == null) {
            return null;
        }
        return new ItemAppearance(size, bg, description, action, showTopicItemCounts.isChecked(),
                mirrorNavigationForRtl.isChecked());
    }

    private Integer readFontSize(boolean showError) {
        String text = fontSize.getText().toString().trim();
        if (text.isEmpty()) {
            return ItemAppearance.AUTO_FONT_SIZE;
        }
        try {
            int value = Integer.parseInt(text);
            if (value >= ItemAppearance.MIN_FONT_SP && value <= ItemAppearance.MAX_FONT_SP) {
                return value;
            }
        } catch (NumberFormatException ignored) {
        }
        if (showError) {
            fontSize.setError(getString(R.string.item_settings_font_error,
                    ItemAppearance.MIN_FONT_SP, ItemAppearance.MAX_FONT_SP));
        }
        return null;
    }

    private Integer readColor(EditText field, boolean showError) {
        String text = field.getText().toString().trim();
        if (text.matches("#?[0-9A-Fa-f]{6}")) {
            return Color.parseColor(text.startsWith("#") ? text : "#" + text);
        }
        if (showError) {
            field.setError(getString(R.string.item_settings_color_error));
        }
        return null;
    }

    private static String hexColor(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }
}
