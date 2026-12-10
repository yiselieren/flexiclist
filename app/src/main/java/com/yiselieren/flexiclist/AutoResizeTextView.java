package com.yiselieren.flexiclist;

import android.content.Context;
import android.text.Layout;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.widget.TextViewCompat;

public final class AutoResizeTextView extends AppCompatTextView {
    static final int MIN_TEXT_SIZE_PX = 26;
    static final int MAX_TEXT_SIZE_PX = 128;

    private int previousWidthSpec;
    private int previousHeightSpec;

    public AutoResizeTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setEllipsize(TextUtils.TruncateAt.END);
    }

    void setTextSizeRange(int minSizePx, int maxSizePx) {
        if (minSizePx == maxSizePx) {
            TextViewCompat.setAutoSizeTextTypeUniformWithPresetSizes(
                    this, new int[]{maxSizePx}, TypedValue.COMPLEX_UNIT_PX);
        } else {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    this, minSizePx, maxSizePx, 1, TypedValue.COMPLEX_UNIT_PX);
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int count) {
        resetLineLimit();
        super.onTextChanged(text, start, before, count);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (previousWidthSpec != widthMeasureSpec || previousHeightSpec != heightMeasureSpec) {
            previousWidthSpec = widthMeasureSpec;
            previousHeightSpec = heightMeasureSpec;
            resetLineLimit();
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        Layout layout = getLayout();
        int textHeight = getHeight() - getCompoundPaddingTop() - getCompoundPaddingBottom();
        if (layout == null || textHeight <= 0 || layout.getHeight() <= textHeight) {
            return;
        }

        // Limit the rendered lines so TextView can ellipsize without changing the source text.
        int lastLine = layout.getLineForVertical(textHeight - 1);
        int lines = layout.getLineBottom(lastLine) <= textHeight ? lastLine + 1 : lastLine;
        int visibleLines = Math.max(1, lines);
        if (getMaxLines() != visibleLines) {
            setMaxLines(visibleLines);
        }
    }

    private void resetLineLimit() {
        if (getMaxLines() != Integer.MAX_VALUE) {
            setMaxLines(Integer.MAX_VALUE);
        }
    }
}
