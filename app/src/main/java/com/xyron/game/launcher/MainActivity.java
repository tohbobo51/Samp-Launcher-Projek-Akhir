package com.xyron.game.launcher;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.xyron.game.R;
import com.xyron.game.config.ServerConfig;
import com.xyron.game.main.SAMP;
import com.xyron.game.updater.AssetQueueDownloader;
import com.xyron.game.updater.UpdateCallback;

import java.util.Locale;

public class MainActivity extends SampActivity implements UpdateCallback {
    private TextView tvServerName;
    private TextView tvServerAddress;
    private TextView tvManifestVersion;
    private TextView tvStatus;
    private TextView tvPercent;
    private TextView tvSpeed;
    private TextView tvBytes;
    private TextView tvFileQueue;
    private ProgressBar progressBar;
    private EditText etNickname;
    private Button btnPlay;
    private Button btnRetry;

    private AssetQueueDownloader updater;
    private boolean assetsReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        bindViews();
        populateServerInfo();
        setPlayLocked(true);
        startAssetCheck();
    }

    private void bindViews() {
        tvServerName = findViewById(R.id.tv_server_name);
        tvServerAddress = findViewById(R.id.tv_server_address);
        tvManifestVersion = findViewById(R.id.tv_manifest_version);
        tvStatus = findViewById(R.id.tv_status);
        tvPercent = findViewById(R.id.tv_percent);
        tvSpeed = findViewById(R.id.tv_speed);
        tvBytes = findViewById(R.id.tv_bytes);
        tvFileQueue = findViewById(R.id.tv_file_queue);
        progressBar = findViewById(R.id.progress_assets);
        etNickname = findViewById(R.id.et_nickname);
        btnPlay = findViewById(R.id.btn_play);
        btnRetry = findViewById(R.id.btn_retry);

        btnPlay.setOnClickListener(v -> launchGame());
        btnRetry.setOnClickListener(v -> startAssetCheck());
    }

    private void populateServerInfo() {
        tvServerName.setText(ServerConfig.SERVER_NAME);
        tvServerAddress.setText(ServerConfig.getFormattedAddress());
        String ver = ServerConfig.getInstalledManifestVersion(this);
        tvManifestVersion.setText(ver.isEmpty() ? "v-" : "v" + ver);
        etNickname.setText(ServerConfig.getSavedNickname(this));
    }

    private void startAssetCheck() {
        assetsReady = false;
        setPlayLocked(true);
        btnRetry.setVisibility(View.GONE);
        progressBar.setProgress(0);
        tvPercent.setText("0%");
        tvSpeed.setText("0 KB/s");
        tvBytes.setText("0 MB / 0 MB");
        tvFileQueue.setText("0/0 file");
        tvStatus.setText("Memeriksa manifest...");

        if (updater != null) {
            updater.shutdown();
        }
        updater = new AssetQueueDownloader(this, this);
        updater.start();
    }

    private void setPlayLocked(boolean locked) {
        btnPlay.setEnabled(!locked);
        btnPlay.setAlpha(locked ? 0.45f : 1.0f);
        btnPlay.setText(locked ? "MENUNGGU ASET..." : "PLAY");
    }

    private void launchGame() {
        if (!assetsReady) {
            Toast.makeText(this, "Aset wajib belum selesai diverifikasi.", Toast.LENGTH_SHORT).show();
            return;
        }
        String nickname = ServerConfig.sanitizeNickname(etNickname.getText().toString());
        if (!ServerConfig.isValidNickname(nickname)) {
            etNickname.setError("Nickname minimal 3 karakter (A-Z, 0-9, _).");
            etNickname.requestFocus();
            return;
        }
        ServerConfig.saveNickname(this, nickname);
        if (!ServerConfig.applyLockedServerToIni(this, nickname)) {
            Toast.makeText(this, "Gagal menyimpan konfigurasi server.", Toast.LENGTH_LONG).show();
            return;
        }

        Intent intent = new Intent(this, SAMP.class);
        intent.putExtra("server_ip", ServerConfig.SERVER_HOST);
        intent.putExtra("server_port", ServerConfig.SERVER_PORT);
        intent.putExtra("nickname", nickname);
        startActivity(intent);
        finish();
    }

    @Override
    public void onLockStateChanged(boolean locked, int pendingCount, long totalBytesToDownload) {
        assetsReady = !locked;
        setPlayLocked(locked);
    }

    @Override
    public void onProgress(
            String statusMessage,
            int globalPercent,
            long downloadedBytes,
            long totalBytes,
            long speedBytesPerSec,
            String currentFileName,
            int completedFiles,
            int totalPendingFiles
    ) {
        tvStatus.setText(statusMessage);
        progressBar.setProgress(globalPercent);
        tvPercent.setText(globalPercent + "%");
        tvSpeed.setText(formatSpeed(speedBytesPerSec));
        tvBytes.setText(formatBytes(downloadedBytes) + " / " + formatBytes(totalBytes));
        tvFileQueue.setText(completedFiles + "/" + totalPendingFiles + " file");
    }

    @Override
    public void onReady(String manifestVersion) {
        assetsReady = true;
        setPlayLocked(false);
        btnRetry.setVisibility(View.GONE);
        tvManifestVersion.setText("v" + manifestVersion);
        progressBar.setProgress(100);
        tvPercent.setText("100%");
        tvStatus.setText("Semua asset siap (100%)");
    }

    @Override
    public void onError(String errorMessage) {
        assetsReady = false;
        setPlayLocked(true);
        btnRetry.setVisibility(View.VISIBLE);
        tvStatus.setText(errorMessage);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private static String formatSpeed(long bytesPerSec) {
        if (bytesPerSec <= 0L) {
            return "0 KB/s";
        }
        return formatBytes(bytesPerSec) + "/s";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (updater != null) {
            updater.shutdown();
            updater = null;
        }
    }
}
