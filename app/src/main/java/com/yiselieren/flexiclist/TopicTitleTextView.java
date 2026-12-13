package com.yiselieren.flexiclist;

import android.content.Context;
import android.text.Layout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.widget.TextView;

public final class TopicTitleTextView extends TextView {
    private final TextPaint measurementPaint = new TextPaint();
    private boolean fitOnOneLine = true;

    public TopicTitleTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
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
            int textSize = getResources().getDimensionPixelSize(R.dimen.topic_title_max_size);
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
        int minSize = getResources().getDimensionPixelSize(R.dimen.topic_title_min_size);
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
