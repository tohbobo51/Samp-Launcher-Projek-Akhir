package com.xyron.game.updater;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.xyron.game.config.ServerConfig;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sequential queue asset updater berbasis manifest.json:
 * - Deteksi otomatis GPU perangkat (DXT/ETC/PVR) agar hanya download paket texture yang cocok
 * - Mendukung multi-repo & mengikuti redirect 301/302/303/307/308 GitHub Releases sambil mempertahankan Range
 * - Verifikasi SHA-256 tiap file lokal
 * - Antrean berurutan per file satuan (bukan ZIP)
 * - Unduh ke {target_path}.tmp + HTTP Range resume + retry hingga 3x
 * - Rename/replace ke {target_path} hanya setelah hash cocok
 * - Global progress 0-100% dari (completedBytes + currentFileBytes) / totalBytesToDownload
 */
public final class AssetQueueDownloader {
    private static final long PROGRESS_EMIT_INTERVAL_MS = 180L;
    private static final int MAX_REDIRECTS = 6;
    private static final long CRMP_MINFO_SIZE = 41100L;
    private static final String CRMP_MINFO_SHA256 = "b1265e7de91040c13973210ffe0bdf6fc53f584bdecc398aaf474a566ecc5a39";

    private final Context appContext;
    private final UpdateCallback callback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicBoolean running = new AtomicBoolean(false);

    public AssetQueueDownloader(Context context, UpdateCallback callback) {
        this.appContext = context.getApplicationContext();
        this.callback = callback;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        cancelled.set(false);
        executor.execute(this::runUpdatePipeline);
    }

    public void cancel() {
        cancelled.set(true);
    }

    public void shutdown() {
        cancelled.set(true);
        executor.shutdownNow();
    }

