package com.profilkesim.pro;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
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
    private static final String ACCOUNT = "/account?app=android";
    private static final String LOGOUT = "/logout?app=android";
    private static final Map<Activity, AccessGate> GATES = new WeakHashMap<>();
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final long CHECK_INTERVAL_MS = 15_000;
    private final Runnable poll = () -> verify(false);
    private final Runnable expired = this::checkDeadline;
    private Dialog dialog;
    private BalconyBackdrop loginBackdrop;
    private WebView web;
    private static final String SIGNING_IN = "Giriş yapılıyor, lütfen bekleyiniz";
    private static final String LOGIN_FEEDBACK = "(function(){"
            + "const field=document.querySelector('form[action=\"/login\"] input[type=password]');const f=field&&field.form;"
            + "if(!f||f.dataset.waitInstalled)return;f.dataset.waitInstalled='1';"
            + "const reset=()=>{f.removeAttribute('aria-busy');const wait=document.getElementById('profilx-login-wait');if(wait)wait.remove()};"
            + "addEventListener('pageshow',reset);"
            + "f.addEventListener('submit',e=>{if(f.hasAttribute('aria-busy')){e.preventDefault();return;}"
            + "f.setAttribute('aria-busy','true');const p=document.createElement('div');"
            + "p.id='profilx-login-wait';p.setAttribute('role','status');"
            + "p.style.cssText='display:flex;align-items:center;gap:12px;margin-top:12px;color:#eff8fc';"
            + "const ring=document.createElement('span');ring.setAttribute('aria-hidden','true');"
            + "ring.style.cssText='width:24px;height:24px;flex:0 0 24px;border:3px solid #34515e;border-top-color:#7be6d4;border-radius:50%';"
            + "if(ring.animate&&!matchMedia('(prefers-reduced-motion: reduce)').matches&&!document.documentElement.dataset.staticMotion)"
            + "ring.animate([{transform:'rotate(0deg)'},{transform:'rotate(360deg)'}],{duration:800,iterations:Infinity});"
            + "p.append(ring,document.createTextNode('" + SIGNING_IN + "'));f.append(p);});})();";
    private boolean accountPage;
    private boolean entryVisible;
    private boolean failedStatus;
    private boolean active;
    private boolean unlocked;
    private String account = "";
    private long lastVerified;
    private long accessDeadline = Long.MAX_VALUE;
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

    public static Runnable logoutAction(Activity activity) {
        return () -> {
            AccessGate gate = forActivity(activity);
            if (gate.unlocked) gate.showWeb(LOGOUT, true);
        };
    }

    public static void resume(Activity activity) {
        AccessGate gate = forActivity(activity);
        gate.active = true;
        gate.checkDeadline();
        if (gate.loginBackdrop != null) gate.loginBackdrop.setActive(InterfaceMotion.ambient(activity));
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
            gate.handler.removeCallbacks(gate.expired);
        }
    }

    static boolean isUnlocked(Activity activity) {
        AccessGate gate = GATES.get(activity);
        return gate != null && gate.unlocked;
    }

    static String accountEmail(Activity activity) {
        AccessGate gate = GATES.get(activity);
        return gate != null && gate.unlocked ? gate.account : "";
    }

    public static void destroy(Activity activity) {
        pause(activity);
        AccessGate gate = GATES.remove(activity);
        if (gate != null) gate.closeDialog();
    }

    private void verify(boolean returnToApp) {
        if (!active) return;
        if (ORIGIN.isEmpty()) {
            if (!entryVisible) showUnconfigured();
            return;
        }
        handler.removeCallbacks(poll);
        int request = ++generation;
        int timeout = unlocked ? 8000 : 75000;
        String cookies = CookieManager.getInstance().getCookie(SESSION);
        NETWORK.execute(() -> {
            long checkedAt = android.os.SystemClock.elapsedRealtime();
            long remaining = -1;
            int code = -1;
            String email = "";
            List<String> updates = null;
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(SESSION).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(timeout);
                connection.setUseCaches(false);
                if (cookies != null) connection.setRequestProperty("Cookie", cookies);
                code = connection.getResponseCode();
                String verified = connection.getHeaderField("X-ProfilX-Account");
                if (verified != null && verified.length() <= 254) email = verified;
                String limit = connection.getHeaderField("X-ProfilX-Access-Seconds");
                if (limit != null) {
                    try { remaining = Math.min(Long.parseLong(limit), 90L * 24 * 3600); }
                    catch (NumberFormatException ignored) { }
                }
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
            final long deadline = remaining < 0 ? Long.MAX_VALUE : checkedAt + remaining * 1000;
            final String verifiedAccount = email;
            handler.post(() -> checked(request, status, cookieUpdates, returnToApp, deadline, verifiedAccount));
        });
    }

    private void checkDeadline() {
        handler.removeCallbacks(expired);
        if (!unlocked || accessDeadline == Long.MAX_VALUE) return;
        long delay = accessDeadline - android.os.SystemClock.elapsedRealtime();
        if (delay > 0) {
            handler.postDelayed(expired, delay);
            return;
        }
        unlocked = false;
        if (active && !activity.isFinishing()) {
            showWeb(LOGIN, false);
        }
    }

    private void checked(int request, int status, List<String> updates, boolean returnToApp, long deadline, String verifiedAccount) {
        if (!active || request != generation || activity.isFinishing()) return;
        if (status == 204 && deadline > android.os.SystemClock.elapsedRealtime()) {
            if (updates != null) {
                for (String cookie : updates) CookieManager.getInstance().setCookie(SESSION, cookie);
                CookieManager.getInstance().flush();
            }
            account = verifiedAccount;
            unlocked = true;
            accessDeadline = deadline;
            checkDeadline();
            lastVerified = android.os.SystemClock.elapsedRealtime();
            if (!accountPage || returnToApp) closeDialog();
            if (activity instanceof MainActivity) ((MainActivity) activity).refreshWorkspaceBackdrop();
            handler.postDelayed(poll, CHECK_INTERVAL_MS);
        } else if (status == 401 || status == 204) {
            unlocked = false;
            handler.removeCallbacks(expired);
            if (accountPage || web == null) showWeb(LOGIN, false);
        } else if (unlocked && android.os.SystemClock.elapsedRealtime() - lastVerified < 120000) {
            handler.postDelayed(poll, 12000);
        } else {
            unlocked = false;
            if (!failedStatus || dialog == null || !dialog.isShowing()) showStatus(true);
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
        failedStatus = false;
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
            loginBackdrop.setScene(BalconyBackdrop.Scene.LOGIN);
            scene.addView(loginBackdrop, new FrameLayout.LayoutParams(-1, -1));
            scene.addView(content, new FrameLayout.LayoutParams(-1, -1));
            scene.addView(new LoginLights(activity), new FrameLayout.LayoutParams(-1, -1));
            dialog.setContentView(scene);
        }
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        if (loginBackdrop != null) loginBackdrop.setActive(active && InterfaceMotion.ambient(activity));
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

    private void showUnconfigured() {
        closeDialog();
        LinearLayout panel = entryPanel();
        panel.addView(new AccessBranding(activity, false));

        TextView title = new TextView(activity);
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setText("ProfilX hesabı");
        panel.addView(title);

        TextView status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setText("Kayıt ve giriş için ProfilX yöneticisinin giriş sunucusunu etkinleştirmesi gerekiyor.");
        panel.addView(status);

        panel.addView(musicToggle());
        panel.addView(AccessBranding.authorizationNotice(activity));

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(panel);
        entryVisible = true;
        show(scroll);
    }

    private Button musicToggle() {
        Button music = new Button(activity);
        WorkshopActions.style(activity, music, WorkshopActions.Tone.PRIMARY);
        InterfaceMotion.buttonFeedback(music);
        music.setText(WorkshopMusic.enabled(activity) ? "Müziği kapat" : "Müziği aç");
        music.setOnClickListener(view -> {
            boolean enabled = !WorkshopMusic.enabled(activity);
            WorkshopMusic.setEnabled(activity, enabled);
            music.setText(enabled ? "Müziği kapat" : "Müziği aç");
        });
        return music;
    }

    private void showStatus(boolean failed) {
        closeDialog();
        failedStatus = failed;
        LinearLayout panel = entryPanel();
        panel.addView(new AccessBranding(activity, false));
        TextView status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(19);
        status.setBackgroundColor(0xd90b1724);
        status.setText(failed ? "Giriş sunucusuna ulaşılamadı. İnternet bağlantını kontrol et." : SIGNING_IN);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout feedback = new LinearLayout(activity);
        feedback.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int spacing = ProfilXVisuals.dp(activity, 12);
        feedback.setPadding(spacing,spacing,spacing,spacing);
        if (!failed && InterfaceMotion.enabled(activity)) {
            android.widget.ProgressBar indicator = new android.widget.ProgressBar(activity);
            int size = ProfilXVisuals.dp(activity,32);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size,size);
            params.setMarginEnd(spacing);
            indicator.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ProfilXVisuals.ACCENT));
            indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            feedback.addView(indicator,params);
        }
        feedback.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        panel.addView(feedback);
        if (failed) {
            Button retry = new Button(activity);
            retry.setText("Tekrar dene");
            retry.setOnClickListener(view -> {
                showStatus(false);
                verify(false);
            });
            panel.addView(retry);
            if (activity instanceof MainActivity) {
                Button survey = new Button(activity);
                survey.setAllCaps(false);
                survey.setText("Çevrimdışı keşif kaydet");
                survey.setOnClickListener(view -> ((MainActivity) activity).production().offlineCapture());
                panel.addView(survey);
            }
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
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !trusted(url);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (view != web || !trusted(url)) return;
                String path = URI.create(url).getPath();
                if ("/mobile/ready".equals(path)) {
                    CookieManager.getInstance().flush();
                    showStatus(false);
                    verify(true);
                } else if ("/login".equals(path) || "/".equals(path)) {
                    if (accountPage && "/login".equals(path)) {
                        CookieManager.getInstance().flush();
                        verify(true);
                    }
                    String reduce = InterfaceMotion.enabled(activity) ? "" :
                            "document.documentElement.dataset.staticMotion='1';";
                    view.evaluateJavascript(reduce + LOGIN_FEEDBACK, null);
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
        if (!account) {
            LinearLayout footer = panel();
            footer.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            footer.setBackgroundColor(0xe8091725);
            footer.addView(musicToggle(), new LinearLayout.LayoutParams(-2, -2));
            footer.addView(AccessBranding.authorizationNotice(activity));
            panel.addView(footer);
        }
        show(panel);
        web.loadUrl(ORIGIN + path);
    }
}
