package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/** The chosen look. Custom theme uses the saved color palette. */
enum DisplayTheme {
    // Existing installations store CLASSIC for Custom theme.
    DAY, NIGHT, CLASSIC;

    private static final String PREFERENCES = "display_theme";
    private static final String THEME = "theme";

    static DisplayTheme load(Context context) {
        String saved = PreferenceValues.string(preferences(context), THEME, DAY.name());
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

    void applyToDisplay(Activity activity, boolean actionBar) {
        if (isClassic()) {
            activity.setTheme(actionBar ? R.style.AppTheme_CustomDisplay
                    : R.style.AppTheme_CustomDisplay_NoActionBar);
        } else {
            applyTo(activity, actionBar);
        }
    }

    static void fitDisplayInsets(Activity activity) {
        if (Build.VERSION.SDK_INT < 35) {
            return;
        }
        ViewGroup content = activity.findViewById(android.R.id.content);
        View root = content.getChildAt(0);
        root.setFitsSystemWindows(false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        WindowCompat.getInsetsController(activity.getWindow(), root)
                .setAppearanceLightNavigationBars(false);
        ViewCompat.requestApplyInsets(root);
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
