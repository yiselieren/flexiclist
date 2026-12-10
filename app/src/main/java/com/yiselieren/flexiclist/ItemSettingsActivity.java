package com.yiselieren.flexiclist;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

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

        getSupportFragmentManager().setFragmentResultListener(
                ItemColorPickerDialog.RESULT, this, (requestKey, result) -> {
                    EditText field = findViewById(result.getInt(ItemColorPickerDialog.FIELD_ID));
                    field.setText(ItemAppearance.hexColor(result.getInt(ItemColorPickerDialog.COLOR)));
                    field.setError(null);
                });
        ItemAppearance defaults = ItemAppearance.defaults(this);
        bindColorPicker(R.id.item_settings_choose_background, background,
                R.string.item_settings_background, defaults.background);
        bindColorPicker(R.id.item_settings_choose_description_color, descriptionColor,
                R.string.item_settings_description_color, defaults.descriptionColor);
        bindColorPicker(R.id.item_settings_choose_action_color, actionColor,
                R.string.item_settings_action_color, defaults.actionColor);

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
        background.setText(ItemAppearance.hexColor(appearance.background));
        descriptionColor.setText(ItemAppearance.hexColor(appearance.descriptionColor));
        actionColor.setText(ItemAppearance.hexColor(appearance.actionColor));
        updatePreview();
    }

    private void bindColorPicker(int buttonId, EditText field, int titleRes, int defaultColor) {
        View button = findViewById(buttonId);
        button.setContentDescription(getString(R.string.item_settings_choose_color_description,
                getString(titleRes)));
        button.setOnClickListener(view -> {
            Integer color = readColor(field, false);
            ItemColorPickerDialog.show(getSupportFragmentManager(), field.getId(), titleRes,
                    color == null ? defaultColor : color);
        });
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
        Integer color = ItemAppearance.parseHexColor(field.getText());
        if (color == null && showError) {
            field.setError(getString(R.string.item_settings_color_error));
        }
        return color;
    }
}
