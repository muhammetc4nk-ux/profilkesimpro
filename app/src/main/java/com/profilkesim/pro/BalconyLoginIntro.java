package com.profilkesim.pro;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;

final class BalconyLoginIntro extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator timeline = ValueAnimator.ofFloat(0f, 1f);

    BalconyLoginIntro(Context context) {
        super(context);
        setContentDescription("Cam balkon açılış animasyonunu geç");
        setFocusable(true);
        setOnClickListener(view -> dismiss());
        timeline.setDuration(2450);
        timeline.setInterpolator(new android.view.animation.LinearInterpolator());
        timeline.addUpdateListener(animation -> {
            float elapsed = (float) animation.getAnimatedValue();
            setAlpha(1f - ease((elapsed - .86f) / .14f));
            invalidate();
        });
        timeline.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (timeline.getAnimatedFraction() >= 1f) dismiss();
            }
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        timeline.start();
    }

    @Override protected void onDetachedFromWindow() {
        timeline.cancel();
        super.onDetachedFromWindow();
    }

    private void dismiss() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }

    private static float ease(float progress) {
        float t = Math.max(0f, Math.min(1f, progress));
        return t * t * (3f - 2f * t);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(0xff081421);
        float size = Math.min(getWidth(), getHeight() * .74f);
        canvas.save();
        canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        canvas.scale(size / 320f, size / 320f);
        float t = (float) timeline.getAnimatedValue();

        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.2f);
        paint.setColor(0xff29465a);
        canvas.drawLine(43, 200, 270, 200, paint);
        canvas.drawLine(53, 207, 260, 207, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.6f);
        paint.setColor(0xff79e6e9);
        canvas.drawRoundRect(49, 77, 271, 196, 3, 3, paint);
        paint.setStyle(Paint.Style.FILL);

        for (int i = 2; i >= 0; i--) {
            float x = 52 + i * 72;
            float slide = ease((t - .13f - i * .048f) / .43f);
            float closed = ease((t - .62f) / .23f);
            drawPane(canvas, x - i * 42 * slide * (1 - closed), 83 - i * 2 * slide * (1 - closed));
        }

        paint.setShader(null);
        paint.setAlpha(Math.round(255 * ease((t - .38f) / .22f)));
        paint.setColor((paint.getAlpha() << 24) | 0x00f2fbff);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(32);
        canvas.drawText("ProfilX", 160, 249, paint);
        paint.setColor((paint.getAlpha() << 24) | 0x009ed6e2);
        paint.setTextSize(12);
        canvas.drawText("CANNUR YAPI CAM SİSTEMLERİ", 160, 271, paint);
        canvas.restore();
    }

    private void drawPane(Canvas canvas, float left, float top) {
        float right = left + 70, bottom = top + 109;
        paint.setColor(Color.WHITE);
        paint.setShader(new LinearGradient(left, top, right, bottom,
                new int[]{0xd5275068, 0xe1377083, 0xf0183448}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(left, top, right, bottom, 2, 2, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        paint.setColor(0xff8bcbd5);
        canvas.drawRoundRect(left, top, right, bottom, 2, 2, paint);
        paint.setStrokeWidth(.8f);
        paint.setColor(0x849ed5e1);
        canvas.drawLine(left + 9, top + 34, left + 32, top + 11, paint);
        canvas.drawLine(left + 12, top + 47, left + 44, top + 15, paint);
        paint.setStrokeWidth(2);
        paint.setColor(0xffb5e9ed);
        canvas.drawLine(right - 9, top + 53, right - 9, top + 66, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
