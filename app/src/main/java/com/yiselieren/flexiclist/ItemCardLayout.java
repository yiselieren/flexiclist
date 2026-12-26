package com.yiselieren.flexiclist;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.RelativeLayout;

public final class ItemCardLayout extends RelativeLayout {
    private static final int BACK_SWIPE_DP = 64;
    private final BackSwipe swipe;
    private Runnable navigateBack;
    private boolean rtl;
    private View scrollableText;
    private boolean textGesture;
    private boolean interceptionDisallowed;

    public ItemCardLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        swipe = new BackSwipe(ViewConfiguration.get(context).getScaledTouchSlop(),
                BACK_SWIPE_DP * getResources().getDisplayMetrics().density);
    }

    void setBackAction(Runnable action) {
        navigateBack = action;
    }

    void setItemRtl(boolean rtl) {
        this.rtl = rtl;
    }

    void setScrollableText(View scrollable) {
        scrollableText = scrollable;
    }

    boolean wantsBackFromText() {
        return textGesture && swipe.wantsBack();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                swipe.start(event.getX(), event.getY(), rtl);
                interceptionDisallowed = false;
                View text = scrollableText;
                float x = event.getX();
                float y = event.getY();
                textGesture = text != null && x >= text.getLeft() && x < text.getRight()
                        && y >= text.getTop() && y < text.getBottom();
            }
            case MotionEvent.ACTION_MOVE -> swipe.move(event.getX(), event.getY());
            case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> swipe.cancel();
            case MotionEvent.ACTION_UP -> {
                swipe.move(event.getX(), event.getY());
                if (!interceptionDisallowed && (swipe.claimed() || !textGesture && swipe.dragged())) {
                    boolean back = swipe.finishes(event.getX(), event.getY());
                    // Finish this gesture without activating a check or uncheck tap target.
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    try {
                        super.dispatchTouchEvent(cancel);
                    } finally {
                        cancel.recycle();
                    }
                    if (back && navigateBack != null) {
                        navigateBack.run();
                    }
                    return true;
                }
            }
            default -> {
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return !interceptionDisallowed
                && (swipe.claimed() || super.onInterceptTouchEvent(event));
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        interceptionDisallowed = disallow;
        super.requestDisallowInterceptTouchEvent(disallow);
    }
}
