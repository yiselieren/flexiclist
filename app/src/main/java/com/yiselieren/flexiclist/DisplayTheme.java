package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;

/** The chosen look. High contrast uses the colors saved in Settings. */
enum DisplayTheme {
    // Existing installations store CLASSIC for High contrast.
    DAY, NIGHT, CLASSIC;

    private static final String PREFERENCES = "display_theme";
    private static final String THEME = "theme";

    static DisplayTheme load(Context context) {
        String saved = preferences(context).getString(THEME, DAY.name());
        for (DisplayTheme theme : values()) {
            if (theme.name().equals(saved)) {
                return theme;
            }
        }
        return DAY;
    }

    void save(Context context) {
        preferences(context).edit().putString(THEME, name()).apply();
    }

    boolean isClassic() {
        return this == CLASSIC;
    }

    /** Call before {@code super.onCreate()}. */
    void applyTo(Activity activity, boolean actionBar) {
        if (this == DAY) {
            activity.setTheme(actionBar ? R.style.AppTheme_Day : R.style.AppTheme_Day_NoActionBar);
        } else if (this == NIGHT) {
            activity.setTheme(actionBar ? R.style.AppTheme_Night : R.style.AppTheme_Night_NoActionBar);
        }
    }

    void applyToChecklist(Activity activity) {
        // Use the Day theme for shared controls around the custom colors.
        (isClassic() ? DAY : this).applyTo(activity, true);
    }

    static int color(Context context, int attribute) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attribute, value, true);
        return value.resourceId == 0 ? value.data : ContextCompat.getColor(context, value.resourceId);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
