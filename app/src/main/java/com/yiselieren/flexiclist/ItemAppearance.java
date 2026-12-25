package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextDirectionHeuristics;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.Locale;

final class ItemAppearance {
    static final int AUTO_FONT_SIZE = 0;
    static final int MIN_FONT_SP = 12;
    static final int MAX_FONT_SP = 128;

    private static final String PREFERENCES = "item_appearance";
    private static final String FONT_SIZE = "font_size_sp";
    private static final String BACKGROUND = "background";
    private static final String DESCRIPTION_COLOR = "description_color";
    private static final String ACTION_COLOR = "action_color";
    private static final String LIST_BACKGROUND = "list_background";
    private static final String UNCHECKED_TOPIC_COLOR = "unchecked_topic_color";
    private static final String PARTIALLY_CHECKED_TOPIC_COLOR = "partially_checked_topic_color";
    private static final String PASSED_TOPIC_COLOR = "passed_topic_color";
    private static final String SHOW_TOPIC_ITEM_COUNTS = "show_topic_item_counts";
    private static final String MIRROR_NAVIGATION_FOR_RTL = "mirror_navigation_for_rtl";
    private static final String DISPLAY_SPACER = "\n\u00A0\n";
    private static final int ITEM_GAP_DP = 6;

    final int fontSizeSp;
    final int background;
    final int descriptionColor;
    final int actionColor;
    final boolean showTopicItemCounts;
    final boolean mirrorNavigationForRtl;

    ItemAppearance(int fontSizeSp, int background, int descriptionColor, int actionColor,
                   boolean showTopicItemCounts, boolean mirrorNavigationForRtl) {
        this.fontSizeSp = fontSizeSp;
        this.background = background;
        this.descriptionColor = descriptionColor;
        this.actionColor = actionColor;
        this.showTopicItemCounts = showTopicItemCounts;
        this.mirrorNavigationForRtl = mirrorNavigationForRtl;
    }

    static ItemAppearance defaults(Context context) {
        return new ItemAppearance(AUTO_FONT_SIZE, ContextCompat.getColor(context, R.color.item_bg),
                ContextCompat.getColor(context, R.color.item_fg),
                ContextCompat.getColor(context, R.color.item_action_fg), true, true);
    }

    static ItemAppearance load(Context context) {
        ItemAppearance defaults = defaults(context);
        SharedPreferences preferences = preferences(context);
        int font = PreferenceValues.integer(preferences, FONT_SIZE, defaults.fontSizeSp);
        if (font != AUTO_FONT_SIZE && (font < MIN_FONT_SP || font > MAX_FONT_SP)) {
            font = defaults.fontSizeSp;
        }
        return new ItemAppearance(
                font,
                PreferenceValues.opaqueColor(preferences, BACKGROUND, defaults.background),
                PreferenceValues.opaqueColor(preferences, DESCRIPTION_COLOR, defaults.descriptionColor),
                PreferenceValues.opaqueColor(preferences, ACTION_COLOR, defaults.actionColor),
                PreferenceValues.bool(preferences, SHOW_TOPIC_ITEM_COUNTS, defaults.showTopicItemCounts),
                PreferenceValues.bool(preferences, MIRROR_NAVIGATION_FOR_RTL, defaults.mirrorNavigationForRtl));
    }

    static void saveGeneralSettings(Context context, int fontSizeSp, boolean showTopicItemCounts,
                                    boolean mirrorNavigationForRtl) {
        preferences(context).edit()
                .putInt(FONT_SIZE, fontSizeSp)
                .putBoolean(SHOW_TOPIC_ITEM_COUNTS, showTopicItemCounts)
                .putBoolean(MIRROR_NAVIGATION_FOR_RTL, mirrorNavigationForRtl)
                .apply();
    }

    void saveColors(Context context, ListColors listColors) {
        preferences(context).edit()
                .putInt(BACKGROUND, background)
                .putInt(DESCRIPTION_COLOR, descriptionColor)
                .putInt(ACTION_COLOR, actionColor)
                .putInt(LIST_BACKGROUND, listColors.background)
                .putInt(UNCHECKED_TOPIC_COLOR, listColors.unchecked)
                .putInt(PARTIALLY_CHECKED_TOPIC_COLOR, listColors.partiallyChecked)
                .putInt(PASSED_TOPIC_COLOR, listColors.passed)
                .apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    static final class ListColors {
        final int background;
        final int unchecked;
        final int partiallyChecked;
        final int passed;

        ListColors(int background, int unchecked, int partiallyChecked, int passed) {
            this.background = background;
            this.unchecked = unchecked;
            this.partiallyChecked = partiallyChecked;
            this.passed = passed;
        }

        static ListColors defaults(Context context) {
            return new ListColors(ContextCompat.getColor(context, R.color.main_cl_bg),
                    ContextCompat.getColor(context, R.color.items_unchecked_bg),
                    ContextCompat.getColor(context, R.color.items_partially_checked_bg),
                    ContextCompat.getColor(context, R.color.items_checked_bg));
        }

        static ListColors load(Context context) {
            ListColors defaults = defaults(context);
            SharedPreferences preferences = preferences(context);
            return new ListColors(
                    PreferenceValues.opaqueColor(preferences, LIST_BACKGROUND, defaults.background),
                    PreferenceValues.opaqueColor(preferences, UNCHECKED_TOPIC_COLOR, defaults.unchecked),
                    PreferenceValues.opaqueColor(preferences, PARTIALLY_CHECKED_TOPIC_COLOR, defaults.partiallyChecked),
                    PreferenceValues.opaqueColor(preferences, PASSED_TOPIC_COLOR, defaults.passed));
        }
    }

    void applyTo(AutoResizeTextView view) {
        view.setBackgroundColor(background);
        view.setTextColor(descriptionColor);

        int maxSizePx = fontSizeSp == AUTO_FONT_SIZE
                ? AutoResizeTextView.MAX_TEXT_SIZE_PX
                : Math.max(1, Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                        fontSizeSp, view.getResources().getDisplayMetrics())));
        view.setTextSizeRange(Math.min(AutoResizeTextView.MIN_TEXT_SIZE_PX, maxSizePx), maxSizePx);
    }

    static int contrastingTextColor(int backgroundColor) {
        double whiteContrast = ColorUtils.calculateContrast(Color.WHITE, backgroundColor);
        double blackContrast = ColorUtils.calculateContrast(Color.BLACK, backgroundColor);
        return whiteContrast >= blackContrast ? Color.WHITE : Color.BLACK;
    }

    static boolean isRightToLeft(CharSequence text) {
        return TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(text, 0, text.length());
    }

    static String hexColor(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    static Integer parseHexColor(CharSequence input) {
        String text = input.toString().trim();
        if (text.matches("#?[0-9A-Fa-f]{6}")) {
            return Color.parseColor(text.startsWith("#") ? text : "#" + text);
        }
        return null;
    }

    CharSequence formatEntry(Checklist.Entry entry) {
        if (entry.action.isEmpty()) {
            return entry.description;
        }
        int actionStart = entry.description.length() + DISPLAY_SPACER.length();
        SpannableString result = new SpannableString(
                entry.description + DISPLAY_SPACER + entry.action);
        // Keep the spacer small even when Android scales the item text to fit.
        result.setSpan(new AbsoluteSizeSpan(ITEM_GAP_DP, true), entry.description.length() + 1,
                actionStart, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        result.setSpan(new ForegroundColorSpan(actionColor), actionStart, result.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return result;
    }
}
