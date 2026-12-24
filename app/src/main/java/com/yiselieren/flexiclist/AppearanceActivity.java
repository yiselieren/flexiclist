package com.yiselieren.flexiclist;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

public final class AppearanceActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme selected = DisplayTheme.load(this);
        // High contrast uses the Day layout colors around its custom swatches.
        (selected.isClassic() ? DisplayTheme.DAY : selected).applyTo(this, false);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.display_appearance);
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

        ItemAppearance item = ItemAppearance.load(this);
        ItemAppearance.ListColors list = ItemAppearance.ListColors.load(this);
        bind(R.id.appearance_high_contrast, DisplayTheme.CLASSIC, selected,
                R.string.appearance_high_contrast, R.string.appearance_high_contrast_description,
                item.background, item.descriptionColor, item.actionColor,
                list.background, list.unchecked, list.passed);
    }

    private void bind(int id, DisplayTheme theme, DisplayTheme selected, int nameRes,
                      int descriptionRes, int... swatches) {
        View card = findViewById(id);
        boolean isSelected = theme == selected;
        card.setBackground(CardStyle.NORMAL.background(this, isSelected ? 5 : 2));
        ((TextView) card.findViewById(R.id.appearance_name)).setText(nameRes);
        ((TextView) card.findViewById(R.id.appearance_description)).setText(descriptionRes);
        ((ImageView) card.findViewById(R.id.appearance_radio)).setImageResource(isSelected
                ? R.drawable.ic_display_radio_on : R.drawable.ic_display_radio_off);
        LinearLayout colors = card.findViewById(R.id.appearance_colors);
        for (int color : swatches) {
            View swatch = new View(this);
            swatch.setBackgroundColor(color);
            colors.addView(swatch, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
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
}
