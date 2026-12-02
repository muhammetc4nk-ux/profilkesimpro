package com.profilkesim.pro;

import android.content.Context;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class AccessBranding extends LinearLayout {
    AccessBranding(Context context, boolean compact) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackgroundColor(0x9c091424);
        setPadding(dp(14), dp(compact ? 6 : 12), dp(14), dp(compact ? 3 : 12));
        addView(new InterfaceMotion.BeatStrip(context), new LayoutParams(-1, dp(23)));

        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.cannuryapi_access_logo);
        logo.setContentDescription("Can Nur Yapı logosu");
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int size = dp(compact ? 66 : 144);
        LayoutParams logoMargins = new LayoutParams(size, size);
        logoMargins.setMargins(0, dp(5), 0, dp(7));
        addView(logo, logoMargins);

        TextView name = label(context, "CANNURYAPI cambalkon SİSTEMLERİ", compact ? 14 : 18, 0xfff8e1a4);
        name.setTypeface(null, Typeface.BOLD);
        addView(name, new LayoutParams(-1, -2));

        TextView signature = new TextView(context) {
            @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
                super.onSizeChanged(width, height, oldWidth, oldHeight);
                float textWidth = getPaint().measureText(getText().toString());
                float left = (width - textWidth) / 2f;
                getPaint().setShader(new LinearGradient(left, 0, Math.max(left + 1, left + textWidth), 0,
                        new int[]{0xfffb72ac, 0xffffcf62, 0xff65efd6, 0xffa18aff}, null, Shader.TileMode.CLAMP));
            }
        };
        signature.setText("muhammet.c.k");
        signature.setTextColor(Color.WHITE);
        signature.setTextSize(compact ? 18 : 24);
        signature.setTypeface(null, Typeface.BOLD);
        signature.setGravity(Gravity.CENTER);
        addView(signature, new LayoutParams(-1, -2));

        TextView support = label(context,
                "Giriş sorunları için 05302668452 numaralı hattımızdan destek isteyebilirsiniz.",
                compact ? 12 : 14, 0xffb9ccd7);
        support.setPadding(0, dp(4), 0, dp(3));
        addView(support, new LayoutParams(-1, -2));
        TextView slogan = label(context, "Her milimetre hesapta, her kesim planda.",
                compact ? 15 : 21, Color.WHITE);
        slogan.setTypeface(null, Typeface.BOLD);
        slogan.setShadowLayer(dp(7), 0, 0, 0xff31c8f8);
        slogan.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable banner = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xe01b2146, 0xe0153b50, 0xe0392450});
        banner.setCornerRadius(dp(12));
        banner.setStroke(dp(1), 0xff79e3ef);
        slogan.setBackground(banner);
        addView(slogan, new LayoutParams(-1, -2));
        TextView track = label(context, "", 11, 0xffb9ccd7);
        if (BuildConfig.LOCAL_WORKSHOP_MUSIC) {
            track.setText(BuildConfig.WORKSHOP_TRACK_TITLE + " · " + BuildConfig.WORKSHOP_TRACK_ARTIST);
        } else {
            track.setText(Html.fromHtml("<a href=\"https://ccmixter.org/files/Robbero/48909\">This Beat</a>"
                + " · Robbero ft. Donnie Ozone · <a href=\"https://creativecommons.org/licenses/by/3.0/\">CC BY 3.0</a>"
                + " · Bas düzenlemesi"));
            track.setMovementMethod(LinkMovementMethod.getInstance());
        }
        track.setPadding(0, dp(4), 0, 0);
        addView(track, new LayoutParams(-1, -2));
        addView(new InterfaceMotion.BeatStrip(context), new LayoutParams(-1, dp(22)));
    }

    static LinearLayout authorizationNotice(Context context) {
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(VERTICAL);
        footer.setBackgroundColor(0xe8091725);
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(13 * density);
        footer.setPadding(pad, Math.round(3 * density), pad, Math.round(8 * density));
        footer.addView(new InterfaceMotion.BeatStrip(context), new LayoutParams(-1, Math.round(14 * density)));

        TextView notice = new TextView(context);
        notice.setText("Kayıt olduktan sonra 05302668452 numaralı yönetim hattımızla iletişime geçerek uygulamaya giriş yetkisi isteyebilirsiniz. (Ücretli abonelik içerir)");
        notice.setTextColor(0xffeef6fa);
        notice.setTextSize(12);
        notice.setGravity(Gravity.CENTER);
        footer.addView(notice, new LayoutParams(-1, -2));
        return footer;
    }

    private TextView label(Context context, String text, int size, int color) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setGravity(Gravity.CENTER);
        return label;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
