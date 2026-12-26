package com.yiselieren.flexiclist;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.RelativeLayout;

public final class ItemCardLayout extends RelativeLayout {
    private static final int BACK_SWIPE_DP = 64;
    private final BackSwipe swipe;
    private Runnable navigateBack;
    private boolean rtl;
    private boolean scrollableText;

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

    void setScrollableText(boolean scrollable) {
        scrollableText = scrollable;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> swipe.start(event.getX(), event.getY(), rtl);
            case MotionEvent.ACTION_MOVE -> swipe.move(event.getX(), event.getY());
            case MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> swipe.cancel();
            case MotionEvent.ACTION_UP -> {
                swipe.move(event.getX(), event.getY());
                if (swipe.claimed() || !scrollableText && swipe.dragged()) {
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
        return swipe.claimed() || super.onInterceptTouchEvent(event);
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallow) {
        // A ScrollView can request this on down while stopping a previous fling.
        if (!disallow || !swipe.undecided()) {
            super.requestDisallowInterceptTouchEvent(disallow);
        }
    }
}
