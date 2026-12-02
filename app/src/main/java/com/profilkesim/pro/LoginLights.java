package com.profilkesim.pro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

final class LoginLights extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] hsv = {0, .75f, 1f};
    private final float density;

    LoginLights(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean animated = isShown() && getWindowVisibility() == VISIBLE && hasWindowFocus()
                && InterfaceMotion.ambient(getContext());
        if(!animated&&InterfaceMotion.mode(getContext())==InterfaceMotion.Mode.STILL)return;
        float bass = animated ? WorkshopMusic.pulse() : 0f;
        float pulse = (float) Math.pow(bass, .65);
        float phase = animated ? (SystemClock.uptimeMillis() % 3600) / 10f : 0;
        float width = getWidth();
        float height = getHeight();
        int count = Math.max(1, Math.round(height / (12 * density)));
        float pitch = height / count;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < count; i++) {
                float wave = (float) (.5 + .5 * Math.cos(Math.toRadians(phase + i * 21 + side * 115)));
                hsv[0] = (phase + i * 12 + side * 150) % 360;
                paint.setColor(Color.HSVToColor(hsv));
                float y = (i + .5f) * pitch;
                float edge = density * (4 + 4 * wave);
                float x = side == 0 ? edge : width - edge;
                float reach = density * (5 + pulse * (8 + 16 * wave));
                paint.setAlpha(Math.round(22 + pulse * 65 * wave));
                canvas.drawRoundRect(side == 0 ? 0 : width - reach, y - pitch * .43f,
                        side == 0 ? reach : width, y + pitch * .43f, density * 6, density * 6, paint);
                paint.setAlpha(Math.round(108 + pulse * 128 * wave));
                canvas.drawRoundRect(x - density * 1.7f, y - pitch * .26f, x + density * 1.7f,
                        y + pitch * .26f, density * 2, density * 2, paint);
            }
        }
        if (animated) postInvalidateDelayed(33);
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        invalidate();
    }
}
