package com.yiselieren.flexiclist;

import android.content.Context;
import android.text.Layout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.TypedValue;
import androidx.appcompat.widget.AppCompatTextView;

public final class ListTitleTextView extends AppCompatTextView {
    private final TextPaint measurementPaint = new TextPaint();
    private final int maxTextSize;
    private int minTextSize;
    private boolean fitOnOneLine = true;

    public ListTitleTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        maxTextSize = Math.round(getTextSize());
        minTextSize = getResources().getDimensionPixelSize(R.dimen.list_title_min_size);
    }

    /** Titles that need a smaller size than this wrap instead. */
    void setMinTextSize(int sizePx) {
        if (minTextSize != sizePx) {
            minTextSize = sizePx;
            requestLayout();
        }
    }

    void setFitOnOneLine(boolean fit) {
        if (fitOnOneLine != fit) {
            fitOnOneLine = fit;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        if (fitOnOneLine) {
            int textSize = maxTextSize;
            if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
                int availableWidth = MeasureSpec.getSize(widthSpec)
                        - getCompoundPaddingLeft() - getCompoundPaddingRight();
                textSize = fittingSize(textSize, availableWidth);
            }
            if (getTextSize() != textSize) {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private int fittingSize(int maxSize, int availableWidth) {
        int minSize = Math.min(maxSize, minTextSize);
        measurementPaint.set(getPaint());
        CharSequence title = getText();
        measurementPaint.setTextSize(maxSize);
        if (Layout.getDesiredWidth(title, measurementPaint) <= availableWidth) {
            return maxSize;
        }

        // The minimum remains usable even when the title needs to wrap.
        while (minSize < maxSize) {
            int candidate = minSize + (maxSize - minSize + 1) / 2;
            measurementPaint.setTextSize(candidate);
            if (Layout.getDesiredWidth(title, measurementPaint) <= availableWidth) {
                minSize = candidate;
            } else {
                maxSize = candidate - 1;
            }
        }
        return minSize;
    }
}
