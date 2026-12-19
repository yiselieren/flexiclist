package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;

/** The chosen look. Classic keeps the original layouts and the colors from Settings. */
enum DisplayTheme {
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

    /** Call before {@code super.onCreate()}. Classic uses the theme in the manifest. */
    void applyTo(Activity activity, boolean actionBar) {
        if (this == DAY) {
            activity.setTheme(actionBar ? R.style.AppTheme_Day : R.style.AppTheme_Day_NoActionBar);
        } else if (this == NIGHT) {
            activity.setTheme(actionBar ? R.style.AppTheme_Night : R.style.AppTheme_Night_NoActionBar);
        }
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
