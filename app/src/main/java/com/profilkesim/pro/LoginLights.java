package com.profilkesim.pro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

final class LoginLights extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] hsv = {0, .83f, 1f};
    private final float density;

    LoginLights(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean animated = isShown() && getWindowVisibility() == VISIBLE && hasWindowFocus()
                && InterfaceMotion.enabled(getContext());
        float bass = animated ? WorkshopMusic.pulse() : 0f;
        float phase = animated ? (SystemClock.uptimeMillis() % 3600) / 10f : 0;
        float width = getWidth();
        float height = getHeight();
        drawPair(canvas, width, height, phase, bass);
        canvas.save();
        canvas.translate(width, 0);
        canvas.rotate(90);
        drawPair(canvas, height, width, phase + 92, bass);
        canvas.restore();
        if (animated) postInvalidateDelayed(33);
    }

    private void drawPair(Canvas canvas, float across, float along, float phase, float bass) {
        int count = Math.max(1, Math.round(along / (9.5f * density)));
        float pitch = along / count;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < count; i++) {
                float wave = (float) (.5 + .5 * Math.cos(Math.toRadians(phase + i * 21 + side * 115)));
                hsv[0] = (phase + i * 12 + side * 150) % 360;
                paint.setColor(Color.HSVToColor(hsv));
                float y = (i + .5f) * pitch;
                float edge = density * 4.5f;
                float x = side == 0 ? edge : across - edge;
                float reach = density * (8 + bass * (12 + 17 * wave));
                paint.setAlpha(Math.round(30 + bass * 91 * wave));
                canvas.drawRoundRect(side == 0 ? 0 : across - reach, y - pitch * .46f,
                        side == 0 ? reach : across, y + pitch * .46f, density * 6, density * 6, paint);
                paint.setAlpha(Math.round(142 + bass * (65 + 46 * wave)));
                canvas.drawRoundRect(x - density * 2.15f, y - pitch * .34f, x + density * 2.15f,
                        y + pitch * .34f, density * 2, density * 2, paint);
            }
        }
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        invalidate();
    }
}
