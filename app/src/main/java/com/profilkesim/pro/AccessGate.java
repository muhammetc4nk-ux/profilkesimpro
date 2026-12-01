package com.profilkesim.pro;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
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
    private static final String SETTINGS = "profilx_access";
    private static final String SAVED_ORIGIN = "server_origin";
    private static final String SESSION = "/session/android";
    private static final String LOGIN = "/login?app=android";
    private static final String REGISTER = "/register?app=android";
    private static final String ACCOUNT = "/account?app=android";
    private static final Map<Activity, AccessGate> GATES = new WeakHashMap<>();
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = () -> verify(false);
    private String origin;
    private String entryPage = LOGIN;
    private Dialog dialog;
    private WebView web;
    private boolean accountPage;
    private boolean active;
    private boolean unlocked;
    private int generation;

    private AccessGate(Activity activity) {
        this.activity = activity;
        origin = BuildConfig.ACCESS_ORIGIN.isEmpty()
                ? activity.getSharedPreferences(SETTINGS, Activity.MODE_PRIVATE).getString(SAVED_ORIGIN, "")
                : BuildConfig.ACCESS_ORIGIN;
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
        if (!gate.unlocked && gate.dialog == null && !gate.origin.isEmpty()) gate.showStatus(false);
        gate.verify(false);
    }

    public static void pause(Activity activity) {
        AccessGate gate = GATES.get(activity);
        if (gate != null) {
            gate.active = false;
            gate.generation++;
            gate.handler.removeCallbacks(gate.poll);
        }
    }

    public static void destroy(Activity activity) {
        pause(activity);
        AccessGate gate = GATES.remove(activity);
        if (gate != null) gate.closeDialog();
    }

    private void verify(boolean returnToApp) {
        if (!active) return;
        handler.removeCallbacks(poll);
        if (origin.isEmpty()) {
            if (dialog == null) showSetup("");
            return;
        }
        String sessionUrl = origin + SESSION;
        int request = ++generation;
        String cookies = CookieManager.getInstance().getCookie(sessionUrl);
        NETWORK.execute(() -> {
            int code = -1;
            List<String> updates = null;
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(sessionUrl).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(6000);
                connection.setUseCaches(false);
                if (cookies != null) connection.setRequestProperty("Cookie", cookies);
                code = connection.getResponseCode();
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
            handler.post(() -> checked(request, sessionUrl, status, cookieUpdates, returnToApp));
        });
    }

    private void checked(int request, String sessionUrl, int status, List<String> updates, boolean returnToApp) {
        if (!active || request != generation || activity.isFinishing()) return;
        if ((status == 204 || status == 401) && BuildConfig.ACCESS_ORIGIN.isEmpty()) {
            activity.getSharedPreferences(SETTINGS, Activity.MODE_PRIVATE).edit()
                    .putString(SAVED_ORIGIN, origin).apply();
        }
        if (status == 204) {
            if (updates != null) {
                for (String cookie : updates) CookieManager.getInstance().setCookie(sessionUrl, cookie);
                CookieManager.getInstance().flush();
            }
            unlocked = true;
            if (!accountPage || returnToApp) closeDialog();
            handler.postDelayed(poll, 60000);
        } else if (status == 401) {
            unlocked = false;
            if (web == null || accountPage) {
                showWeb(entryPage, false);
                entryPage = LOGIN;
            }
        } else {
            unlocked = false;
            showStatus(true);
        }
    }

    private void closeDialog() {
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
        dialog.setContentView(content);
        dialog.show();
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(11, 23, 36));
        return panel;
    }

    private void showStatus(boolean failed) {
        closeDialog();
        LinearLayout panel = panel();
        int margin = (int) (24 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(margin, margin, margin, margin);
        TextView status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(19);
        status.setText(failed
                ? "ProfilX giriş sunucusu yanıt vermedi. İnternet bağlantını ve sunucu adresini kontrol et."
                : "ProfilX oturumu kontrol ediliyor…");
        panel.addView(status);
        if (failed) {
            Button retry = new Button(activity);
            retry.setText("Tekrar dene");
            retry.setOnClickListener(view -> {
                showStatus(false);
                verify(false);
            });
            panel.addView(retry);
            if (BuildConfig.ACCESS_ORIGIN.isEmpty()) {
                Button changeServer = new Button(activity);
                changeServer.setText("Sunucu adresini değiştir");
                changeServer.setOnClickListener(view -> {
                    generation++;
                    handler.removeCallbacks(poll);
                    String previousOrigin = origin;
                    origin = "";
                    showSetup(previousOrigin);
                });
                panel.addView(changeServer);
            }
        }
        show(panel);
    }

    private void showSetup(String previousOrigin) {
        closeDialog();
        LinearLayout panel = panel();
        int margin = (int) (24 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(margin, margin, margin, margin);

        TextView title = new TextView(activity);
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setText("ProfilX hesabı");
        panel.addView(title);

        TextView instructions = new TextView(activity);
        instructions.setTextColor(Color.WHITE);
        instructions.setTextSize(16);
        instructions.setText("Yöneticinin verdiği HTTPS giriş adresini gir. Bu adres bir kez kaydedilir.");
        panel.addView(instructions);

        EditText address = new EditText(activity);
        address.setSingleLine();
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setHint("HTTPS giriş sunucusu adresi");
        address.setText(previousOrigin);
        panel.addView(address);

        Button register = new Button(activity);
        register.setText("Kayıt Ol");
        register.setOnClickListener(view -> connect(address, REGISTER));
        panel.addView(register);

        Button login = new Button(activity);
        login.setText("Giriş Yap");
        login.setOnClickListener(view -> connect(address, LOGIN));
        panel.addView(login);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(panel);
        show(scroll);
    }

    private void connect(EditText address, String page) {
        String value = address.getText().toString().trim();
        if (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        try {
            URI uri = URI.create(value);
            if ("https".equals(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getRawPath().isEmpty()
                    && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && !uri.getRawAuthority().endsWith(":") && uri.getPort() != 0 && uri.getPort() <= 65535) {
                origin = value;
                entryPage = page;
                showStatus(false);
                verify(false);
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // Show the same input error for malformed addresses.
        }
        address.setError("Yöneticinin verdiği HTTPS adresini, sayfa yolu eklemeden gir.");
    }

    private boolean trusted(String url) {
        try {
            URI expected = URI.create(origin);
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
        web = new WebView(activity);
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
        show(panel);
        web.loadUrl(origin + path);
    }
}
