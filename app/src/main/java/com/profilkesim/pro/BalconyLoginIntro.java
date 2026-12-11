package com.profilkesim.pro;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;

final class BalconyLoginIntro extends FrameLayout {
    private static final long DURATION_MS = 30_000;
    private static final float DURATION_SECONDS = DURATION_MS / 1000f;
    private final ValueAnimator timeline = ValueAnimator.ofFloat(0f, DURATION_SECONDS);
    BalconyLoginIntro(Context context, Runnable dismiss) {
        super(context);
        Scene scene = new Scene(context);
        addView(scene, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        Button skip = new Button(context);
        skip.setAllCaps(false);
        skip.setText("Geç");
        skip.setTextColor(0xfff7f9fa);
        skip.setContentDescription("Açılış animasyonunu geç");
        float density = getResources().getDisplayMetrics().density;
        int inset = Math.round(16 * density);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xa8101923);
        pill.setCornerRadius(24 * density);
        pill.setStroke(Math.max(1, Math.round(density)), 0x99d8e5ee);
        skip.setBackground(new RippleDrawable(ColorStateList.valueOf(0x479eece9), pill, null));
        skip.setMinHeight(Math.round(48 * density));
        skip.setMinimumHeight(Math.round(48 * density));
        skip.setMinWidth(0);
        skip.setMinimumWidth(0);
        skip.setPadding(inset, 0, inset, 0);
        LayoutParams buttonLayout = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        buttonLayout.setMargins(inset, inset, inset, 0);
        addView(skip, buttonLayout);
        skip.setOnClickListener(view -> dismiss.run());
        Button music = WorkshopMusic.toggleButton(context);
        music.setTextColor(0xfff7f9fa);
        LayoutParams musicLayout = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        musicLayout.setMargins(inset, inset, inset, 0);
        addView(music, musicLayout);
        setOnClickListener(view -> dismiss.run());
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        timeline.setDuration(DURATION_MS);
        timeline.setInterpolator(new LinearInterpolator());
        timeline.addUpdateListener(animation -> {
            scene.seconds = (float) animation.getAnimatedValue();
            setAlpha(1f - ease(scene.seconds, 28.05f, 29.75f));
            scene.invalidate();
        });
        timeline.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (timeline.getAnimatedFraction() >= 1f) dismiss.run();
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

    private static float ease(float seconds, float start, float end) {
        float t = progress(seconds, start, end);
        return t * t * (3f - 2f * t);
    }

    private static float progress(float seconds, float start, float end) {
        return Math.max(0f, Math.min(1f, (seconds - start) / (end - start)));
    }

    private static final class Scene extends View {
        private static final int GOLD = 0xffffc58c;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Typeface title = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        private final Typeface copy = Typeface.create("sans-serif-light", Typeface.NORMAL);
        private final Bitmap rail;
        private final Bitmap glass;
        private final Bitmap terrace;
        private final Bitmap logo;
        private final RectF destination = new RectF();
        private final Shader reflection = new LinearGradient(0, 0, 1, .25f,
                new int[]{0x00ffdda9, 0x96ffdda9, 0x00e0efff}, null, Shader.TileMode.CLAMP);
        private final Matrix reflectionMatrix = new Matrix();
        private Shader shade;
        private Shader brandShade;
        private float seconds;

        Scene(Context context) {
            super(context);
            rail = BitmapFactory.decodeResource(getResources(), R.drawable.intro_rail);
            glass = BitmapFactory.decodeResource(getResources(), R.drawable.intro_glass);
            terrace = BitmapFactory.decodeResource(getResources(), R.drawable.intro_terrace);
            logo = BitmapFactory.decodeResource(getResources(), R.drawable.profilx_launcher);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (height == 0) return;
            shade = new LinearGradient(0, 0, 0, height,
                    new int[]{0x6b050c13, 0x00050c13, 0x00050b12, 0xcc050b12},
                    new float[]{0, .27f, .57f, 1}, Shader.TileMode.CLAMP);
            brandShade = new LinearGradient(0, height * .28f, 0, height,
                    new int[]{0x00071019, 0xc2071019, 0xff071019},
                    new float[]{0, .6f, 1}, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            float opening = progress(seconds, 0, 8.3f);
            float detail = progress(seconds, 7.2f, 16);
            float coast = progress(seconds, 14.7f, 28.7f);
            canvas.drawColor(0xff080e15);
            shot(canvas, rail, .86f + .14f * ease(seconds, 0, .65f), 1.2f - .055f * opening,
                    -.04f + .06f * opening, .02f - .03f * opening);
            shot(canvas, glass, ease(seconds, 7.1f, 8.45f), 1.13f + .08f * detail,
                    .03f - .06f * detail, -.01f + .04f * detail);
            shot(canvas, terrace, ease(seconds, 14.5f, 16.1f), 1.12f - .11f * coast,
                    .02f * (1 - coast), -.03f * (1 - coast));

            fill(canvas, shade, 1);
            fill(canvas, brandShade, ease(seconds, 20, 23.2f));
            float sweep = seconds < 12 ? progress(seconds, 6.85f, 8.55f)
                    : progress(seconds, 14.25f, 16.35f);
            reflectionMatrix.setScale(width * .76f, height);
            reflectionMatrix.postTranslate(width * (1.65f * sweep - .7f), 0);
            reflection.setLocalMatrix(reflectionMatrix);
            fill(canvas, reflection, (float) (.82f * Math.sin(Math.PI * sweep)));

            float unit = Math.min(width / 560f, height / 700f);
            float left = width * .08f;
            float baseline = height * .85f - 5 * unit;
            caption(canvas, "Her milimetre", "hesapta.", left, baseline, unit,
                    ease(seconds, 1.65f, 2.7f) * (1 - ease(seconds, 6, 7.15f)));
            caption(canvas, "Her kesim", "planda.", left, baseline, unit,
                    ease(seconds, 9.15f, 10.25f) * (1 - ease(seconds, 13.6f, 14.75f)));

            float reveal = ease(seconds, 21.15f, 23.6f);
            float brandBaseline = height * .83f + 15 * unit * (1 - reveal);
            if (logo != null && reveal > 0) {
                float size = 88 * unit;
                destination.set(left, brandBaseline - size - 66 * unit, left + size, brandBaseline - 66 * unit);
                paint.setColor(0xffffffff);
                paint.setAlpha(Math.round(reveal * 255));
                canvas.drawBitmap(logo, null, destination, paint);
                paint.setAlpha(255);
            }
            paint.setTypeface(title);
            paint.setTextSize(72 * unit);
            paint.setColor(opacity(0xfffffaf1, reveal));
            canvas.drawText("Profil", left, brandBaseline, paint);
            float wordWidth = paint.measureText("Profil");
            paint.setColor(opacity(GOLD, reveal));
            canvas.drawText("X", left + wordWidth, brandBaseline, paint);

            float right = width * .92f;
            float bar = height * .9475f;
            paint.setStrokeWidth(Math.max(1, 2 * unit));
            paint.setColor(0x50ffe0bf);
            canvas.drawLine(left, bar, right, bar, paint);
            paint.setColor(GOLD);
            canvas.drawLine(left, bar, left + (right - left) * progress(seconds, 0, 29.65f), bar, paint);
        }

        private void shot(Canvas canvas, Bitmap bitmap, float alpha, float zoom, float x, float y) {
            if (alpha <= 0 || bitmap == null) return;
            float width = getWidth(), height = getHeight();
            float scale = Math.max(width / bitmap.getWidth(), height / bitmap.getHeight()) * zoom;
            float halfWidth = bitmap.getWidth() * scale / 2;
            float halfHeight = bitmap.getHeight() * scale / 2;
            float cx = width * (.5f + x), cy = height * (.5f + y);
            destination.set(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight);
            paint.setColor(opacity(0xffffffff, alpha));
            canvas.drawBitmap(bitmap, null, destination, paint);
        }

        private void fill(Canvas canvas, Shader shader, float alpha) {
            if (alpha <= 0 || shader == null) return;
            paint.setColor(opacity(0xffffffff, alpha));
            paint.setShader(shader);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setShader(null);
        }

        private void caption(Canvas canvas, String first, String second, float left,
                             float baseline, float unit, float alpha) {
            if (alpha <= 0) return;
            baseline += 15 * unit * (1 - alpha);
            paint.setColor(opacity(GOLD, alpha));
            paint.setStrokeWidth(Math.max(1, 2 * unit));
            canvas.drawLine(left, baseline - 90 * unit, left + 30 * unit, baseline - 90 * unit, paint);
            paint.setTypeface(copy);
            paint.setTextSize(36 * unit);
            paint.setColor(opacity(0xfffcf9f4, alpha));
            canvas.drawText(first, left, baseline - 40 * unit, paint);
            canvas.drawText(second, left, baseline, paint);
        }

        private static int opacity(int color, float alpha) {
            return (color & 0x00ffffff) | (Math.round(alpha * 255) << 24);
        }
    }
}
