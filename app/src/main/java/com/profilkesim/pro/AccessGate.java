package com.profilkesim.pro;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.WebResourceRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
    private static final int CHOOSE_CHAT_FILE = 129;
    private static final int SAVE_CHAT_FILE = 130;
    private static final int CHAT_MEDIA_PERMISSION = 131;
    private static final int MAX_CHAT_FILE_BYTES = 5 * 1024 * 1024;
    private static final String[] CHAT_MIME_TYPES = {"application/pdf", "text/plain", "image/jpeg", "image/png",
            "image/webp", "audio/wav", "audio/mpeg", "audio/ogg", "audio/webm", "audio/mp4", "audio/x-m4a"};
    private static final String[] PROFILE_MIME_TYPES = {"image/jpeg", "image/png", "image/webp"};
    private static final String LOGOUT = "/logout?app=android";
    private static final Map<Activity, AccessGate> GATES = new WeakHashMap<>();
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = () -> verify(false);
    private Dialog dialog;
    private BalconyBackdrop loginBackdrop;
    private WebView web;
    private ValueCallback<Uri[]> chatFile;
    private PermissionRequest chatMediaPermission;
    private String chatDownload;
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

    public static void openSettings(Activity activity) {
        AccessGate gate = forActivity(activity);
        if (gate.unlocked) gate.showWeb(CHAT + "&view=settings", true);
    }

    public static void openSupport(Activity activity) {
        forActivity(activity).showWeb("/support?app=android", true);
    }

    public static Runnable chatAction(Activity activity) {
        return () -> {
            AccessGate gate = forActivity(activity);
            if (gate.unlocked) {
                gate.showWeb(CHAT, true);
                ChatNotifications.promptForFullScreen(activity);
            }
        };
    }

    static void chatFromNotice(Activity activity, String peer, String call, String target, boolean answer) {
        AccessGate gate = forActivity(activity);
        if (!gate.unlocked) return;
        String safePeer = peer != null && peer.matches("(group:)?[0-9a-f]{32}") ? peer : "";
        String safeCall = call != null && call.matches("[0-9a-f]{32}") ? call : "";
        String view = "people".equals(target) ? "people" : "";
        if (gate.onChat(gate.web)) {
            gate.web.evaluateJavascript("(function(d){if(window.profilxChatNotice) window.profilxChatNotice(d);"
                    + "else {window.profilxPendingNotice=d;window.dispatchEvent(new CustomEvent('optiprofil-chat-notice',{detail:d}));}})"
                    + "({peer:'" + safePeer + "',call:'" + safeCall + "',target:'" + view + "',answer:" + answer + "});", null);
        } else {
            gate.showWeb(CHAT + "&peer=" + safePeer + "&call=" + safeCall + "&view=" + view + "&answer=" + (answer ? "1" : "0"), true);
        }
    }

    static boolean onActivityResult(Activity activity, int request, int result, Intent data) {
        if (request != CHOOSE_CHAT_FILE && request != SAVE_CHAT_FILE) return false;
        AccessGate gate = GATES.get(activity);
        if (gate == null) return true;
        Uri selected = result == Activity.RESULT_OK && data != null ? data.getData() : null;
        if (selected != null && !"content".equals(selected.getScheme())) selected = null;
        if (request == CHOOSE_CHAT_FILE) {
            gate.finishChatFile(selected == null ? null : new Uri[]{selected});
        } else {
            String download = gate.chatDownload;
            gate.chatDownload = null;
            if (selected != null && download != null && gate.onChat(gate.web)) {
                gate.saveChatFile(download, selected);
            }
        }
        return true;
    }

    static boolean onRequestPermissionsResult(Activity activity, int request, int[] results) {
        if (request != CHAT_MEDIA_PERMISSION) return false;
        AccessGate gate = GATES.get(activity);
        boolean granted = results.length > 0;
        for (int result : results) granted &= result == PackageManager.PERMISSION_GRANTED;
        if (gate != null) gate.finishChatMediaPermission(granted);
        return true;
    }

    private void finishChatFile(Uri[] selected) {
        ValueCallback<Uri[]> callback = chatFile;
        chatFile = null;
        if (callback != null) callback.onReceiveValue(selected);
    }

    private void finishChatMediaPermission(boolean granted) {
        PermissionRequest request = chatMediaPermission;
        chatMediaPermission = null;
        if (request == null) return;
        if (granted && onChat(web)) request.grant(request.getResources());
        else request.deny();
    }

    private boolean onChat(WebView view) {
        if (view == null || view != web || !unlocked) return false;
        String source = view.getUrl();
        return source != null && trusted(source) && "/chat".equals(URI.create(source).getPath());
    }

    private void saveChatFile(String download, Uri destination) {
        String cookies = CookieManager.getInstance().getCookie(download);
        if (cookies == null || cookies.isEmpty()) return;
        new Thread(() -> {
            boolean saved = false;
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(download).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(20000);
                connection.setRequestProperty("Cookie", cookies);
                int status = connection.getResponseCode();
                int length = connection.getContentLength();
                if (status != 200 || length < 1 || length > MAX_CHAT_FILE_BYTES) throw new IOException("Chat attachment unavailable");
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(length);
                try (InputStream stream = connection.getInputStream()) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = stream.read(buffer)) != -1) {
                        if (bytes.size() + count > length) throw new IOException("Chat attachment too large");
                        bytes.write(buffer, 0, count);
                    }
                }
                if (bytes.size() != length) throw new IOException("Incomplete chat attachment");
                try (OutputStream output = activity.getContentResolver().openOutputStream(destination, "w")) {
                    if (output == null) throw new IOException("Destination unavailable");
                    bytes.writeTo(output);
                }
                saved = true;
            } catch (IOException | RuntimeException ignored) {
                saved = false;
            } finally {
                if (connection != null) connection.disconnect();
            }
            boolean done = saved;
            activity.runOnUiThread(() -> {
                if (!activity.isDestroyed()) Toast.makeText(activity, done ? "Sohbet eki kaydedildi."
                        : "Sohbet eki kaydedilemedi.", Toast.LENGTH_LONG).show();
            });
        }, "OptiProfil chat attachment").start();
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
        if (activity instanceof MainActivity && (activeCount >= 0 || status == 401)) {
            ((MainActivity) activity).setActiveCount(activeCount);
        }
        if (status == 204) {
            if (updates != null) {
                for (String cookie : updates) CookieManager.getInstance().setCookie(SESSION, cookie);
                CookieManager.getInstance().flush();
            }
            unlocked = true;
            FeedbackNotifications.bind(activity, account);
            handler.postDelayed(() -> {
                if (!active || !unlocked || activity.isFinishing() || !ChatNotifications.permitted(activity)) return;
                if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    android.content.SharedPreferences prefs = activity.getSharedPreferences("call_startup_permissions", 0);
                    if (!prefs.getBoolean("microphoneAsked", false)) {
                        prefs.edit().putBoolean("microphoneAsked", true).apply();
                        activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, CHAT_MEDIA_PERMISSION);
                        return;
                    }
                }
                ChatNotifications.promptForFullScreen(activity);
            }, 1200);
            lastVerified = android.os.SystemClock.elapsedRealtime();
            if (!accountPage || returnToApp) closeDialog();
            if (activity instanceof MainActivity) {
                MainActivity main = (MainActivity) activity;
                main.setHistoryAccount(account);
                main.refreshWorkspaceBackdrop();
            }
            handler.postDelayed(poll, 30000);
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
        if (onChat(web)) WorkshopMusic.setCallAudioActive(activity, false);
        finishChatFile(null);
        finishChatMediaPermission(false);
        chatDownload = null;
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
        title.setText("OptiProfil hesabı");
        panel.addView(title);

        TextView status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setText("Kayıt ve giriş için OptiProfil yöneticisinin giriş sunucusunu etkinleştirmesi gerekiyor.");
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
        return WorkshopMusic.toggleButton(activity);
    }

    private void showStatus(boolean failed) {
        closeDialog();
        LinearLayout panel = entryPanel();
        panel.addView(new AccessBranding(activity, false));
        TextView status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(19);
        status.setBackgroundColor(0xd90b1724);
        status.setText(failed ? "Giriş sunucusuna ulaşılamadı. İnternet bağlantını kontrol et." : "Hesabınıza giriliyor, lütfen bekleyiniz.");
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
        panel.addView(musicToggle());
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

    private void animateApproval(WebView target, String url) {
        if (target != web || !url.equals(target.getUrl())) return;
        String script = "(()=>{if(!document.querySelector('.approval-pending'))return false;"
                + "document.body.style.setProperty('--bass'," + WorkshopMusic.pulse() + ");return true;})()";
        target.evaluateJavascript(script, result -> {
            if ("true".equals(result)) target.postDelayed(() -> animateApproval(target, url), 80);
        });
    }

    private void showWeb(String path, boolean account) {
        closeDialog();
        accountPage = account;
        LinearLayout panel = panel();
        if (!account) panel.addView(new AccessBranding(activity, true));
        web = new WebView(activity);
        if (!account) web.setBackgroundColor(Color.TRANSPARENT);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(!path.startsWith(CHAT));
        if (path.startsWith(CHAT)) {
            WebView chatView = web;
            web.addJavascriptInterface(new Object() {
                @android.webkit.JavascriptInterface public void setActive(boolean active) {
                    activity.runOnUiThread(() -> {
                        if (onChat(chatView)) WorkshopMusic.setCallAudioActive(activity, active);
                    });
                }
            }, "OptiProfilCallAudio");
        }
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                                       FileChooserParams params) {
                String source = view == web ? view.getUrl() : null;
                boolean registration = source != null && trusted(source)
                        && "/register".equals(URI.create(source).getPath());
                if ((!registration && !onChat(view)) || params.getMode() != FileChooserParams.MODE_OPEN) return false;
                if (chatFile != null) {
                    callback.onReceiveValue(null);
                    return true;
                }
                chatFile = callback;
                String[] accepted = params.getAcceptTypes();
                boolean photo = registration || (accepted.length > 0
                        && java.util.Arrays.stream(accepted).allMatch(type -> type.startsWith("image/")));
                if (photo && android.os.Build.VERSION.SDK_INT >= 33) {
                    try {
                        activity.startActivityForResult(
                                new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), CHOOSE_CHAT_FILE);
                        return true;
                    } catch (ActivityNotFoundException ignored) {
                        // Older or customized Android builds may only provide the document picker.
                    }
                }
                boolean statusMedia = java.util.Arrays.stream(accepted)
                        .flatMap(type -> java.util.Arrays.stream(type.split(",")))
                        .anyMatch(type -> type.trim().startsWith("video/"));
                String[] types = photo ? PROFILE_MIME_TYPES : statusMedia
                        ? new String[]{"image/jpeg", "image/png", "image/webp", "video/mp4", "video/quicktime", "video/webm"}
                        : CHAT_MIME_TYPES;
                Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(photo ? "image/*" : "*/*")
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .putExtra(Intent.EXTRA_MIME_TYPES, types)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    activity.startActivityForResult(picker, CHOOSE_CHAT_FILE);
                } catch (ActivityNotFoundException error) {
                    finishChatFile(null);
                }
                return true;
            }

            @Override public void onPermissionRequest(PermissionRequest request) {
                if (!onChat(web) || !trusted(request.getOrigin().toString())
                        || request.getResources().length == 0 || chatMediaPermission != null) {
                    request.deny();
                    return;
                }
                java.util.ArrayList<String> missing = new java.util.ArrayList<>();
                for (String resource : request.getResources()) {
                    String permission;
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                        permission = Manifest.permission.RECORD_AUDIO;
                    } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                        permission = Manifest.permission.CAMERA;
                    } else {
                        request.deny();
                        return;
                    }
                    if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                        missing.add(permission);
                    }
                }
                chatMediaPermission = request;
                if (missing.isEmpty()) {
                    finishChatMediaPermission(true);
                } else {
                    activity.requestPermissions(missing.toArray(new String[0]), CHAT_MEDIA_PERMISSION);
                }
            }

            @Override public void onPermissionRequestCanceled(PermissionRequest request) {
                if (chatMediaPermission == request) chatMediaPermission = null;
            }
        });
        web.setDownloadListener((url, userAgent, disposition, mime, size) -> {
            if (!onChat(web) || !trusted(url) || chatDownload != null) return;
            URI target = URI.create(url);
            if (!target.getPath().matches("/chat/attachment/[0-9a-f]{32}")
                    || !"download=1".equals(target.getRawQuery())) return;
            String name = URLUtil.guessFileName(url, disposition, mime);
            Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime == null ? "application/octet-stream" : mime)
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name);
            chatDownload = url;
            try {
                activity.startActivityForResult(save, SAVE_CHAT_FILE);
            } catch (ActivityNotFoundException error) {
                chatDownload = null;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !trusted(url);
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (!trusted(url.toString()) && request.isForMainFrame() && request.hasGesture()
                        && (onChat(view) || ("wa.me".equals(url.getHost()) && "/905302668452".equals(url.getPath())))
                        && "https".equals(url.getScheme()) && url.getHost() != null
                        && url.getUserInfo() == null) {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE));
                    } catch (ActivityNotFoundException ignored) { }
                }
                return !trusted(url.toString());
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (view != web || !trusted(url)) return;
                String path = URI.create(url).getPath();
                if ("/login".equals(path) || "/verify".equals(path)) animateApproval(view, url);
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
        if (account) {
            LinearLayout toolbar = new LinearLayout(activity);
            toolbar.setGravity(android.view.Gravity.END);
            toolbar.addView(musicToggle(), new LinearLayout.LayoutParams(-2, -2));
            panel.addView(toolbar);
        }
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
