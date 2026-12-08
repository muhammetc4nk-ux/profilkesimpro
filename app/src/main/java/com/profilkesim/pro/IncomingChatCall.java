package com.profilkesim.pro;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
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
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        content.setBackgroundColor(0xff142736);
        TextView title = new TextView(this);
        title.setText("OptiProfil sesli araması");
        title.setTextSize(25);
        title.setTextColor(0xffe9fff7);
        title.setGravity(Gravity.CENTER);
        content.addView(title);
        Button accept = new Button(this);
        accept.setText("Kabul et");
        accept.setAllCaps(false);
        accept.setOnClickListener(view -> acceptCall());
        content.addView(accept, new LinearLayout.LayoutParams(-1, -2));
        Button decline = new Button(this);
        decline.setText("Reddet");
        decline.setAllCaps(false);
        decline.setOnClickListener(view -> {
            ChatNotifications.cancelCallNotice(this, notice);
            ChatNotifications.decline(this, callId, () -> {});
            finish();
        });
        content.addView(decline, new LinearLayout.LayoutParams(-1, -2));
        setContentView(content);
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
