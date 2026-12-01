package com.profilkesim.pro;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

public final class AccessGate {
    private static final String ORIGIN = BuildConfig.ACCESS_ORIGIN;
    private static final String SESSION = ORIGIN + "/session/android";
    private static final String LOGIN = "/login?app=android";
    private static final String REGISTER = "/register?app=android";
    private static final String ACCOUNT = "/account?app=android";
    private static final Map<Activity, AccessGate> GATES = new WeakHashMap<>();
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = () -> verify(false);
    private Dialog dialog;
    private BalconyBackdrop loginBackdrop;
    private WebView web;
    private boolean accountPage;
    private boolean entryVisible;
    private boolean active;
    private boolean unlocked;
    private int generation;

    private AccessGate(Activity activity) {
        this.activity = activity;
        CookieManager.getInstance().setAcceptCookie(true);
    }

    private static AccessGate forActivity(Activity activity) {
        AccessGate gate = GATES.get(activity);
        if (gate == null) {
            gate = new AccessGate(activity);
            GATES.put(activity, gate);
        }
        return gate;
    }

    public static Runnable accountAction(Activity activity) {
        return () -> {
            AccessGate gate = forActivity(activity);
            if (gate.unlocked) gate.showWeb(ACCOUNT, true);
        };
    }

    public static void resume(Activity activity) {
        AccessGate gate = forActivity(activity);
        gate.active = true;
        if (gate.loginBackdrop != null) gate.loginBackdrop.setActive(InterfaceMotion.enabled(activity));
        if (!gate.unlocked && gate.dialog == null && !ORIGIN.isEmpty()) gate.showStatus(false);
        gate.verify(false);
    }

    public static void pause(Activity activity) {
        AccessGate gate = GATES.get(activity);
        if (gate != null) {
            gate.active = false;
            if (gate.loginBackdrop != null) gate.loginBackdrop.setActive(false);
            gate.generation++;
            gate.handler.removeCallbacks(gate.poll);
        }
    }

    static boolean isUnlocked(Activity activity) {
        AccessGate gate = GATES.get(activity);
        return gate != null && gate.unlocked;
    }

    public static void stop(Activity activity) {
        AccessGate gate = GATES.get(activity);
        if (gate != null && gate.unlocked) {
            gate.unlocked = false;
            gate.closeDialog();
        }
    }

    public static void destroy(Activity activity) {
        pause(activity);
        AccessGate gate = GATES.remove(activity);
        if (gate != null) gate.closeDialog();
    }

