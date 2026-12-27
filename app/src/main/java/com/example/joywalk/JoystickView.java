package com.example.joywalk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** x: восток (+), y: север (+), оба от -1 до 1 */
public class JoystickView extends View {
    float x, y;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    JoystickView(Context c) { super(c); }

    @Override protected void onDraw(Canvas c) {
        float r = getWidth() / 2f, knob = r / 3f, range = r - knob;
        paint.setColor(0x66000000);
        c.drawCircle(r, r, r, paint);
        paint.setColor(0xFF2E9E44);
        c.drawCircle(r + x * range, r - y * range, knob, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
            x = 0; y = 0;
        } else {
            float r = getWidth() / 2f, range = r - r / 3f;
            float dx = (e.getX() - r) / range, dy = (r - e.getY()) / range;
            float len = (float) Math.hypot(dx, dy);
            if (len > 1) { dx /= len; dy /= len; }
            x = dx; y = dy;
        }
        invalidate();
        return true;
    }
}
