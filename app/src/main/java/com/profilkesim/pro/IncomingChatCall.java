package com.profilkesim.pro;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class IncomingChatCall extends Activity {
    private static volatile java.lang.ref.WeakReference<IncomingChatCall> visible;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable expire = this::finish;
    private String callId;
    private int notice;
    private long expires;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        callId = getIntent().getStringExtra(ChatNotifications.CALL);
        notice = getIntent().getIntExtra(ChatNotifications.CALL_NOTICE, 0);
        expires = getIntent().getLongExtra(ChatNotifications.CALL_EXPIRES, 0);
        if (callId == null || !callId.matches("[0-9a-f]{32}") || expires <= System.currentTimeMillis()) {
            finish();
            return;
        }
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        visible = new java.lang.ref.WeakReference<>(this);
        main.postDelayed(expire, Math.max(0L, expires - System.currentTimeMillis()));
        String caller = getIntent().getStringExtra(ChatNotifications.CALLER_NAME);
        String company = getIntent().getStringExtra(ChatNotifications.CALLER_COMPANY);
        String profile = getIntent().getStringExtra(ChatNotifications.CALLER_PROFILE);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        content.setBackgroundColor(0xff12232c);
        TextView brand = label("OptiProfil", 19, 0xffa7eed2);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(brand);
        content.addView(label("Gelen sesli arama", 15, 0xffb9ced5));

        ImageView avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(circle(0xff284a52));
        avatar.setClipToOutline(true);
        avatar.setImageResource(R.drawable.profilx_launcher);
        LinearLayout.LayoutParams portrait = new LinearLayout.LayoutParams(dp(112), dp(112));
        portrait.setMargins(0, dp(30), 0, dp(18));
        content.addView(avatar, portrait);

        TextView identity = label(caller == null || caller.isEmpty() ? "Gelen arama" : caller, 30, Color.WHITE);
        identity.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(identity);
        if (company != null && !company.isEmpty()) {
            content.addView(label(company, 17, 0xffa7eed2));
        }

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams controlRow = new LinearLayout.LayoutParams(-1, -2);
        controlRow.topMargin = dp(32);
        content.addView(controls, controlRow);
        addAction(controls, "Reddet", 0xff832f47, () -> {
            ChatNotifications.cancelCallNotice(this, notice);
            ChatNotifications.decline(this, callId, () -> {});
            finish();
        });
        addAction(controls, "Kabul et", 0xff197b5d, this::acceptCall);
        setContentView(content);

        if (profile != null && profile.matches("[0-9a-f]{32}")) {
            new Thread(() -> {
                android.graphics.Bitmap photo = ChatNotifications.loadCallerAvatar(profile);
                if (photo != null) runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) avatar.setImageBitmap(photo);
                });
            }, "incoming-call-avatar").start();
        }
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private TextView label(String title, int size, int color) {
        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setGravity(Gravity.CENTER);
        return label;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color);
        return shape;
    }

    private void addAction(LinearLayout controls, String title, int color, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(56), 1);
        size.setMargins(dp(6), 0, dp(6), 0);
        controls.addView(button, size);
    }

    private void acceptCall() {
        ChatNotifications.cancelCallNotice(this, notice);
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (Build.VERSION.SDK_INT >= 26 && keyguard.isKeyguardLocked()) {
            keyguard.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { openCall(); }
            });
        } else {
            openCall();
        }
    }

    private void openCall() {
        ChatNotifications.cancelCallNotice(this, notice);
        if (expires > System.currentTimeMillis()) {
            startActivity(ChatNotifications.callAction(this, callId)
                    .putExtra(ChatNotifications.CALL_NOTICE, notice)
                    .putExtra(ChatNotifications.CALL_EXPIRES, expires));
        }
        finish();
    }

    static void dismissFor(String id) {
        java.lang.ref.WeakReference<IncomingChatCall> ref = visible;
        IncomingChatCall screen = ref == null ? null : ref.get();
        if (screen != null && id != null && id.equals(screen.callId)) screen.runOnUiThread(screen::finish);
    }

    @Override protected void onDestroy() {
        main.removeCallbacks(expire);
        java.lang.ref.WeakReference<IncomingChatCall> ref = visible;
        if (ref != null && ref.get() == this) visible = null;
        super.onDestroy();
    }

    public static final class DeclineReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            ChatNotifications.cancelCallNotice(context, intent.getIntExtra(ChatNotifications.CALL_NOTICE, 0));
            if (intent.getLongExtra(ChatNotifications.CALL_EXPIRES, 0) <= System.currentTimeMillis()) return;
            PendingResult result = goAsync();
            ChatNotifications.decline(context.getApplicationContext(), intent.getStringExtra(ChatNotifications.CALL),
                    result::finish);
        }
    }
}
