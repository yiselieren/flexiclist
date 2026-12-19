package com.yiselieren.flexiclist;

import android.content.Context;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shows an item and its action at the largest text size that fits without splitting words. */
public final class ItemTextLayout extends LinearLayout {
    static final int DEFAULT_MAX_SP = 56;

    private TextView description;
    private TextView action;
    private int maxSizePx;

    public ItemTextLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        setMaxTextSize(DEFAULT_MAX_SP);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        description = findViewById(R.id.item_description);
        action = findViewById(R.id.item_action);
    }

    void setMaxTextSize(int sp) {
        maxSizePx = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
        requestLayout();
    }

    void setEntry(Checklist.Entry entry) {
        description.setText(entry.description);
        action.setText(entry.action);
        action.setVisibility(entry.action.isEmpty() ? GONE : VISIBLE);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        // Trial sizes must not schedule another layout pass for the whole window.
        forceLayout();
        int height = MeasureSpec.getSize(heightSpec);
        int low = Math.min(maxSizePx, Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, ItemAppearance.MIN_FONT_SP,
                getResources().getDisplayMetrics())));
        int high = maxSizePx;
        description.setMaxLines(Integer.MAX_VALUE);
        action.setMaxLines(Integer.MAX_VALUE);
        if (!fits(high, widthSpec, height)) {
            while (low < high) {
                int size = low + (high - low + 1) / 2;
                if (fits(size, widthSpec, height)) {
                    low = size;
                } else {
                    high = size - 1;
                }
            }
            if (!fits(low, widthSpec, height)) {
                limitLines(height);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private boolean fits(int sizePx, int widthSpec, int height) {
        description.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx);
        action.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx);
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        return getMeasuredHeight() <= height && wordsFit(description)
                && (action.getVisibility() == GONE || wordsFit(action));
    }

    private static boolean wordsFit(TextView view) {
        int width = view.getMeasuredWidth() - view.getPaddingLeft() - view.getPaddingRight();
        TextPaint paint = view.getPaint();
        for (String word : view.getText().toString().split("\\s+")) {
            if (paint.measureText(word) > width) {
                return false;
            }
        }
        return true;
    }

    private void limitLines(int height) {
        boolean hasAction = action.getVisibility() != GONE;
        int space = height - getPaddingTop() - getPaddingBottom();
        if (hasAction) {
            space -= action.getPaddingTop() + action.getPaddingBottom()
                    + ((LayoutParams) action.getLayoutParams()).topMargin;
        }
        int lines = Math.max(1, space / Math.max(1, description.getLineHeight()) / (hasAction ? 2 : 1));
        description.setMaxLines(lines);
        description.setEllipsize(TextUtils.TruncateAt.END);
        action.setMaxLines(lines);
        action.setEllipsize(TextUtils.TruncateAt.END);
    }
}
