package com.profilkesim.pro;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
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
    private static final String CHAT = "/chat?app=android";
    private static final int CHOOSE_CHAT_PHOTO = 129;
    private static final String LOGOUT = "/logout?app=android";
    private static final Map<Activity, AccessGate> GATES = new WeakHashMap<>();
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = () -> verify(false);
    private Dialog dialog;
    private BalconyBackdrop loginBackdrop;
    private WebView web;
    private ValueCallback<Uri[]> chatPhoto;
    private boolean accountPage;
    private Dialog openingDialog;
    private Runnable openingResult;
    private boolean entryVisible;
    private boolean active;
    private boolean unlocked;
    private long lastVerified;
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

    public static Runnable chatAction(Activity activity) {
        return () -> {
            AccessGate gate = forActivity(activity);
            if (gate.unlocked) gate.showWeb(CHAT, true);
        };
    }

    static boolean onActivityResult(Activity activity, int request, int result, Intent data) {
        if (request != CHOOSE_CHAT_PHOTO) return false;
        AccessGate gate = GATES.get(activity);
        Uri selected = result == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (gate != null) gate.finishChatPhoto(selected != null && "content".equals(selected.getScheme())
                ? new Uri[]{selected} : null);
        return true;
    }

    private void finishChatPhoto(Uri[] selected) {
        ValueCallback<Uri[]> callback = chatPhoto;
        chatPhoto = null;
        if (callback != null) callback.onReceiveValue(selected);
    }

    public static Runnable logoutAction(Activity activity) {
        return () -> {
            AccessGate gate = forActivity(activity);
            if (gate.unlocked) gate.showWeb(LOGOUT, true);
        };
    }

    public static void resume(Activity activity, boolean showIntro) {
        AccessGate gate = forActivity(activity);
        gate.active = true;
        if (gate.loginBackdrop != null) gate.loginBackdrop.setActive(InterfaceMotion.enabled(activity));
        if (ORIGIN.isEmpty() && !gate.entryVisible) gate.showUnconfigured();
        else if (!gate.unlocked && gate.dialog == null) gate.showStatus(false);
        if (showIntro) gate.showOpeningIntro();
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

    public static void stop(Activity activity) {
        AccessGate gate = GATES.get(activity);
        if (gate == null) return;
        gate.openingResult = null;
        gate.closeOpeningIntro();
    }

    private void showOpeningIntro() {
        if (!InterfaceMotion.enabled(activity)
                || (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) return;
        openingDialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar);
        openingDialog.setContentView(new BalconyLoginIntro(activity, this::closeOpeningIntro));
        openingDialog.setOnDismissListener(ignored -> closeOpeningIntro());
        openingDialog.show();
        openingDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        openingDialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        openingDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void closeOpeningIntro() {
        if (openingDialog == null) return;
        Dialog intro = openingDialog;
        openingDialog = null;
        intro.setOnDismissListener(null);
        intro.dismiss();
        Runnable result = openingResult;
        openingResult = null;
        if (result != null) result.run();
    }

    static boolean isUnlocked(Activity activity) {
        AccessGate gate = GATES.get(activity);
        return gate != null && gate.unlocked;
    }

    public static void destroy(Activity activity) {
        pause(activity);
        stop(activity);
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
        String cookies = CookieManager.getInstance().getCookie(SESSION);
        NETWORK.execute(() -> {
            int code = -1, count = -1;
            String email = null;
            List<String> updates = null;
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(SESSION).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(75000);
                connection.setUseCaches(false);
                if (cookies != null) connection.setRequestProperty("Cookie", cookies);
                connection.setRequestProperty("X-ProfilX-Presence", "1");
                code = connection.getResponseCode();
                email = connection.getHeaderField("X-ProfilX-Account");
                String countHeader = connection.getHeaderField("X-ProfilX-Active-Count");
                if (countHeader != null) {
                    try { count = Integer.parseInt(countHeader); } catch (NumberFormatException ignored) {}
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
            int activeCount = count;
            String account = email;
            handler.post(() -> checked(request, status, cookieUpdates, returnToApp, activeCount, account));
        });
    }

    private void checked(int request, int status, List<String> updates, boolean returnToApp, int activeCount, String account) {
        if (!active || request != generation || activity.isFinishing()) return;
        if (openingDialog != null) {
            openingResult = () -> checked(request, status, updates, returnToApp, activeCount, account);
            return;
        }
        if (activity instanceof MainActivity) ((MainActivity) activity).setActiveCount(activeCount);
        if (status == 204) {
            if (updates != null) {
                for (String cookie : updates) CookieManager.getInstance().setCookie(SESSION, cookie);
                CookieManager.getInstance().flush();
            }
            unlocked = true;
            FeedbackNotifications.bind(activity, account);
            lastVerified = android.os.SystemClock.elapsedRealtime();
            if (!accountPage || returnToApp) closeDialog();
            if (activity instanceof MainActivity) {
                MainActivity main = (MainActivity) activity;
                main.setHistoryAccount(account);
                main.refreshWorkspaceBackdrop();
            }
            handler.postDelayed(poll, 60000);
        } else if (status == 401) {
            unlocked = false;
            FeedbackNotifications.bind(activity, null);
            if (activity instanceof MainActivity) ((MainActivity) activity).setHistoryAccount(null);
            if (accountPage || web == null) showWeb(LOGIN, false);
        } else if (unlocked && android.os.SystemClock.elapsedRealtime() - lastVerified < 120000) {
            handler.postDelayed(poll, 12000);
        } else {
            unlocked = false;
            if (activity instanceof MainActivity) ((MainActivity) activity).setHistoryAccount(null);
            showStatus(true);
        }
    }

    private void closeDialog() {
        finishChatPhoto(null);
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
            scene.addView(new LoginLights(activity), new FrameLayout.LayoutParams(-1, -1));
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
        music.setAllCaps(false);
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
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        if (account) web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                                       FileChooserParams params) {
                String url = view.getUrl();
                if (view != web || !unlocked || url == null || !trusted(url)
                        || !"/chat".equals(URI.create(url).getPath())
                        || params.getMode() != FileChooserParams.MODE_OPEN) return false;
                if (chatPhoto != null) {
                    callback.onReceiveValue(null);
                    return true;
                }
                chatPhoto = callback;
                Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/png", "image/webp"})
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    activity.startActivityForResult(picker, CHOOSE_CHAT_PHOTO);
                } catch (ActivityNotFoundException error) {
                    finishChatPhoto(null);
                }
                return true;
            }
        });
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
                    if (activity instanceof MainActivity) ((MainActivity) activity).setHistoryAccount(null);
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
