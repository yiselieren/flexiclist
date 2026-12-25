package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

public final class AppearanceActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme selected = DisplayTheme.load(this);
        selected.applyToDisplay(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.display_appearance);
        findViewById(R.id.custom_theme_card).setClipToOutline(true);
        DisplayTheme.fitDisplayInsets(this);
        ((TextView) findViewById(R.id.topic_title)).setText(R.string.action_appearance);
        findViewById(R.id.topic_back).setOnClickListener(view -> finish());

        bind(R.id.appearance_day, DisplayTheme.DAY, selected,
                R.string.appearance_day, R.string.appearance_day_description,
                ContextCompat.getColor(this, R.color.day_card),
                ContextCompat.getColor(this, R.color.day_text),
                ContextCompat.getColor(this, R.color.day_action_fill),
                ContextCompat.getColor(this, R.color.day_done_fill));
        bind(R.id.appearance_night, DisplayTheme.NIGHT, selected,
                R.string.appearance_night, R.string.appearance_night_description,
                ContextCompat.getColor(this, R.color.night_page),
                ContextCompat.getColor(this, R.color.night_text),
                ContextCompat.getColor(this, R.color.night_action_text),
                ContextCompat.getColor(this, R.color.night_done_fill));

        bind(R.id.appearance_high_contrast, DisplayTheme.CLASSIC, selected,
                R.string.appearance_high_contrast, R.string.appearance_high_contrast_description);
        findViewById(R.id.customize_theme_colors).setOnClickListener(view ->
                startActivity(new Intent(this, ItemSettingsActivity.class)
                        .putExtra(ItemSettingsActivity.EDIT_THEME_COLORS, true)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        ItemAppearance item = ItemAppearance.load(this);
        ItemAppearance.ListColors list = ItemAppearance.ListColors.load(this);
        showSwatches(findViewById(R.id.appearance_high_contrast),
                item.background, item.descriptionColor, item.actionColor,
                list.background, list.unchecked, list.partiallyChecked, list.passed);
    }

    private void bind(int id, DisplayTheme theme, DisplayTheme selected, int nameRes,
                      int descriptionRes, int... swatches) {
        View card = findViewById(id);
        boolean isSelected = theme == selected;
        View frame = theme.isClassic() ? findViewById(R.id.custom_theme_card) : card;
        frame.setBackground(CardStyle.NORMAL.background(this, isSelected ? 5 : 2));
        if (frame != card) {
            TypedValue ripple = new TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                    && ripple.resourceId != 0) {
                card.setBackgroundResource(ripple.resourceId);
            }
        }
        TextView title = card.findViewById(R.id.appearance_name);
        title.setText(nameRes);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, isSelected
                ? R.drawable.ic_display_radio_on : R.drawable.ic_display_radio_off, 0);
        ((TextView) card.findViewById(R.id.appearance_description)).setText(descriptionRes);
        showSwatches(card, swatches);
        card.setContentDescription(getString(R.string.appearance_option,
                getString(nameRes), getString(descriptionRes)));
        ViewCompat.setStateDescription(card,
                isSelected ? getString(R.string.appearance_selected) : null);
        card.setOnClickListener(view -> {
            if (!isSelected) {
                theme.save(this);
            }
            finish();
        });
    }

    private void showSwatches(View card, int... swatches) {
        LinearLayout colors = card.findViewById(R.id.appearance_colors);
        colors.removeAllViews();
        for (int color : swatches) {
            View swatch = new View(this);
            swatch.setBackgroundColor(color);
            colors.addView(swatch, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
    }
}
