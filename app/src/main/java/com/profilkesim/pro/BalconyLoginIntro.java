package com.profilkesim.pro;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;

final class BalconyLoginIntro extends FrameLayout {
    private static final long DURATION_MS = 30_000;
    private static final float DURATION_SECONDS = DURATION_MS / 1000f;
    private final ValueAnimator timeline = ValueAnimator.ofFloat(0f, DURATION_SECONDS);
    private final View loginContent;
    private int originalAccessibility;

    BalconyLoginIntro(Context context, View loginContent) {
        super(context);
        this.loginContent = loginContent;
        Scene scene = new Scene(context);
        addView(scene, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        Button skip = new Button(context);
        skip.setAllCaps(false);
        skip.setText("Geç");
        skip.setTextColor(0xffdaf5fb);
        skip.setContentDescription("Açılış animasyonunu geç");
        float density = getResources().getDisplayMetrics().density;
        int inset = Math.round(16 * density);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xff0a1b2d);
        pill.setCornerRadius(24 * density);
        pill.setStroke(Math.max(1, Math.round(density)), 0xff548695);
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
        skip.setOnClickListener(view -> dismiss());
        setOnClickListener(view -> dismiss());
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        timeline.setDuration(DURATION_MS);
        timeline.setInterpolator(new LinearInterpolator());
        timeline.addUpdateListener(animation -> {
            scene.seconds = (float) animation.getAnimatedValue();
            setAlpha(1f - ease(scene.seconds, DURATION_SECONDS - 1.2f, DURATION_SECONDS));
            scene.invalidate();
        });
        timeline.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (timeline.getAnimatedFraction() >= 1f) dismiss();
            }
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        originalAccessibility = loginContent.getImportantForAccessibility();
        loginContent.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        timeline.start();
    }

    @Override protected void onDetachedFromWindow() {
        timeline.cancel();
        loginContent.setImportantForAccessibility(originalAccessibility);
        super.onDetachedFromWindow();
    }

    private void dismiss() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }

    private static float ease(float seconds, float start, float end) {
        float t = Math.max(0f, Math.min(1f, (seconds - start) / (end - start)));
        return t * t * (3f - 2f * t);
    }

    private static final class Scene extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Typeface title = Typeface.create("sans-serif-light", Typeface.NORMAL);
        private final Typeface caption = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        private final Shader glass = new LinearGradient(0, 108, 97, 300,
                new int[]{0xe72f566d, 0xba244759, 0xf1112539}, null, Shader.TileMode.CLAMP);
        private final Shader reflection = new LinearGradient(0, 0, 100, 0,
                new int[]{0x00ccf8ff, 0x9accf8ff, 0x00ccf8ff}, null, Shader.TileMode.CLAMP);
        private Shader background;
        private float seconds;

        Scene(Context context) {
            super(context);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setTextAlign(Paint.Align.CENTER);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (width > 0 && height > 0) {
                background = new RadialGradient(width * .5f, height * .42f, Math.max(width, height) * .67f,
                        new int[]{0xff193b4e, 0xff0a1b2d, 0xff050c17},
                        new float[]{0f, .58f, 1f}, Shader.TileMode.CLAMP);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            paint.setColor(0xffffffff);
            paint.setShader(background);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setShader(null);

            float scale = Math.min(1.65f * getResources().getDisplayMetrics().density,
                    Math.min(getWidth() / 392f, getHeight() / 430f));
            canvas.save();
            canvas.translate((getWidth() - 400f * scale) / 2f, (getHeight() - 408f * scale) / 2f);
            canvas.scale(scale, scale);
            drawBlueprint(canvas);
            drawBalcony(canvas);
            drawBrand(canvas);
            line(canvas, 145, 399, 255, 399, 1.3f, 0xff294452);
            line(canvas, 145, 399, 145 + 110 * seconds / DURATION_SECONDS, 399, 1.3f, 0xff9eece9);
            canvas.restore();
        }

        private void drawBlueprint(Canvas canvas) {
            float grid = ease(seconds, 0, 3) * (1 - .8f * ease(seconds, 20, 25));
            int gridColor = opacity(0xff38677a, grid * .39f);
            for (int x = 24; x <= 376; x += 16) line(canvas, x, 61, x, 319, .5f, gridColor);
            for (int y = 69; y <= 309; y += 16) line(canvas, 24, y, 376, y, .5f, gridColor);

            float dimensions = ease(seconds, 1, 5) * (1 - ease(seconds, 8, 12));
            int dimensionColor = opacity(0xff83c8d2, dimensions);
            line(canvas, 46, 82, 46, 101, .8f, dimensionColor);
            line(canvas, 354, 82, 354, 101, .8f, dimensionColor);
            line(canvas, 46, 87, 354, 87, .8f, dimensionColor);
            line(canvas, 31, 100, 31, 299, .8f, dimensionColor);
            line(canvas, 27, 100, 36, 100, .8f, dimensionColor);
            line(canvas, 27, 299, 36, 299, .8f, dimensionColor);
        }

        private void drawBalcony(Canvas canvas) {
            float rail = ease(seconds, 1.5f, 5);
            float upright = ease(seconds, 3.5f, 6);
            int frame = opacity(0xff8ed7e1, rail);
            line(canvas, 200 - 154 * rail, 100, 200 + 154 * rail, 100, 2.6f, frame);
            line(canvas, 200 - 163 * rail, 299, 200 + 163 * rail, 299, 2.6f, frame);
            line(canvas, 200 - 154 * rail, 307, 200 + 154 * rail, 307, 1, opacity(0xff548695, rail));
            line(canvas, 46, 100, 46, 100 + 199 * upright, 2, frame);
            line(canvas, 354, 100, 354, 100 + 199 * upright, 2, frame);

            float open = ease(seconds, 10, 15) * (1 - ease(seconds, 16.5f, 22));
            for (int index = 2; index >= 0; index--) {
                float arrive = ease(seconds, 5 + index * .85f, 8.3f + index * .85f);
                if (arrive > 0f) {
                    canvas.save();
                    canvas.translate(51 + index * 100 - index * 76 * open, 105 - 14 * (1 - arrive));
                    drawPane(canvas, arrive, index);
                    canvas.restore();
                }
            }
        }

        private void drawPane(Canvas canvas, float arrive, int index) {
            paint.setColor(opacity(0xffffffff, arrive));
            paint.setShader(glass);
            canvas.drawRoundRect(0, 0, 98, 190, 2, 2, paint);
            paint.setShader(null);

            float sweep = ease(seconds, 8 + index * .35f, 12 + index * .35f)
                    + ease(seconds, 21.7f + index * .28f, 25 + index * .28f);
            float beam = -180 + 420 * (sweep % 1f);
            canvas.save();
            canvas.clipRect(1, 1, 97, 189);
            canvas.skew(-.42f, 0);
            canvas.translate(beam, 0);
            paint.setShader(reflection);
            canvas.drawRect(0, 0, 100, 190, paint);
            paint.setShader(null);
            canvas.restore();

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f);
            paint.setColor(opacity(0xffa4dce5, arrive));
            canvas.drawRoundRect(0, 0, 98, 190, 2, 2, paint);
            paint.setStyle(Paint.Style.FILL);
            line(canvas, 12, 49, 37, 19, .8f, opacity(0xffc0eef5, arrive * .47f));
            line(canvas, 18, 63, 54, 20, .8f, opacity(0xffc0eef5, arrive * .32f));
            line(canvas, 87, 86, 87, 106, 2.4f, opacity(0xffcceff1, arrive));
        }

        private void drawBrand(Canvas canvas) {
            float reveal = ease(seconds, 22, 25.5f);
            float offset = 9 * (1 - reveal);
            paint.setTypeface(title);
            paint.setTextSize(42);
            paint.setColor(opacity(0xfff0faff, reveal));
            canvas.drawText("ProfilX", 200, 354 + offset, paint);
            paint.setTypeface(caption);
            paint.setTextSize(11);
            paint.setColor(opacity(0xffa7d4df, reveal));
            canvas.drawText("CANNUR YAPI CAM SİSTEMLERİ", 200, 375 + offset, paint);
        }

        private void line(Canvas canvas, float x1, float y1, float x2, float y2, float width, int color) {
            paint.setStrokeWidth(width);
            paint.setColor(color);
            canvas.drawLine(x1, y1, x2, y2, paint);
        }

        private static int opacity(int color, float alpha) {
            return (color & 0x00ffffff) | (Math.round(alpha * 255) << 24);
        }
    }
}
