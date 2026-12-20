package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.ProgressBar;

import androidx.core.graphics.ColorUtils;

/** Preset card colors and drawing for the checklist and topic states. */
enum CardStyle {
    NORMAL(R.attr.displayCard, R.attr.displayBorder, R.attr.displayText,
            R.attr.displayTrack, R.attr.displayProgress),
    CURRENT(R.attr.displayCurrentFill, R.attr.displayCurrentBorder, R.attr.displayCurrentText,
            R.attr.displayCurrentTrack, R.attr.displayProgress),
    DONE(R.attr.displayDoneFill, R.attr.displayDoneBorder, R.attr.displayDoneText,
            R.attr.displayDoneActionFill, R.attr.displayDoneText),
    EMERGENCY(R.attr.displayEmergencyFill, R.attr.displayEmergencyBorder,
            R.attr.displayEmergencyText, R.attr.displayEmergencyTrack, R.attr.displayEmergencyText);

    private static final int RADIUS_DP = 16;
    private static final int PRESSED_ALPHA = 60;

    private final int fill;
    private final int border;
    private final int text;
    private final int track;
    private final int progress;

    CardStyle(int fill, int border, int text, int track, int progress) {
        this.fill = fill;
        this.border = border;
        this.text = text;
        this.track = track;
        this.progress = progress;
    }

    int textColor(Context context) {
        return DisplayTheme.color(context, text);
    }

    Drawable background(Context context, int borderDp) {
        return background(context, borderDp, DisplayTheme.color(context, fill),
                DisplayTheme.color(context, border), textColor(context));
    }

    static Drawable background(Context context, int borderDp, int fillColor, int borderColor,
                               int rippleColor) {
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable card = new GradientDrawable();
        card.setColor(fillColor);
        card.setCornerRadius(RADIUS_DP * density);
        card.setStroke(Math.round(borderDp * density), borderColor);
        int pressed = ColorUtils.setAlphaComponent(rippleColor, PRESSED_ALPHA);
        return new RippleDrawable(ColorStateList.valueOf(pressed), card, null);
    }

    void applyTo(ProgressBar bar, int passed, int total) {
        Context context = bar.getContext();
        applyProgress(bar, passed, total, DisplayTheme.color(context, progress),
                DisplayTheme.color(context, track));
    }

    static void applyProgress(ProgressBar bar, int passed, int total, int progressColor,
                              int trackColor) {
        bar.setProgressTintList(ColorStateList.valueOf(progressColor));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(trackColor));
        bar.setMax(Math.max(1, total));
        bar.setProgress(passed);
    }
}