    private void runUpdatePipeline() {
        try {
            File rootDir = appContext.getExternalFilesDir(null);
            if (rootDir == null) {
                emitError("Penyimpanan internal aplikasi tidak tersedia.");
                return;
            }
            if (!rootDir.exists() && !rootDir.mkdirs()) {
                emitError("Gagal menyiapkan direktori data game.");
                return;
            }

            emitLock(true, 1, 0L);
            emitProgress("Mendeteksi GPU perangkat...", 0, 0L, 0L, 0L, "", 0, 0);
            GpuTextureDetector.GpuInfo gpuInfo = GpuTextureDetector.detect(appContext);
            emitProgress(
                    "GPU terdeteksi: " + gpuInfo.rendererLabel + " (paket " + gpuInfo.format.toUpperCase(Locale.US) + ")",
                    0, 0L, 0L, 0L, "", 0, 0
            );

            emitProgress("Memeriksa manifest...", 0, 0L, 0L, 0L, "manifest.json", 0, 0);
            String manifestJson = fetchTextWithRetry(ServerConfig.MANIFEST_URL);
            if (cancelled.get()) {
                return;
            }

            ManifestModel manifest = ManifestModel.parse(manifestJson);
            purgeKnownIncompatibleCache(rootDir, manifest);

            // Kumpulkan varian GPU yang tersedia per group file.
            // Contoh: texdb/player/player.pvr.dat tidak punya varian dxt/etc, sehingga tetap
            // didownload untuk semua GPU. Sedangkan gta3.{dxt,etc,pvr}.dat hanya ambil yg cocok.
            Map<String, Set<String>> variantsByKey = new HashMap<>();
            for (ManifestModel.AssetEntry entry : manifest.files) {
                String vKey = entry.variantKey();
                if (!vKey.isEmpty()) {
                    Set<String> formats = variantsByKey.get(vKey);
                    if (formats == null) {
                        formats = new HashSet<>();
                        variantsByKey.put(vKey, formats);
                    }
                    formats.add(entry.gpu.toLowerCase(Locale.US));
                }
            }

            // Filter hanya file umum + varian GPU yang cocok (atau satu-satunya varian tersedia)
            List<ManifestModel.AssetEntry> applicableFiles = new ArrayList<>();
            for (ManifestModel.AssetEntry entry : manifest.files) {
                if (entry.gpu.isEmpty()) {
                    applicableFiles.add(entry);
                    continue;
                }
                Set<String> available = variantsByKey.get(entry.variantKey());
                if (available == null || !available.contains(gpuInfo.format.toLowerCase(Locale.US))) {
                    // Tidak ada varian khusus untuk GPU ini -> tetap unduh supaya game tidak missing texture
                    applicableFiles.add(entry);
                } else if (entry.matchesGpu(gpuInfo.format)) {
                    applicableFiles.add(entry);
                }
            }

            // Tahap scan: hitung totalBytesToDownload hanya dari file yang kurang/hash berbeda
            List<ManifestModel.AssetEntry> pendingFiles = new ArrayList<>();
            long totalBytesToDownload = 0L;
            int totalEntries = applicableFiles.size();
            for (int i = 0; i < totalEntries; i++) {
                if (cancelled.get()) {
                    return;
                }
                ManifestModel.AssetEntry entry = applicableFiles.get(i);
                File targetFile = resolveSafeFile(rootDir, entry.path);
                int scanPercent = totalEntries == 0 ? 0 : (int) (((i + 1) * 100L) / totalEntries);
                emitProgress(
                        "Memeriksa " + entry.name + "...",
                        scanPercent,
                        0L,
                        0L,
                        0L,
                        entry.name,
                        i,
                        totalEntries
                );
                if (!Sha256Util.verifyFile(targetFile, entry)) {
                    pendingFiles.add(entry);
                    totalBytesToDownload += Math.max(0L, entry.size);
                }
            }

            int pendingCount = pendingFiles.size();
            if (pendingCount == 0) {
                ServerConfig.saveInstalledManifestVersion(appContext, manifest.version);
                emitLock(false, 0, 0L);
                emitProgress("Semua asset siap (100%)", 100, 0L, 0L, 0L, "", 0, 0);
                emitReady(manifest.version);
                return;
            }

            // Kunci tombol PLAY selama pendingCount > 0
            emitLock(true, pendingCount, totalBytesToDownload);

            long completedBytes = 0L;
            for (int i = 0; i < pendingCount; i++) {
                if (cancelled.get()) {
                    return;
                }
                ManifestModel.AssetEntry entry = pendingFiles.get(i);
                File targetFile = resolveSafeFile(rootDir, entry.path);
                File tmpFile = new File(targetFile.getAbsolutePath() + ".tmp");
                File parentDir = targetFile.getParentFile();
                if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
                    throw new IOException("Gagal membuat folder untuk " + entry.name);
                }

                long downloadedForEntry = downloadAndVerifyEntry(
                        entry,
                        targetFile,
                        tmpFile,
                        completedBytes,
                        totalBytesToDownload,
                        i,
                        pendingCount
                );
                completedBytes += entry.size > 0L ? entry.size : downloadedForEntry;
                if (totalBytesToDownload < completedBytes) {
                    totalBytesToDownload = completedBytes;
                }
                int percentAfterFile = computeGlobalPercent(completedBytes, 0L, totalBytesToDownload, i + 1, pendingCount);
                emitProgress(
                        "Selesai mendownload " + entry.name,
                        percentAfterFile,
                        completedBytes,
                        totalBytesToDownload,
                        0L,
                        entry.name,
                        i + 1,
                        pendingCount
                );
            }

            ServerConfig.saveInstalledManifestVersion(appContext, manifest.version);
            emitLock(false, 0, 0L);
            emitProgress(
                    "Semua asset siap (100%)",
                    100,
                    totalBytesToDownload,
                    totalBytesToDownload,
                    0L,
                    "",
                    pendingCount,
                    pendingCount
            );
            emitReady(manifest.version);
        } catch (Exception e) {
            if (!cancelled.get()) {
                String msg = e.getMessage();
                emitError(msg == null || msg.trim().isEmpty()
                        ? "Gagal memperbarui aset. Periksa koneksi internet."
                        : msg);
            }
        } finally {
            running.set(false);
        }
    }

    private long downloadAndVerifyEntry(
            ManifestModel.AssetEntry entry,
            File targetFile,
            File tmpFile,
            long completedBytes,
            long totalBytesToDownload,
            int fileIndex,
            int pendingCount
    ) throws IOException {
        IOException lastError = null;
        for (int attempt = 1; attempt <= ServerConfig.MAX_RETRY_ATTEMPTS; attempt++) {
            if (cancelled.get()) {
                throw new IOException("Unduhan dibatalkan.");
            }
            try {
                int startPercent = computeGlobalPercent(completedBytes, tmpFile.exists() ? tmpFile.length() : 0L, totalBytesToDownload, fileIndex, pendingCount);
                emitProgress(
                        "Sedang mendownload " + entry.name + "...",
                        startPercent,
                        completedBytes + (tmpFile.exists() ? Math.min(tmpFile.length(), entry.size > 0 ? entry.size : tmpFile.length()) : 0L),
                        totalBytesToDownload,
                        0L,
                        entry.name,
                        fileIndex,
                        pendingCount
                );
                long actualSize = downloadFileWithResume(
                        entry,
                        tmpFile,
                        completedBytes,
                        totalBytesToDownload,
                        fileIndex,
                        pendingCount
                );
                int verifyPercent = computeGlobalPercent(completedBytes, actualSize, totalBytesToDownload, fileIndex, pendingCount);
                emitProgress(
                        "Memverifikasi " + entry.name + "...",
                        verifyPercent,
                        completedBytes + actualSize,
                        totalBytesToDownload,
                        0L,
                        entry.name,
                        fileIndex,
                        pendingCount
                );
                if (!Sha256Util.verifyFile(tmpFile, entry)) {
                    // Hash tidak cocok -> buang .tmp agar retry mengunduh bersih dari 0
                    deleteQuietly(tmpFile);
                    throw new IOException("Hash SHA-256 tidak cocok untuk " + entry.name);
                }
                replaceFileAtomically(tmpFile, targetFile);
                return actualSize;
            } catch (IOException e) {
                lastError = e;
                if (attempt < ServerConfig.MAX_RETRY_ATTEMPTS && !cancelled.get()) {
                    emitProgress(
                            "Gagal " + entry.name + ", mencoba ulang (" + attempt + "/" + ServerConfig.MAX_RETRY_ATTEMPTS + ")...",
                            computeGlobalPercent(completedBytes, 0L, totalBytesToDownload, fileIndex, pendingCount),
                            completedBytes,
                            totalBytesToDownload,
                            0L,
                            entry.name,
                            fileIndex,
                            pendingCount
                    );
                    sleepQuietly(attempt * 1000L);
                }
            }
        }
        throw new IOException(
                "Gagal mendownload " + entry.name + " setelah " + ServerConfig.MAX_RETRY_ATTEMPTS + " percobaan: "
                        + (lastError != null ? lastError.getMessage() : "unknown error"),
                lastError
        );
    }

    private long downloadFileWithResume(
            ManifestModel.AssetEntry entry,
            File tmpFile,
            long completedBytes,
            long totalBytesToDownload,
            int fileIndex,
            int pendingCount
    ) throws IOException {
        long existingBytes = tmpFile.exists() ? tmpFile.length() : 0L;
        if (entry.size > 0L && existingBytes > entry.size) {
            deleteQuietly(tmpFile);
            existingBytes = 0L;
        }
        if (entry.size > 0L && existingBytes == entry.size && Sha256Util.verifyFile(tmpFile, entry)) {
            return existingBytes;
        }

        boolean requestedRange = existingBytes > 0L;
        HttpURLConnection conn = openWithRedirects(
                entry.url,
                requestedRange ? "bytes=" + existingBytes + "-" : null,
                null
        );
        try {
            int code = conn.getResponseCode();
            if (code == 416 && requestedRange) {
                if (Sha256Util.verifyFile(tmpFile, entry)) {
                    return tmpFile.length();
                }
                deleteQuietly(tmpFile);
                throw new IOException("Range tidak valid, mengunduh ulang " + entry.name);
            }
            boolean append;
            long currentFileBytes;
            if (code == HttpURLConnection.HTTP_PARTIAL && requestedRange) {
                append = true;
                currentFileBytes = existingBytes;
            } else if (code == HttpURLConnection.HTTP_OK) {
                append = false;
                currentFileBytes = 0L;
            } else {
                throw new IOException("HTTP " + code + " saat mengunduh " + entry.name);
            }

            long lastEmitTime = System.currentTimeMillis();
            long bytesSinceLastEmit = 0L;
            byte[] buffer = new byte[ServerConfig.DOWNLOAD_BUFFER_SIZE];
            try (InputStream in = new BufferedInputStream(conn.getInputStream(), ServerConfig.DOWNLOAD_BUFFER_SIZE);
                 OutputStream out = new FileOutputStream(tmpFile, append)) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (cancelled.get()) {
                        throw new IOException("Unduhan dibatalkan.");
                    }
                    out.write(buffer, 0, read);
                    currentFileBytes += read;
                    bytesSinceLastEmit += read;

                    long now = System.currentTimeMillis();
                    long elapsed = now - lastEmitTime;
                    if (elapsed >= PROGRESS_EMIT_INTERVAL_MS) {
                        long speed = (bytesSinceLastEmit * 1000L) / Math.max(1L, elapsed);
                        long globalDownloaded = completedBytes + Math.min(
                                currentFileBytes,
                                entry.size > 0L ? entry.size : currentFileBytes
                        );
                        int pct = computeGlobalPercent(completedBytes, currentFileBytes, totalBytesToDownload, fileIndex, pendingCount);
                        emitProgress(
                                "Sedang mendownload " + entry.name + "...",
                                pct,
                                globalDownloaded,
                                totalBytesToDownload,
                                speed,
                                entry.name,
                                fileIndex,
                                pendingCount
                        );
                        lastEmitTime = now;
                        bytesSinceLastEmit = 0L;
                    }
                }
                out.flush();
            }
            return currentFileBytes;
        } finally {
            conn.disconnect();
        }
    }

    private String fetchTextWithRetry(String urlString) throws IOException {
        IOException lastError = null;
        for (int attempt = 1; attempt <= ServerConfig.MAX_RETRY_ATTEMPTS; attempt++) {
            if (cancelled.get()) {
                throw new IOException("Pemeriksaan dibatalkan.");
            }
            HttpURLConnection conn = null;
            try {
                conn = openWithRedirects(urlString, null, "no-cache");
                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new IOException("HTTP " + code + " saat memuat manifest.json");
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line).append('\n');
                    }
                }
                return sb.toString();
            } catch (IOException e) {
                lastError = e;
                if (attempt < ServerConfig.MAX_RETRY_ATTEMPTS) {
                    emitProgress(
                            "Gagal manifest.json, mencoba ulang (" + attempt + "/" + ServerConfig.MAX_RETRY_ATTEMPTS + ")...",
                            0, 0L, 0L, 0L, "manifest.json", 0, 0
                    );
                    sleepQuietly(attempt * 1000L);
                }
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        throw new IOException("Tidak dapat memuat manifest.json: " + (lastError != null ? lastError.getMessage() : "unknown"), lastError);
    }

    /**
     * Mengikuti redirect HTTP 301/302/303/307/308 secara manual (penting untuk GitHub Releases
     * yang redirect lintas domain ke objects.githubusercontent.com) agar header Range tetap terbawa.
     */
    private HttpURLConnection openWithRedirects(String urlString, String rangeHeader, String cacheControl) throws IOException {
        String currentUrl = urlString;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(ServerConfig.CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(ServerConfig.READ_TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", "SAMPDedicatedLauncher/1.0");
            if (rangeHeader != null && !rangeHeader.isEmpty()) {
                conn.setRequestProperty("Range", rangeHeader);
            }
            if (cacheControl != null && !cacheControl.isEmpty()) {
                conn.setRequestProperty("Cache-Control", cacheControl);
            }
            conn.connect();
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IOException("Redirect tanpa header Location dari " + currentUrl);
                }
                String nextUrl = new URL(new URL(currentUrl), location.trim()).toString();
                if (!nextUrl.startsWith("https://") && !nextUrl.startsWith("http://")) {
                    throw new IOException("Skema URL redirect tidak didukung: " + nextUrl);
                }
                currentUrl = nextUrl;
                continue;
            }
            return conn;
        }
        throw new IOException("Terlalu banyak redirect saat mengakses " + urlString);
    }

    private static File resolveSafeFile(File rootDir, String relativePath) throws IOException {
        String rootCanonical = rootDir.getCanonicalPath();
        File candidate = new File(rootDir, relativePath);
        String candidateCanonical = candidate.getCanonicalPath();
        if (!candidateCanonical.startsWith(rootCanonical + File.separator)) {
            throw new IOException("Path di luar direktori game ditolak: " + relativePath);
        }
        return candidate;
    }

    private static void replaceFileAtomically(File tmpFile, File targetFile) throws IOException {
        if (targetFile.exists() && !targetFile.delete()) {
            throw new IOException("Gagal mengganti file lama: " + targetFile.getName());
        }
        if (tmpFile.renameTo(targetFile)) {
            return;
        }
        // Fallback jika rename lintas mount point / sdcardfs gagal
        try (InputStream in = new BufferedInputStream(new FileInputStream(tmpFile), ServerConfig.DOWNLOAD_BUFFER_SIZE);
             OutputStream out = new FileOutputStream(targetFile, false)) {
            byte[] buf = new byte[ServerConfig.DOWNLOAD_BUFFER_SIZE];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.flush();
        }
        deleteQuietly(tmpFile);
    }

    private static int computeGlobalPercent(
            long completedBytes,
            long currentFileBytes,
            long totalBytesToDownload,
            int fileIndex,
            int pendingCount
    ) {
        if (totalBytesToDownload > 0L) {
            long total = completedBytes + currentFileBytes;
            if (total > totalBytesToDownload) {
                total = totalBytesToDownload;
            }
            return (int) Math.max(0L, Math.min(100L, (total * 100L) / totalBytesToDownload));
        }
        if (pendingCount <= 0) {
            return 100;
        }
        return (int) Math.max(0L, Math.min(100L, (fileIndex * 100L) / pendingCount));
    }

    private static void purgeKnownIncompatibleCache(File rootDir, ManifestModel manifest) throws IOException {
        if (rootDir == null || manifest == null) {
            return;
        }
        boolean manifestHasMinfo = false;
        for (ManifestModel.AssetEntry entry : manifest.files) {
            if (entry.path != null && "models/minfo.bin".equalsIgnoreCase(entry.path.replace('\\', '/'))) {
                manifestHasMinfo = true;
                break;
            }
        }
        if (manifestHasMinfo) {
            return;
        }
        for (String rel : new String[] { "models/MINFO.BIN", "MODELS/MINFO.BIN", "models/minfo.bin" }) {
            File candidate = resolveSafeFile(rootDir, rel);
            if (candidate.exists() && candidate.isFile() && candidate.length() == CRMP_MINFO_SIZE) {
                try {
                    if (CRMP_MINFO_SHA256.equalsIgnoreCase(Sha256Util.sha256(candidate))) {
                        deleteQuietly(candidate);
                    }
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void emitLock(boolean locked, int pendingCount, long totalBytes) {
        mainHandler.post(() -> callback.onLockStateChanged(locked, pendingCount, totalBytes));
    }

    private void emitProgress(
            String msg,
            int pct,
            long downloaded,
            long total,
            long speed,
            String currentFile,
            int doneFiles,
            int totalPending
    ) {
        mainHandler.post(() -> callback.onProgress(msg, pct, downloaded, total, speed, currentFile, doneFiles, totalPending));
    }

    private void emitReady(String version) {
        mainHandler.post(() -> callback.onReady(version));
    }

    private void emitError(String message) {
        mainHandler.post(() -> callback.onError(message));
    }
}
