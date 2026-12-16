package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.core.content.ContextCompat;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

final class AndroidUpdates {
    private static final String PACKAGE = "com.profilkesim.pro";
    private static final String RELEASES = "https://github.com/muhammetc4nk-ux/profilkesimpro/releases/";
    private static final String FEED = RELEASES + "latest/download/ProfilX-Android-update.json";
    private static final long MAX_APK_BYTES = 150L * 1024 * 1024;
    private static final String APK_TYPE = "application/vnd.android.package-archive";

    private static final long NO_DOWNLOAD = -1L;
    private static final long CHECK_INTERVAL = TimeUnit.MINUTES.toMillis(5);
    private static final long RETRY_INTERVAL = TimeUnit.MINUTES.toMillis(1);

    private final Activity activity;
    private final DownloadManager downloads;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::checkDownload;
    private final Runnable foregroundCheck = new Runnable() {
        @Override public void run() {
            if (!visible()) return;
            if (downloadId == NO_DOWNLOAD && staged == null) checkForUpdate(false);
            handler.postDelayed(this, RETRY_INTERVAL);
        }
    };
    private final BroadcastReceiver completion = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())
                    && intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, NO_DOWNLOAD) == downloadId) {
                checkDownload();
            }
        }
    };
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean foreground;
    private volatile boolean closed;
    private boolean checking;
    private long lastCheck = -CHECK_INTERVAL;
    private boolean manualCheck;
    private boolean waitingForPermission;
    private long downloadId = NO_DOWNLOAD;
    private boolean verifying;
    private String downloadStatus;
    private int downloadPercent = -1;
    private Release available;
    private File staged;
    private AlertDialog dialog;
    private AlertDialog downloadProgress;
    private UpdateShowcase showcase;

    AndroidUpdates(Activity activity) {
        this.activity = activity;
        downloads = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
        preferences = activity.getSharedPreferences("profilx_updates", Context.MODE_PRIVATE);
        long pending = preferences.getLong("downloadId", NO_DOWNLOAD);
        try {
            if (pending != NO_DOWNLOAD && downloads != null) {
                available = new Release(new JSONObject(preferences.getString("release", "")));
                if (available.versionCode > BuildConfig.VERSION_CODE) downloadId = pending;
                else clearDownload(pending);
            }
        } catch (Exception invalid) {
            clearDownload(pending);
        }
        if (available == null) {
            try {
                Release required = new Release(new JSONObject(preferences.getString("requiredRelease", "")));
                if (required.versionCode > BuildConfig.VERSION_CODE) available = required;
                else preferences.edit().remove("requiredRelease").apply();
            } catch (Exception ignored) {
                preferences.edit().remove("requiredRelease").apply();
            }
        }
        ContextCompat.registerReceiver(activity, completion,
                new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED);
    }

    void resume() {
        foreground = true;
        if (!supported(activity)) return;
        handler.removeCallbacks(foregroundCheck);
        handler.postDelayed(foregroundCheck, RETRY_INTERVAL);
        UpdateNotifications.schedule(activity);
        FeedbackNotifications.requestPermission(activity);
        if (waitingForPermission) {
            waitingForPermission = false;
            if (!canInstall()) {
                showInstallReady();
                return;
            }
        }
        if (staged != null) {
            install();
            return;
        }
        if (downloadId != NO_DOWNLOAD) {
            checkDownload();
            showDownloadProgress();
            return;
        }
        if (!openFromIntent()) {
            showOffer();
            checkForUpdate(false);
        }
    }

    boolean openFromIntent() {
        Intent intent = activity.getIntent();
        if (!supported(activity) || intent == null || !intent.getBooleanExtra(UpdateNotifications.OPEN_UPDATE, false)) return false;
        if (!visible()) return true;
        intent.removeExtra(UpdateNotifications.OPEN_UPDATE);
        if (downloadId != NO_DOWNLOAD || staged != null) return true;
        checkForUpdate(true);
        return true;
    }

    void notificationPermissionGranted() {
        if (supported(activity) && downloadId == NO_DOWNLOAD && staged == null) checkForUpdate(true);
    }

    void checkNow() {
        if (!supported(activity)) {
            Toast.makeText(activity, "Bu APK türü otomatik güncellemeyi desteklemiyor. İmzalı resmî APK'yı kullanın.", Toast.LENGTH_LONG).show();
            return;
        }
        if (staged != null) { install(); return; }
        if (downloadId != NO_DOWNLOAD) { checkDownload(); showDownloadProgress(); return; }
        manualCheck = true;
        Toast.makeText(activity, "Güncellemeler kontrol ediliyor…", Toast.LENGTH_SHORT).show();
        checkForUpdate(true);
    }

    private void checkForUpdate(boolean immediate) {
        long now = SystemClock.elapsedRealtime();
        if (checking || !checkDue(now, lastCheck, immediate)) return;
        checking = true;
        lastCheck = now;
        worker.execute(() -> {
            try {
                Release release = findAvailable(activity);
                activity.runOnUiThread(() -> {
                    checking = false;
                    boolean requested = manualCheck;
                    manualCheck = false;
                    if (closed) return;
                    if (downloadId != NO_DOWNLOAD || staged != null) return;
                    UpdateNotifications.announce(activity, release);
                    available = release;
                    SharedPreferences.Editor requirement = preferences.edit();
                    if (release == null) requirement.remove("requiredRelease");
                    else requirement.putString("requiredRelease", release.manifest);
                    requirement.apply();
                    showOffer();
                    if (requested && release == null && visible())
                        Toast.makeText(activity, "OptiProfil güncel: " + BuildConfig.VERSION_NAME, Toast.LENGTH_LONG).show();
                });
            } catch (Exception failure) {
                activity.runOnUiThread(() -> {
                    checking = false;
                    boolean requested = manualCheck;
                    manualCheck = false;
                    lastCheck = retryCheckTimestamp(SystemClock.elapsedRealtime());
                    if (!closed) {
                        showOffer();
                        if (requested && visible()) Toast.makeText(activity,
                            failure instanceof IncompatibleSignerException
                              ? "Yüklü APK, resmî sürümle farklı imzalanmış. Uygulamayı silmeden önce kayıtlarını yedekle."
                              : "Güncelleme sunucusuna ulaşılamadı. İnternet bağlantınızı kontrol edip tekrar deneyin.",
                            Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    static boolean checkDue(long now, long last, boolean immediate) {
        return immediate || now < last || now - last >= CHECK_INTERVAL;
    }

    static long retryCheckTimestamp(long now) {
        return now - CHECK_INTERVAL + RETRY_INTERVAL;
    }

    static boolean supported(Context context) {
        return PACKAGE.equals(context.getPackageName()) && !BuildConfig.DEBUG;
    }

    static Release findAvailable(Context context) throws Exception {
        PackageInfo installed = context.getPackageManager().getPackageInfo(PACKAGE, signingFlags());
        Release release = fetchRelease();
        if (release.versionCode <= versionCode(installed)) return null;
        if (!release.signer.equals(signerDigest(installed))) throw new IncompatibleSignerException();
        return release;
    }

    void pause() {
        foreground = false;
        handler.removeCallbacks(foregroundCheck);
        handler.removeCallbacks(poll);
        dismissDownloadProgress();
    }

    void close() {
        closed = true;
        handler.removeCallbacks(foregroundCheck);
        handler.removeCallbacks(poll);
        activity.unregisterReceiver(completion);
        worker.shutdownNow();
        dismissDownloadProgress();
        if (dialog != null) dialog.dismiss();
        if (staged != null) staged.delete();
    }

    private boolean visible() {
        return foreground && !closed && !activity.isFinishing();
    }

    private void showOffer() {
        if (!visible() || available == null || (dialog != null && dialog.isShowing())) return;
        dialog = new AlertDialog.Builder(activity)
                .setTitle("ProfilX güncellemesi")
                .setMessage(available.version + " sürümü hazır. Uygulamayı kullanmaya devam etmek için güncelleyin.")
                .setCancelable(false)
                .setPositiveButton("Güncelle", (ignored, button) -> download())
                .show();
    }

    private void download() {
        if (closed || downloadId != NO_DOWNLOAD || available == null) return;
        Release release = available;
        try {
            if (downloads == null) throw new IOException("DownloadManager unavailable");
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(release.apkUrl.toString()))
                    .setTitle("OptiProfil " + release.version + " güncellemesi")
                    .setDescription("İndirme tamamlandığında kuruluma OptiProfil’ten devam edin.")
                    .setMimeType("application/octet-stream")
                    .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS,
                            "ProfilX-" + release.version + "-" + System.currentTimeMillis() + ".download")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            downloadId = downloads.enqueue(request);
            if (!preferences.edit().putLong("downloadId", downloadId).putString("release", release.manifest).commit()) {
                clearDownload(downloadId);
                throw new IOException("Could not remember download");
            }
            UpdateNotifications.cleared(activity);
            updateDownloadStatus("İndirme başlatılıyor…", -1);
            showDownloadProgress();
            checkDownload();
        } catch (Exception failure) {
            showDownloadError(release, false);
        }
    }

    private void checkDownload() {
        handler.removeCallbacks(poll);
        if (closed || downloadId == NO_DOWNLOAD || verifying || staged != null) return;
        final long id = downloadId;
        Release release = available;
        try (Cursor result = downloads.query(new DownloadManager.Query().setFilterById(id))) {
            if (result == null || !result.moveToFirst()) {
                failDownload(id, release, false);
                return;
            }
            int status = result.getInt(result.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            switch (status) {
                case DownloadManager.STATUS_SUCCESSFUL:
                    verifyDownload(id, release);
                    return;
                case DownloadManager.STATUS_FAILED:
                    failDownload(id, release, false);
                    return;
                case DownloadManager.STATUS_PAUSED:
                    updateDownloadStatus("İndirme bağlantı bekliyor…", -1);
                    break;
                default:
                    long bytes = result.getLong(result.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    if (bytes > release.bytes) {
                        failDownload(id, release, true);
                        return;
                    }
                    int percent = (int) Math.max(0, Math.min(99, bytes * 100 / release.bytes));
                    updateDownloadStatus("İndiriliyor… %" + percent, percent);
            }
            if (foreground) handler.postDelayed(poll, 1000);
        } catch (RuntimeException failure) {
            failDownload(id, release, false);
        }
    }

    private void verifyDownload(long id, Release release) {
        verifying = true;
        updateDownloadStatus("Güncelleme dosyası doğrulanıyor…", -1);
        worker.execute(() -> {
            try {
                File apk = stageVerifiedApk(id, release);
                activity.runOnUiThread(() -> {
                    if (closed || downloadId != id) {
                        apk.delete();
                        return;
                    }
                    verifying = false;
                    dismissDownloadProgress();
                    staged = apk;
                    if (visible()) install();
                });
            } catch (Exception failure) {
                activity.runOnUiThread(() -> {
                    if (!closed && downloadId == id) failDownload(id, release, failure instanceof InvalidApkException);
                });
            }
        });
    }

    private void clearDownload(long id) {
        preferences.edit().remove("downloadId").remove("release").apply();
        downloadId = NO_DOWNLOAD;
        if (downloads != null && id != NO_DOWNLOAD) {
            try { downloads.remove(id); } catch (RuntimeException ignored) { }
        }
    }

    private void failDownload(long id, Release release, boolean invalid) {
        clearDownload(id);
        verifying = false;
        dismissDownloadProgress();
        showDownloadError(release, invalid);
    }

    private void showDownloadError(Release release, boolean invalid) {
        if (!visible()) return;
        AlertDialog.Builder error = new AlertDialog.Builder(activity)
                .setTitle(invalid ? "Güncelleme dosyası doğrulanamadı" : "Güncelleme indirilemedi")
                .setMessage(invalid ? "Kuruluma geçmeden önce dosyayı tekrar indirebilirsiniz."
                        : "İndirmeyi tekrar deneyebilir veya APK’yı tarayıcıda açabilirsiniz.")
                .setCancelable(false)
                .setPositiveButton("Güncelle", (window, button) -> download());
        if (!invalid) error.setNeutralButton("Tarayıcıda indir", (window, button) -> openDownloadInBrowser(release));
        dialog = error.show();
    }

    private void openDownloadInBrowser(Release release) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(release.apkUrl.toString())));
        } catch (RuntimeException ignored) {
            Toast.makeText(activity, "İndirme bağlantısı açılamadı.", Toast.LENGTH_LONG).show();
        }
    }

    private void updateDownloadStatus(String status, int percent) {
        downloadStatus = status;
        downloadPercent = percent;
        if (showcase != null) showcase.showStatus(status, percent);
    }

    private void showDownloadProgress() {
        if (!visible() || downloadId == NO_DOWNLOAD || downloadProgress != null) return;
        showcase = new UpdateShowcase(activity, available.version);
        showcase.showStatus(downloadStatus, downloadPercent);

        downloadProgress = new AlertDialog.Builder(activity)
                .setTitle("Güncelleniyor…")
                .setView(showcase)
                .setCancelable(false)
                .show();
    }

    private void dismissDownloadProgress() {
        if (downloadProgress != null) downloadProgress.dismiss();
        downloadProgress = null;
        showcase = null;
    }

    private boolean canInstall() {
        return Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls();
    }

    private void showInstallReady() {
        if (!visible()) return;
        dialog = new AlertDialog.Builder(activity)
                .setTitle("Güncelleme indirildi")
                .setMessage("Kurulumu başlatmak için ProfilX’e uygulama yükleme izni verin.")
                .setCancelable(false)
                .setPositiveButton("Güncelle", (ignored, button) -> install())
                .show();
    }

    private void discardStaged() {
        if (staged != null) staged.delete();
        staged = null;
        if (downloadId != NO_DOWNLOAD) clearDownload(downloadId);
    }

    private void install() {
        if (!visible() || staged == null) return;
        try {
            if (!canInstall()) {
                waitingForPermission = true;
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.fromParts("package", activity.getPackageName(), null)));
                return;
            }
            Uri apk = FileProvider.getUriForFile(activity, activity.getPackageName() + ".photos", staged);
            activity.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(apk, APK_TYPE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            // The installer may read the file after this activity leaves the foreground.
            staged = null;
            clearDownload(downloadId);
        } catch (RuntimeException ignored) {
            waitingForPermission = false;
            discardStaged();
            Toast.makeText(activity, "Android kurulum ekranı açılamadı.", Toast.LENGTH_LONG).show();
            showOffer();
        }
    }

    private File stageVerifiedApk(long id, Release release) throws Exception {
        File folder = new File(activity.getCacheDir(), "updates");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("APK cache");
        File[] previous = folder.listFiles();
        if (previous != null) {
            long cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000;
            for (File old : previous) if (old.lastModified() < cutoff) old.delete();
        }
        File apk = File.createTempFile("profilx-", ".apk", folder);
        boolean verified = false;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            PackageInfo installed = activity.getPackageManager().getPackageInfo(PACKAGE, signingFlags());
            if (release.versionCode <= versionCode(installed) || !release.signer.equals(signerDigest(installed))) {
                throw new InvalidApkException("Update identity");
            }
            long received = 0;
            try (InputStream input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(downloads.openDownloadedFile(id));
                    FileOutputStream output = new FileOutputStream(apk)) {
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    received += count;
                    if (closed) throw new IOException("Download verification cancelled");
                    if (received > release.bytes) throw new InvalidApkException("APK size");
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                }
            }
            if (received != release.bytes) throw new InvalidApkException("Incomplete APK");
            if (!release.hash.equals(hex(digest.digest()))) {
                throw new InvalidApkException("APK checksum");
            }
            PackageInfo downloaded = activity.getPackageManager().getPackageArchiveInfo(apk.getPath(), signingFlags());
            if (downloaded == null || !PACKAGE.equals(downloaded.packageName)
                    || release.versionCode != versionCode(downloaded)
                    || !release.signer.equals(signerDigest(downloaded))) {
                throw new InvalidApkException("APK identity");
            }
            verified = true;
            return apk;
        } finally {
            if (!verified) apk.delete();
        }
    }

    private static Release fetchRelease() throws Exception {
        HttpsURLConnection connection = connect(new URL(FEED), 8000, 12000);
        try (InputStream input = connection.getInputStream(); ByteArrayOutputStream content = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (content.size() + count > 16384) throw new IOException("Manifest size");
                content.write(buffer, 0, count);
            }
            return new Release(new JSONObject(new String(content.toByteArray(), StandardCharsets.UTF_8)));
        } finally {
            connection.disconnect();
        }
    }

    private static HttpsURLConnection connect(URL url, int connectTimeout, int readTimeout) throws IOException {
        for (int hop = 0; hop <= 4; hop++) {
            String host = url.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equals(url.getProtocol()) || (url.getPort() != -1 && url.getPort() != 443)
                    || url.getUserInfo() != null || !(host.equals("github.com")
                    || host.equals("release-assets.githubusercontent.com")
                    || host.equals("objects.githubusercontent.com")
                    || host.equals("github-releases.githubusercontent.com"))) {
                throw new MalformedURLException("Update source");
            }
            HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
            connection.setConnectTimeout(connectTimeout);
            connection.setReadTimeout(readTimeout);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setInstanceFollowRedirects(false);
            boolean keep = false;
            try {
                int status = connection.getResponseCode();
                if (status == 200) {
                    keep = true;
                    return connection;
                }
                if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) {
                    throw new IOException("Update HTTP " + status);
                }
                String location = connection.getHeaderField("Location");
                if (location == null || location.isEmpty()) throw new IOException("Redirect without location");
                url = new URL(url, location);
            } finally {
                if (!keep) connection.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    @SuppressWarnings("deprecation")
    private static int signingFlags() {
        return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static String signerDigest(PackageInfo info) throws Exception {
        Signature[] signatures = Build.VERSION.SDK_INT >= 28
                ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners())
                : info.signatures;
        if (signatures == null || signatures.length != 1) throw new IOException("Unexpected signer");
        return hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()));
    }

    private static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xff;
            result[i * 2] = digits[value >>> 4];
            result[i * 2 + 1] = digits[value & 15];
        }
        return new String(result);
    }

    private static final class IncompatibleSignerException extends IOException {
        IncompatibleSignerException() { super("The installed APK is signed with a different certificate"); }
    }

    private static final class InvalidApkException extends IOException {
        InvalidApkException(String message) {
            super(message);
        }
    }

    static final class Release {
        final String manifest;
        final String version;
        final int versionCode;
        final long bytes;
        final String hash;
        final String signer;
        final URL apkUrl;

        Release(JSONObject manifest) throws Exception {
            this.manifest = manifest.toString();
            version = manifest.getString("versionName");
            versionCode = manifest.getInt("versionCode");
            bytes = manifest.getLong("apkBytes");
            hash = manifest.getString("sha256");
            signer = manifest.getString("signerSha256");
            if (!PACKAGE.equals(manifest.getString("packageName")) || !version.matches("[0-9]{1,5}\\.[0-9]{1,5}\\.[0-9]{1,5}")
                    || versionCode <= 0 || bytes <= 0 || bytes > MAX_APK_BYTES
                    || !hash.matches("[0-9a-f]{64}") || !signer.matches("[0-9a-f]{64}")) {
                throw new IOException("Invalid update metadata");
            }
            apkUrl = new URL(RELEASES + "download/android-" + version + "/ProfilX-Android.apk");
        }
    }
}
