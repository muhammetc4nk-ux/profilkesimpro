package com.profilkesim.pro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.MalformedURLException;
import java.net.SocketException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class AndroidUpdates {
    private static final String PACKAGE = "com.profilkesim.pro";
    private static final String RELEASES = "https://github.com/muhammetc4nk-ux/profilkesimpro/releases/";
    private static final String FEED = RELEASES + "latest/download/ProfilX-Android-update.json";
    private static final long MAX_APK_BYTES = 150L * 1024 * 1024;
    private static final String APK_TYPE = "application/vnd.android.package-archive";

    private final Activity activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean foreground;
    private volatile boolean closed;
    private boolean checked;
    private boolean offered;
    private boolean waitingForPermission;
    private boolean downloading;
    private String downloadStatus;
    private Release available;
    private File staged;
    private AlertDialog dialog;
    private AlertDialog downloadProgress;

    AndroidUpdates(Activity activity) {
        this.activity = activity;
    }

    void resume() {
        foreground = true;
        if (!PACKAGE.equals(activity.getPackageName()) || BuildConfig.DEBUG) return;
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
        if (downloading) {
            showDownloadProgress();
            return;
        }
        showOffer();
        if (checked) return;
        checked = true;
        worker.execute(() -> {
            try {
                Release release = fetchRelease();
                PackageInfo installed = activity.getPackageManager().getPackageInfo(PACKAGE, signingFlags());
                if (release.versionCode <= versionCode(installed)
                        || !release.signer.equals(signerDigest(installed))) return;
                activity.runOnUiThread(() -> {
                    available = release;
                    showOffer();
                });
            } catch (Exception ignored) {
                // An unreachable update feed should never block opening ProfilX.
            }
        });
    }

    void pause() {
        foreground = false;
        dismissDownloadProgress();
    }

    void close() {
        closed = true;
        worker.shutdownNow();
        dismissDownloadProgress();
        if (dialog != null) dialog.dismiss();
        if (staged != null) staged.delete();
    }

    private boolean visible() {
        return foreground && !closed && !activity.isFinishing();
    }

    private void showOffer() {
        if (!visible() || offered || available == null) return;
        offered = true;
        dialog = new AlertDialog.Builder(activity)
                .setTitle("ProfilX güncellemesi")
                .setMessage(available.version + " sürümü hazır. Güncellemeyi indirip kurabilirsiniz.")
                .setNegativeButton("Daha sonra", null)
                .setPositiveButton("Güncelle", (ignored, button) -> download())
                .show();
    }

    private void download() {
        if (closed || downloading) return;
        downloading = true;
        downloadStatus = "İndirme başlatılıyor…";
        showDownloadProgress();
        Release release = available;
        worker.execute(() -> {
            try {
                File apk = fetchApkWithRetry(release);
                activity.runOnUiThread(() -> {
                    if (closed) {
                        apk.delete();
                        return;
                    }
                    finishDownload();
                    staged = apk;
                    if (visible()) install();
                });
            } catch (Exception failure) {
                activity.runOnUiThread(() -> {
                    finishDownload();
                    offered = false;
                    if (!visible()) return;
                    boolean invalid = failure instanceof InvalidApkException;
                    AlertDialog.Builder error = new AlertDialog.Builder(activity)
                            .setTitle(invalid ? "Güncelleme dosyası doğrulanamadı" : "Güncelleme indirilemedi")
                            .setMessage(invalid
                                    ? "Kuruluma geçmeden önce dosyayı tekrar indirebilirsiniz."
                                    : "İndirmeyi tekrar deneyebilir veya APK’yı tarayıcıda açabilirsiniz.")
                            .setNegativeButton("Daha sonra", (window, button) -> offered = true)
                            .setPositiveButton("Tekrar dene", (window, button) -> {
                                offered = true;
                                download();
                            })
                            .setOnCancelListener(window -> offered = true);
                    if (!invalid) {
                        error.setNeutralButton("Tarayıcıda indir", (window, button) -> {
                            offered = true;
                            openDownloadInBrowser(release);
                        });
                    }
                    dialog = error.show();
                });
            }
        });
    }

    private void openDownloadInBrowser(Release release) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(release.apkUrl.toString())));
        } catch (RuntimeException ignored) {
            Toast.makeText(activity, "İndirme bağlantısı açılamadı.", Toast.LENGTH_LONG).show();
        }
    }

    private File fetchApkWithRetry(Release release) throws Exception {
        try {
            return fetchApk(release);
        } catch (InterruptedIOException | SocketException | UnknownHostException | RetryableDownloadException failure) {
            if (closed || Thread.currentThread().isInterrupted()) throw failure;
            postDownloadStatus("İndirme yeniden deneniyor…");
            return fetchApk(release);
        }
    }

    private void postDownloadStatus(String status) {
        activity.runOnUiThread(() -> {
            if (!downloading || closed) return;
            downloadStatus = status;
            if (downloadProgress != null) downloadProgress.setMessage(status);
        });
    }

    private void showDownloadProgress() {
        if (!visible() || downloadProgress != null) return;
        FrameLayout content = new FrameLayout(activity);
        int padding = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);

        ProgressBar spinner = new ProgressBar(activity);
        spinner.setIndeterminate(true);
        spinner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        content.addView(spinner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        downloadProgress = new AlertDialog.Builder(activity)
                .setTitle("Güncelleniyor…")
                .setMessage(downloadStatus)
                .setView(content)
                .setCancelable(false)
                .show();
    }

    private void dismissDownloadProgress() {
        if (downloadProgress == null) return;
        downloadProgress.dismiss();
        downloadProgress = null;
    }

    private void finishDownload() {
        downloading = false;
        dismissDownloadProgress();
    }

    private boolean canInstall() {
        return Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls();
    }

    private void showInstallReady() {
        if (!visible()) return;
        dialog = new AlertDialog.Builder(activity)
                .setTitle("Güncelleme indirildi")
                .setMessage("Kurulumu başlatmak için ProfilX’e uygulama yükleme izni verebilirsiniz.")
                .setNegativeButton("Daha sonra", (ignored, button) -> discardStaged())
                .setPositiveButton("Kuruluma devam et", (ignored, button) -> install())
                .setOnCancelListener(ignored -> discardStaged())
                .show();
    }

    private void discardStaged() {
        if (staged != null) staged.delete();
        staged = null;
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
        } catch (RuntimeException ignored) {
            waitingForPermission = false;
            discardStaged();
            Toast.makeText(activity, "Android kurulum ekranı açılamadı.", Toast.LENGTH_LONG).show();
        }
    }

    private File fetchApk(Release release) throws Exception {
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
            HttpsURLConnection connection = connect(release.apkUrl, 20000, 45000);
            long received = 0;
            int lastProgress = -5;
            try (InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(apk)) {
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    received += count;
                    if (received > release.bytes || closed) throw new IOException("APK download");
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                    int progress = (int) (received * 100 / release.bytes);
                    if (progress >= lastProgress + 5 && progress < 100) {
                        lastProgress = progress;
                        postDownloadStatus("İndiriliyor… %" + progress);
                    }
                }
            } finally {
                connection.disconnect();
            }
            if (received != release.bytes) {
                throw new RetryableDownloadException("Incomplete APK");
            }
            if (!release.hash.equals(hex(digest.digest()))) {
                throw new InvalidApkException("APK checksum");
            }
            postDownloadStatus("Güncelleme dosyası doğrulanıyor…");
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
                if (status == 408 || status == 429 || status >= 500) {
                    throw new RetryableDownloadException("Update HTTP " + status);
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

    private static final class RetryableDownloadException extends IOException {
        RetryableDownloadException(String message) {
            super(message);
        }
    }

    private static final class InvalidApkException extends IOException {
        InvalidApkException(String message) {
            super(message);
        }
    }

    private static final class Release {
        final String version;
        final int versionCode;
        final long bytes;
        final String hash;
        final String signer;
        final URL apkUrl;

        Release(JSONObject manifest) throws Exception {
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