    private void verify(boolean returnToApp) {
        if (!active) return;
        if (ORIGIN.isEmpty()) {
            if (!entryVisible) showEntry("");
            return;
        }
        handler.removeCallbacks(poll);
        int request = ++generation;
        String cookies = CookieManager.getInstance().getCookie(SESSION);
        NETWORK.execute(() -> {
            int code = -1;
            String account = null;
            List<String> updates = null;
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(SESSION).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(75000);
                connection.setUseCaches(false);
                if (cookies != null) connection.setRequestProperty("Cookie", cookies);
                code = connection.getResponseCode();
                if (code == 204) account = connection.getHeaderField("X-ProfilX-Account");
                for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
                    if ("Set-Cookie".equalsIgnoreCase(entry.getKey())) updates = entry.getValue();
                }
            } catch (Exception ignored) {
                // The app stays locked until the service can confirm access.
            } finally {
                if (connection != null) connection.disconnect();
            }
            final int status = code;
            final List<String> cookieUpdates = updates;
            final String verifiedAccount = account;
            handler.post(() -> checked(request, status, cookieUpdates, verifiedAccount, returnToApp));
        });
    }

    private void checked(int request, int status, List<String> updates, String account, boolean returnToApp) {
        if (!active || request != generation || activity.isFinishing()) return;
        if (status == 204) {
            if (updates != null) {
                for (String cookie : updates) CookieManager.getInstance().setCookie(SESSION, cookie);
                CookieManager.getInstance().flush();
            }
            if (!unlocked && !returnToApp) {
                showEntry(account == null ? "Kayıtlı hesap" : account);
                return;
            }
            unlocked = true;
            if (!accountPage || returnToApp) closeDialog();
            if (activity instanceof MainActivity) ((MainActivity) activity).refreshWorkspaceBackdrop();
            handler.postDelayed(poll, 60000);
        } else if (status == 401) {
            unlocked = false;
            if (accountPage) showEntry("");
            else if (web == null && returnToApp) showWeb(LOGIN, false);
            else if (web == null && !entryVisible) showEntry("");
        } else {
            unlocked = false;
            showStatus(true);
        }
    }

    private void closeDialog() {
        if (loginBackdrop != null) {
            loginBackdrop.setActive(false);
            loginBackdrop = null;
        }
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
        if (web != null) {
            if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
            web.stopLoading();
            web.destroy();
            web = null;
        }
        accountPage = false;
        entryVisible = false;
    }

    private void show(ViewGroup content) {
        dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
        dialog.setCancelable(false);
        dialog.setOnKeyListener((ignored, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) {
                if (accountPage && unlocked) {
                    closeDialog();
                    verify(false);
                } else {
                    activity.finish();
                }
            }
            return true;
        });
        if (accountPage) {
            content.setBackgroundColor(Color.rgb(11, 23, 36));
            dialog.setContentView(content);
        } else {
            if (activity instanceof MainActivity) ((MainActivity) activity).refreshWorkspaceBackdrop();
            FrameLayout scene = new FrameLayout(activity);
            loginBackdrop = new BalconyBackdrop(activity);
            loginBackdrop.setHome(true);
            scene.addView(loginBackdrop, new FrameLayout.LayoutParams(-1, -1));
            scene.addView(content, new FrameLayout.LayoutParams(-1, -1));
            dialog.setContentView(scene);
        }
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        if (loginBackdrop != null) loginBackdrop.setActive(active && InterfaceMotion.enabled(activity));
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.TRANSPARENT);
        return panel;
    }

    private LinearLayout entryPanel() {
        LinearLayout panel = panel();
        int margin = (int) (24 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(margin, margin, margin, margin);
        return panel;
    }

    private void showEntry(String account) {
        closeDialog();
        LinearLayout panel = entryPanel();
        panel.addView(new AccessBranding(activity, false));

        TextView title = new TextView(activity);
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setText("ProfilX hesabı");
        panel.addView(title);

        boolean configured = !ORIGIN.isEmpty();
        boolean remembered = !account.isEmpty();
        if (remembered) {
            TextView details = new TextView(activity);
            details.setTextColor(Color.WHITE);
            details.setTextSize(16);
            details.setText("Gmail adresi\n" + account + "\n\nKayıtlı oturum  ••••••••");
            panel.addView(details);
        } else if (!configured) {
            TextView status = new TextView(activity);
            status.setTextColor(Color.WHITE);
            status.setTextSize(16);
            status.setText("Kayıt ve giriş için ProfilX yöneticisinin giriş sunucusunu etkinleştirmesi gerekiyor.");
            panel.addView(status);
        }

        Button login = new Button(activity);
        login.setText("Giriş Yap");
        login.setEnabled(configured);
        login.setOnClickListener(view -> {
            if (remembered) {
                showStatus(false);
                verify(true);
            } else {
                showWeb(LOGIN, false);
            }
        });
        panel.addView(login);

        if (!remembered) {
            Button register = new Button(activity);
            register.setText("Kayıt Ol");
            register.setEnabled(configured);
            register.setOnClickListener(view -> showWeb(REGISTER, false));
            panel.addView(register);
        }

        Button music = new Button(activity);
        music.setText(WorkshopMusic.enabled(activity) ? "Müziği kapat" : "Müziği aç");
        music.setOnClickListener(view -> {
            boolean enabled = !WorkshopMusic.enabled(activity);
            WorkshopMusic.setEnabled(activity, enabled);
            music.setText(enabled ? "Müziği kapat" : "Müziği aç");
        });
        panel.addView(music);
        panel.addView(AccessBranding.authorizationNotice(activity));

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(panel);
        entryVisible = true;
        show(scroll);
    }

    private void showStatus(boolean failed) {
        closeDialog();
        LinearLayout panel = entryPanel();
        panel.addView(new AccessBranding(activity, false));
        TextView status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(19);
        status.setBackgroundColor(0xd90b1724);
        status.setText(failed ? "Giriş sunucusuna ulaşılamadı. İnternet bağlantını kontrol et." : "ProfilX oturumu kontrol ediliyor…");
        panel.addView(status);
        if (failed) {
            Button retry = new Button(activity);
            retry.setText("Tekrar dene");
            retry.setOnClickListener(view -> {
                showStatus(false);
                verify(false);
            });
            panel.addView(retry);
        }
        show(panel);
    }

    private static boolean trusted(String url) {
        try {
            URI expected = URI.create(ORIGIN);
            URI candidate = URI.create(url);
            return expected.getScheme().equals(candidate.getScheme())
                    && expected.getHost().equalsIgnoreCase(candidate.getHost())
                    && expected.getPort() == candidate.getPort()
                    && candidate.getRawUserInfo() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private void showWeb(String path, boolean account) {
        closeDialog();
        accountPage = account;
        LinearLayout panel = panel();
        if (!account) panel.addView(new AccessBranding(activity, true));
        web = new WebView(activity);
        if (!account) web.setBackgroundColor(Color.TRANSPARENT);
        web.getSettings().setJavaScriptEnabled(false);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !trusted(url);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (view != web || !trusted(url)) return;
                String path = URI.create(url).getPath();
                if ("/mobile/ready".equals(path) || (accountPage && "/login".equals(path))) {
                    CookieManager.getInstance().flush();
                    verify(true);
                }
            }

            @Override public void onReceivedError(WebView view, int code, String description, String url) {
                if (view == web && trusted(url)) {
                    unlocked = false;
                    showStatus(true);
                }
            }
        });
        panel.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        if (!account) panel.addView(AccessBranding.authorizationNotice(activity));
        show(panel);
        web.loadUrl(ORIGIN + path);
    }
}
