package com.yiselieren.flexiclist;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.OverScroller;

import androidx.appcompat.widget.AppCompatEditText;

public final class FlingEditText extends AppCompatEditText {
    private final OverScroller scroller;
    private final GestureDetector gestures;
    private boolean trackFling;
    private boolean dragScrolled;

    public FlingEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        scroller = new OverScroller(context);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onFling(MotionEvent start, MotionEvent end, float velocityX, float velocityY) {
                if (!trackFling || !dragScrolled || Math.abs(velocityY) <= Math.abs(velocityX)) {
                    return false;
                }
                int velocity = Math.round(-velocityY);
                if (velocity == 0 || !canScrollVertically(Integer.signum(velocity))) {
                    return false;
                }
                scroller.fling(0, getScrollY(), 0, velocity,
                        0, 0, 0, maxScrollY());
                postInvalidateOnAnimation();
                return true;
            }
        });
        gestures.setOnDoubleTapListener(null);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            stopFling();
            trackFling = event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER && !hasSelection();
            dragScrolled = false;
        }

        int previousY = getScrollY();
        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_MOVE && getScrollY() != previousY) {
            dragScrolled = true;
        }
        trackFling &= event.getPointerCount() == 1 && !hasSelection();
        // The text field handles taps, selection, and the drag itself.
        gestures.onTouchEvent(event);
        return handled;
    }

    @Override
    public void computeScroll() {
        super.computeScroll();
        if (scroller.computeScrollOffset()) {
            scrollTo(getScrollX(), Math.min(scroller.getCurrY(), maxScrollY()));
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int before, int count) {
        stopFling();
        super.onTextChanged(text, start, before, count);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        stopFling();
        super.onSizeChanged(width, height, oldWidth, oldHeight);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopFling();
        super.onDetachedFromWindow();
    }

    private void stopFling() {
        if (scroller != null) {
            scroller.forceFinished(true);
        }
    }

    private int maxScrollY() {
        return Math.max(0, computeVerticalScrollRange() - computeVerticalScrollExtent());
    }
}
