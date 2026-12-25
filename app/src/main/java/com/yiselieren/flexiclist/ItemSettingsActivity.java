package com.yiselieren.flexiclist;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.widget.TextViewCompat;

public final class ItemSettingsActivity extends AppCompatActivity {
    static final String EDIT_THEME_COLORS = "editThemeColors";

    private SwitchCompat showTopicItemCounts;
    private SwitchCompat mirrorNavigationForRtl;
    private EditText fontSize;
    private EditText background;
    private EditText descriptionColor;
    private EditText actionColor;
    private EditText listBackground;
    private EditText uncheckedColor;
    private EditText partiallyCheckedColor;
    private EditText passedColor;
    private AutoResizeTextView preview;
    private Checklist.Entry previewEntry;
    private View listPreview;
    private TextView uncheckedPreview;
    private TextView partiallyCheckedPreview;
    private TextView passedPreview;
    private ItemAppearance savedAppearance;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme theme = DisplayTheme.load(this);
        theme.applyTo(this, true);
        super.onCreate(savedInstanceState);
        boolean editColors = getIntent().getBooleanExtra(EDIT_THEME_COLORS, false);
        int titleRes = editColors ? R.string.custom_theme_colors_title : R.string.action_settings;
        setTitle(titleRes);
        setContentView(editColors ? R.layout.custom_theme_colors : R.layout.item_settings);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            if (theme.isClassic()) {
                TextView title = new TextView(actionBar.getThemedContext());
                TextViewCompat.setTextAppearance(title,
                        R.style.TextAppearance_FlexiCList_CustomToolbarTitle);
                title.setGravity(Gravity.CENTER);
                title.setText(titleRes);
                actionBar.setDisplayShowTitleEnabled(false);
                actionBar.setDisplayShowCustomEnabled(true);
                actionBar.setCustomView(title, new ActionBar.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        savedAppearance = ItemAppearance.load(this);
        if (editColors) {
            setUpColorSettings();
        } else {
            setUpGeneralSettings();
        }
    }

    private void setUpGeneralSettings() {
        showTopicItemCounts = findViewById(R.id.item_settings_show_topic_counts);
        mirrorNavigationForRtl = findViewById(R.id.item_settings_mirror_navigation_for_rtl);
        fontSize = findViewById(R.id.item_settings_font);
        showGeneralValues(savedAppearance);
        findViewById(R.id.item_settings_defaults)
                .setOnClickListener(view -> showGeneralValues(ItemAppearance.defaults(this)));
        findViewById(R.id.item_settings_save).setOnClickListener(view -> {
            Integer size = readFontSize();
            if (size != null) {
                ItemAppearance.saveGeneralSettings(this, size, showTopicItemCounts.isChecked(),
                        mirrorNavigationForRtl.isChecked());
                finish();
            }
        });
    }

    private void setUpColorSettings() {
        background = findViewById(R.id.item_settings_background);
        descriptionColor = findViewById(R.id.item_settings_description_color);
        actionColor = findViewById(R.id.item_settings_action_color);
        listBackground = findViewById(R.id.item_settings_list_background);
        uncheckedColor = findViewById(R.id.item_settings_unchecked_color);
        partiallyCheckedColor = findViewById(R.id.item_settings_partially_checked_color);
        passedColor = findViewById(R.id.item_settings_passed_color);
        preview = findViewById(R.id.item_settings_preview);
        previewEntry = new Checklist.Entry(getString(R.string.item_settings_preview_example));
        listPreview = findViewById(R.id.item_settings_list_preview);
        uncheckedPreview = findViewById(R.id.item_settings_unchecked_preview);
        partiallyCheckedPreview = findViewById(R.id.item_settings_partially_checked_preview);
        passedPreview = findViewById(R.id.item_settings_passed_preview);
        showColorValues(savedAppearance, ItemAppearance.ListColors.load(this));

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
        ItemAppearance.ListColors listDefaults = ItemAppearance.ListColors.defaults(this);
        bindColorPicker(R.id.item_settings_choose_list_background, listBackground,
                R.string.item_settings_list_background, listDefaults.background);
        bindColorPicker(R.id.item_settings_choose_unchecked_color, uncheckedColor,
                R.string.item_settings_unchecked_color, listDefaults.unchecked);
        bindColorPicker(R.id.item_settings_choose_partially_checked_color, partiallyCheckedColor,
                R.string.item_settings_partially_checked_color, listDefaults.partiallyChecked);
        bindColorPicker(R.id.item_settings_choose_passed_color, passedColor,
                R.string.item_settings_passed_color, listDefaults.passed);

        watchPreview(this::updatePreview, background, descriptionColor, actionColor);
        watchPreview(this::updateListPreview, listBackground, uncheckedColor,
                partiallyCheckedColor, passedColor);

        findViewById(R.id.item_settings_defaults)
                .setOnClickListener(view -> showColorValues(defaults, listDefaults));
        findViewById(R.id.item_settings_save).setOnClickListener(view -> {
            ItemAppearance appearance = readItemColors(true);
            ItemAppearance.ListColors listColors = readListColors(true);
            if (appearance != null && listColors != null) {
                appearance.saveColors(this, listColors);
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

    private void showGeneralValues(ItemAppearance appearance) {
        showTopicItemCounts.setChecked(appearance.showTopicItemCounts);
        mirrorNavigationForRtl.setChecked(appearance.mirrorNavigationForRtl);
        fontSize.setText(appearance.fontSizeSp == ItemAppearance.AUTO_FONT_SIZE
                ? "" : Integer.toString(appearance.fontSizeSp));
    }

    private void showColorValues(ItemAppearance appearance, ItemAppearance.ListColors listColors) {
        background.setText(ItemAppearance.hexColor(appearance.background));
        descriptionColor.setText(ItemAppearance.hexColor(appearance.descriptionColor));
        actionColor.setText(ItemAppearance.hexColor(appearance.actionColor));
        listBackground.setText(ItemAppearance.hexColor(listColors.background));
        uncheckedColor.setText(ItemAppearance.hexColor(listColors.unchecked));
        partiallyCheckedColor.setText(ItemAppearance.hexColor(listColors.partiallyChecked));
        passedColor.setText(ItemAppearance.hexColor(listColors.passed));
        updatePreview();
        updateListPreview();
    }

    private void watchPreview(Runnable update, EditText... fields) {
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                update.run();
            }
        };
        for (EditText field : fields) {
            field.addTextChangedListener(watcher);
        }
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
        ItemAppearance appearance = readItemColors(false);
        if (appearance != null) {
            appearance.applyTo(preview);
            preview.setText(appearance.formatEntry(previewEntry));
        }
    }

    private void updateListPreview() {
        ItemAppearance.ListColors colors = readListColors(false);
        if (colors != null) {
            listPreview.setBackgroundColor(colors.background);
            uncheckedPreview.setBackgroundColor(colors.unchecked);
            uncheckedPreview.setTextColor(ItemAppearance.contrastingTextColor(colors.unchecked));
            partiallyCheckedPreview.setBackgroundColor(colors.partiallyChecked);
            partiallyCheckedPreview.setTextColor(
                    ItemAppearance.contrastingTextColor(colors.partiallyChecked));
            passedPreview.setBackgroundColor(colors.passed);
            passedPreview.setTextColor(ItemAppearance.contrastingTextColor(colors.passed));
        }
    }

    private ItemAppearance readItemColors(boolean showErrors) {
        Integer bg = readColor(background, showErrors);
        Integer description = readColor(descriptionColor, showErrors);
        Integer action = readColor(actionColor, showErrors);
        if (bg == null || description == null || action == null) {
            return null;
        }
        return new ItemAppearance(savedAppearance.fontSizeSp, bg, description, action,
                savedAppearance.showTopicItemCounts, savedAppearance.mirrorNavigationForRtl);
    }

    private ItemAppearance.ListColors readListColors(boolean showErrors) {
        Integer bg = readColor(listBackground, showErrors);
        Integer unchecked = readColor(uncheckedColor, showErrors);
        Integer partiallyChecked = readColor(partiallyCheckedColor, showErrors);
        Integer passed = readColor(passedColor, showErrors);
        if (bg == null || unchecked == null || partiallyChecked == null || passed == null) {
            return null;
        }
        return new ItemAppearance.ListColors(bg, unchecked, partiallyChecked, passed);
    }

    private Integer readFontSize() {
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
        fontSize.setError(getString(R.string.item_settings_font_error,
                ItemAppearance.MIN_FONT_SP, ItemAppearance.MAX_FONT_SP));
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
