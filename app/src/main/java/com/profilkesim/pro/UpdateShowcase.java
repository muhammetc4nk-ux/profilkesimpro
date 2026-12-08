package com.profilkesim.pro;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

final class UpdateShowcase extends LinearLayout {
    private static final int[] ICONS = {
        android.R.drawable.ic_menu_crop,
        android.R.drawable.ic_menu_sort_by_size,
        R.drawable.ic_live_chat
    };
    private static final String[] HEADINGS = {
        "Çiz ve önizle", "Kesim listesini hazırla", "Firmalarla iletişim kur"
    };
    private static final String[] DETAILS = {
        "Cam balkon ve doğrama çizimlerini 3B olarak incele.",
        "Profil kesimlerini planla, fireyi gör ve PDF raporu al.",
        "Canlı Sohbet’ten mesaj, ses kaydı ve belge paylaş."
    };
    private final LinearLayout card;
    private final ImageView icon;
    private final TextView heading;
    private final TextView detail;
    private final TextView status;
    private final ProgressBar progress;
    private int slide;
    private final Runnable rotate = this::advance;

    UpdateShowcase(Context context, String version) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(20), dp(6), dp(20), dp(12));

        card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable backdrop = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff132638, 0xff17544f});
        backdrop.setCornerRadius(dp(15));
        backdrop.setStroke(dp(1), 0xff5b9e90);
        card.setBackground(backdrop);
        addView(card, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        TextView brand = text("OptiProfil " + version, 13, 0xffb5eedb, true);
        card.addView(brand);
        icon = new ImageView(context);
        icon.setImageTintList(ColorStateList.valueOf(0xff94ead0));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams iconSize = new LayoutParams(dp(28), dp(28));
        iconSize.topMargin = dp(10);
        card.addView(icon, iconSize);
        heading = text("", 18, 0xfff4fffb, true);
        card.addView(heading);
        detail = text("", 13, 0xffd0e8e7, false);
        detail.setMinLines(2);
        card.addView(detail);

        status = text("", 14, 0xffb5eedb, true);
        LayoutParams labelSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        labelSize.topMargin = dp(12);
        addView(status, labelSize);
        progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(0xff83dfbd));
        progress.setIndeterminateTintList(ColorStateList.valueOf(0xff83dfbd));
        progress.setContentDescription("Güncelleme ilerlemesi");
        addView(progress, new LayoutParams(LayoutParams.MATCH_PARENT, dp(8)));
        showSlide();
    }

    void showStatus(String message, int percent) {
        status.setText(message);
        progress.setIndeterminate(percent < 0);
        if (percent >= 0) progress.setProgress(percent);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView label = new TextView(getContext());
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setGravity(Gravity.CENTER);
        if (bold) label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return label;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showSlide() {
        icon.setImageResource(ICONS[slide]);
        heading.setText(HEADINGS[slide]);
        detail.setText(DETAILS[slide]);
    }

    private void advance() {
        if (!isAttachedToWindow() || !InterfaceMotion.enabled(getContext())) return;
        slide = (slide + 1) % HEADINGS.length;
        showSlide();
        card.setAlpha(.45f);
        card.setTranslationY(dp(4));
        card.animate().alpha(1).translationY(0).setDuration(260).start();
        postDelayed(rotate, 3600);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (InterfaceMotion.enabled(getContext())) postDelayed(rotate, 3600);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(rotate);
        card.animate().cancel();
        super.onDetachedFromWindow();
    }
}
