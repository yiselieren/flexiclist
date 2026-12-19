package com.yiselieren.flexiclist;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

public final class AppearanceActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme selected = DisplayTheme.load(this);
        // Classic has no palette for this screen, so show it in Day colors.
        (selected.isClassic() ? DisplayTheme.DAY : selected).applyTo(this, false);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.display_appearance);
        ((TextView) findViewById(R.id.topic_title)).setText(R.string.action_appearance);
        findViewById(R.id.topic_back).setOnClickListener(view -> finish());

        bind(R.id.appearance_day, DisplayTheme.DAY, selected,
                R.string.appearance_day, R.string.appearance_day_description,
                R.color.day_card, R.color.day_text, R.color.day_action_fill, R.color.day_done_fill);
        bind(R.id.appearance_night, DisplayTheme.NIGHT, selected,
                R.string.appearance_night, R.string.appearance_night_description,
                R.color.night_page, R.color.night_text, R.color.night_action_text,
                R.color.night_done_fill);
        bind(R.id.appearance_classic, DisplayTheme.CLASSIC, selected,
                R.string.appearance_classic, R.string.appearance_classic_description,
                R.color.main_cl_bg, R.color.item_bg, R.color.items_unchecked_bg,
                R.color.items_checked_bg);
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
        ViewGroup colors = card.findViewById(R.id.appearance_colors);
        for (int index = 0; index < swatches.length; index++) {
            colors.getChildAt(index).setBackgroundColor(
                    ContextCompat.getColor(this, swatches[index]));
        }
        card.setContentDescription(getString(R.string.appearance_option,
                getString(nameRes), getString(descriptionRes)));
        ViewCompat.setStateDescription(card,
                isSelected ? getString(R.string.appearance_selected) : null);
        card.setOnClickListener(view -> {
            if (!isSelected) {
                theme.save(this);
                recreate();
            }
        });
    }
}
