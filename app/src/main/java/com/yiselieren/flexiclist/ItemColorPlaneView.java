package com.yiselieren.flexiclist;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

public final class ItemColorPlaneView extends View {
    interface OnColorChangedListener {
        void onColorChanged(float saturation, float brightness);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final float density;
    private final float markerRadius;
    private Shader saturationGradient;
    private Shader brightnessGradient;
    private float hue;
    private float saturation;
    private float brightness;
    private OnColorChangedListener listener;

    public ItemColorPlaneView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        markerRadius = 9 * density;
    }

    void setOnColorChangedListener(OnColorChangedListener listener) {
        this.listener = listener;
    }

    void setSelection(float hue, float saturation, float brightness) {
        if (this.hue != hue) {
            this.hue = hue;
            updateSaturationGradient();
        }
        this.saturation = saturation;
        this.brightness = brightness;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float inset = markerRadius + 3 * density;
        bounds.set(inset, inset, width - inset, height - inset);
        if (!bounds.isEmpty()) {
            updateSaturationGradient();
            brightnessGradient = new LinearGradient(
                    0, bounds.top, 0, bounds.bottom, Color.TRANSPARENT, Color.BLACK,
                    Shader.TileMode.CLAMP);
        }
    }

    private void updateSaturationGradient() {
        if (!bounds.isEmpty()) {
            int hueColor = Color.HSVToColor(new float[]{hue, 1f, 1f});
            saturationGradient = new LinearGradient(bounds.left, 0, bounds.right, 0,
                    Color.WHITE, hueColor, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bounds.isEmpty()) {
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        float cornerRadius = 8 * density;
        paint.setShader(saturationGradient);
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, paint);
        paint.setShader(brightnessGradient);
        canvas.drawRoundRect(bounds, cornerRadius, cornerRadius, paint);
        paint.setShader(null);

        float x = bounds.left + saturation * bounds.width();
        float y = bounds.top + (1f - brightness) * bounds.height();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4 * density);
        paint.setColor(Color.BLACK);
        canvas.drawCircle(x, y, markerRadius, paint);
        paint.setStrokeWidth(2 * density);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, markerRadius, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (bounds.isEmpty()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                // Fall through to choose the point under the finger.
            case MotionEvent.ACTION_MOVE:
                selectAt(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_UP:
                selectAt(event.getX(), event.getY());
                getParent().requestDisallowInterceptTouchEvent(false);
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        float step = 0.05f;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                changeSelection(saturation - step, brightness);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                changeSelection(saturation + step, brightness);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                changeSelection(saturation, brightness + step);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                changeSelection(saturation, brightness - step);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private void selectAt(float x, float y) {
        changeSelection((x - bounds.left) / bounds.width(), (bounds.bottom - y) / bounds.height());
    }

    private void changeSelection(float saturation, float brightness) {
        this.saturation = Math.max(0f, Math.min(1f, saturation));
        this.brightness = Math.max(0f, Math.min(1f, brightness));
        invalidate();
        if (listener != null) {
            listener.onColorChanged(this.saturation, this.brightness);
        }
    }
}
