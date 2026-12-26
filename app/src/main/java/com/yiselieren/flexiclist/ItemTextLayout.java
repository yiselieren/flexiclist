package com.yiselieren.flexiclist;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

/** Fits item text to the card, then allows scrolling at the minimum size. */
public final class ItemTextLayout extends ScrollView {
    static final int DEFAULT_MAX_SP = 56;

    private View content;
    private TextView description;
    private TextView action;
    private Checklist.Entry entry;
    private int maxSizePx;
    private int measuredWidth = -1;
    private int measuredHeight = -1;
    private boolean overflow;
    private boolean reachedBottom;
    private Runnable onReadingChanged;

    public ItemTextLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        setMaxTextSize(DEFAULT_MAX_SP);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        content = getChildAt(0);
        description = findViewById(R.id.item_description);
        action = findViewById(R.id.item_action);
    }

    void setMaxTextSize(int sp) {
        maxSizePx = sizePx(sp);
        measuredHeight = -1;
        requestLayout();
    }

    void setEntry(Checklist.Entry entry) {
        if (this.entry == entry) {
            return;
        }
        this.entry = entry;
        description.setText(entry.description);
        action.setText(entry.action);
        action.setVisibility(entry.action.isEmpty() ? GONE : VISIBLE);
        measuredHeight = -1;
        reachedBottom = false;
        scrollTo(0, 0);
        requestLayout();
    }

    void setOnReadingChanged(Runnable callback) {
        onReadingChanged = callback;
    }

    boolean overflows() {
        return overflow;
    }

    boolean canCheck() {
        return measuredHeight >= 0 && (!overflow || reachedBottom);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int height = MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom();
        if (entry != null && width > 0 && height > 0
                && (measuredWidth != width || measuredHeight != height)) {
            measuredWidth = width;
            measuredHeight = height;
            reachedBottom = false;
            int low = Math.min(maxSizePx, sizePx(ItemAppearance.MIN_FONT_SP));
            int high = maxSizePx;
            int exactWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
            // Long instructions only need a trial at the minimum before scrolling.
            overflow = measureText(low, exactWidth) > height;
            if (!overflow && low < high && measureText(high, exactWidth) > height) {
                while (low < high) {
                    int trial = low + (high - low + 1) / 2;
                    if (measureText(trial, exactWidth) <= height) {
                        low = trial;
                    } else {
                        high = trial - 1;
                    }
                }
                measureText(low, exactWidth);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private int measureText(int size, int widthSpec) {
        description.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        action.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        content.measure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        return content.getMeasuredHeight();
    }

    private int sizePx(int sp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        updateReading();
    }

    @Override
    protected void onScrollChanged(int left, int top, int previousLeft, int previousTop) {
        super.onScrollChanged(left, top, previousLeft, previousTop);
        updateReading();
    }

    private void updateReading() {
        if (measuredHeight >= 0 && overflow && !canScrollVertically(1)) {
            reachedBottom = true;
        }
        if (onReadingChanged != null) {
            onReadingChanged.run();
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (overflow && event.getActionMasked() == MotionEvent.ACTION_MOVE
                && getParent() instanceof ItemCardLayout card && card.wantsBackFromText()) {
            // The text view yields its scroll request once the parent detects a Back swipe.
            card.requestDisallowInterceptTouchEvent(false);
            return true;
        }
        return (overflow || event.getActionMasked() == MotionEvent.ACTION_CANCEL)
                && super.dispatchTouchEvent(event);
    }
}
