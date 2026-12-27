package com.xyron.game.launcher;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import com.xyron.game.R;
import com.xyron.game.config.ServerConfig;
import com.xyron.game.main.SAMP;
import com.xyron.game.updater.AssetQueueDownloader;
import com.xyron.game.updater.UpdateCallback;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends SampActivity implements UpdateCallback {
    private static final int REQ_PICK_IMAGE = 1001;
    private static final int REQ_PICK_VIDEO = 1002;
    private static final int REQ_PICK_ANY_BG = 1003;

    private ImageView bgImage;
    private VideoView bgVideo;

    private TextView tvServerName;
    private TextView tvServerAddress;
    private TextView tvManifestVersion;

    private View panelLoading;
    private View panelMenu;
    private TextView stepVerify;
    private TextView stepDownload;
    private TextView stepReady;

    private TextView tvStatus;
    private TextView tvPercent;
    private TextView tvSpeed;
    private TextView tvBytes;
    private TextView tvFileQueue;
    private ProgressBar progressBar;
    private Button btnRetry;

    private TextView tvQuickSummary;
    private TextView tvBgInfo;
    private EditText etNickname;
    private Button btnPlay;

    private AssetQueueDownloader updater;
    private boolean assetsReady = false;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        bindViews();
        populateServerInfo();
        applySavedBackground();
        refreshQuickSummary();
        showLoadingPhase();
        startAssetCheck();
    }

    private void bindViews() {
        bgImage = findViewById(R.id.bg_image);
        bgVideo = findViewById(R.id.bg_video);

        tvServerName = findViewById(R.id.tv_server_name);
        tvServerAddress = findViewById(R.id.tv_server_address);
        tvManifestVersion = findViewById(R.id.tv_manifest_version);

        panelLoading = findViewById(R.id.panel_loading);
        panelMenu = findViewById(R.id.panel_menu);
        stepVerify = findViewById(R.id.step_verify);
        stepDownload = findViewById(R.id.step_download);
        stepReady = findViewById(R.id.step_ready);

        tvStatus = findViewById(R.id.tv_status);
        tvPercent = findViewById(R.id.tv_percent);
        tvSpeed = findViewById(R.id.tv_speed);
        tvBytes = findViewById(R.id.tv_bytes);
        tvFileQueue = findViewById(R.id.tv_file_queue);
        progressBar = findViewById(R.id.progress_assets);
        btnRetry = findViewById(R.id.btn_retry);

        tvQuickSummary = findViewById(R.id.tv_quick_summary);
        tvBgInfo = findViewById(R.id.tv_bg_info);
        etNickname = findViewById(R.id.et_nickname);
        btnPlay = findViewById(R.id.btn_play);

        btnPlay.setOnClickListener(v -> launchGame());
        btnRetry.setOnClickListener(v -> startAssetCheck());

        findViewById(R.id.btn_discord).setOnClickListener(v -> openDiscord());
        findViewById(R.id.btn_change_bg).setOnClickListener(v -> openBackgroundPickerDialog());
        findViewById(R.id.btn_recheck).setOnClickListener(v -> startAssetCheck());
        findViewById(R.id.btn_settings).setOnClickListener(v -> openSettingsDialog());
        findViewById(R.id.btn_open_settings_card).setOnClickListener(v -> openSettingsDialog());
        findViewById(R.id.btn_pick_bg_card).setOnClickListener(v -> openBackgroundPickerDialog());
    }

    private void populateServerInfo() {
        tvServerName.setText(ServerConfig.SERVER_NAME);
        tvServerAddress.setText(ServerConfig.getFormattedAddress());
        String ver = ServerConfig.getInstalledManifestVersion(this);
        tvManifestVersion.setText(TextUtils.isEmpty(ver) ? "v-" : "v" + ver);
        etNickname.setText(ServerConfig.getSavedNickname(this));
    }

    private void showLoadingPhase() {
        panelLoading.setVisibility(View.VISIBLE);
        panelMenu.setVisibility(View.GONE);
    }

    private void showMenuPhase() {
        refreshQuickSummary();
        panelLoading.setVisibility(View.GONE);
        panelMenu.setAlpha(0f);
        panelMenu.setVisibility(View.VISIBLE);
        panelMenu.animate().alpha(1f).setDuration(260).start();
    }

    private void setStepState(TextView step, int mode) {
        if (step == null) return;
        if (mode == 2) {
            step.setBackgroundResource(R.drawable.bg_step_done);
            step.setTextColor(Color.parseColor("#38D9A9"));
        } else if (mode == 1) {
            step.setBackgroundResource(R.drawable.bg_step_active);
            step.setTextColor(Color.parseColor("#F6B93B"));
        } else {
            step.setBackgroundResource(R.drawable.bg_step_idle);
            step.setTextColor(Color.parseColor("#A7B7C5"));
        }
    }

    private void startAssetCheck() {
        assetsReady = false;
        showLoadingPhase();
        setStepState(stepVerify, 1);
        setStepState(stepDownload, 0);
        setStepState(stepReady, 0);
        btnRetry.setVisibility(View.GONE);
        progressBar.setProgress(0);
        tvPercent.setText("0%");
        tvSpeed.setText("0 KB/s");
        tvBytes.setText("0 MB / 0 MB");
        tvFileQueue.setText("0/0 file");
        tvStatus.setText("Memeriksa kelengkapan file game...");
        if (updater != null) {
            updater.shutdown();
        }
        updater = new AssetQueueDownloader(this, this);
        updater.start();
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

    private void openDiscord() {
        String url = ServerConfig.DISCORD_URL;
        if (TextUtils.isEmpty(url)) {
            Toast.makeText(this, "Link Discord belum diatur.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Tidak ada aplikasi untuk membuka Discord.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openBackgroundPickerDialog() {
        String[] options = new String[] {
                "Pilih Gambar (PNG / JPG / WEBP)",
                "Pilih Video Looping (MP4)",
                "Reset ke Background Default"
        };
        new AlertDialog.Builder(this)
                .setTitle("Ubah Background Menu & Loading")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        launchMediaPicker("image/*", REQ_PICK_IMAGE);
                    } else if (which == 1) {
                        launchMediaPicker("video/mp4", REQ_PICK_VIDEO);
                    } else {
                        ServerConfig.clearCustomBackground(this);
                        applySavedBackground();
                        refreshQuickSummary();
                        Toast.makeText(this, "Background dikembalikan ke default.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void launchMediaPicker(String mimeType, int requestCode) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mimeType);
            startActivityForResult(intent, requestCode);
        } catch (Exception e) {
            Toast.makeText(this, "Pemilih file tidak tersedia di perangkat ini.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_PICK_IMAGE || requestCode == REQ_PICK_VIDEO || requestCode == REQ_PICK_ANY_BG) {
            String mime = getContentResolver().getType(uri);
            boolean isVideo = (requestCode == REQ_PICK_VIDEO)
                    || (mime != null && mime.toLowerCase(Locale.US).startsWith("video/"));
            copyCustomBackgroundAsync(uri, isVideo);
        }
    }

    private void copyCustomBackgroundAsync(Uri uri, boolean isVideo) {
        Toast.makeText(this, isVideo ? "Memasang video background..." : "Memasang gambar background...", Toast.LENGTH_SHORT).show();
        ioExecutor.execute(() -> {
            try {
                File dir = new File(getFilesDir(), "launcher_bg");
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IllegalStateException("Tidak bisa membuat folder background.");
                }
                File outFile = new File(dir, isVideo ? "custom_bg.mp4" : "custom_bg.img");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    if (in == null) {
                        throw new IllegalStateException("File tidak bisa dibaca.");
                    }
                    byte[] buf = new byte[32768];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                    }
                    out.flush();
                }
                ServerConfig.saveCustomBackground(
                        getApplicationContext(),
                        isVideo ? ServerConfig.BG_TYPE_VIDEO : ServerConfig.BG_TYPE_IMAGE,
                        outFile.getAbsolutePath()
                );
                mainHandler.post(() -> {
                    applySavedBackground();
                    refreshQuickSummary();
                    Toast.makeText(this, "Background berhasil diperbarui.", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(this, "Gagal memasang background: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void applySavedBackground() {
        String type = ServerConfig.getCustomBackgroundType(this);
        String path = ServerConfig.getCustomBackgroundPath(this);
        File file = TextUtils.isEmpty(path) ? null : new File(path);

        stopVideoSafe();
        bgVideo.setVisibility(View.GONE);
        bgImage.setVisibility(View.VISIBLE);

        if (file == null || !file.exists()) {
            bgImage.setImageResource(R.drawable.sampmobile_load);
            return;
        }

        if (ServerConfig.BG_TYPE_VIDEO.equals(type)) {
            bgVideo.setVisibility(View.VISIBLE);
            bgVideo.setOnPreparedListener(mp -> {
                try {
                    mp.setLooping(true);
                    mp.setVolume(0f, 0f);
                } catch (Exception ignored) {
                }
                bgImage.setVisibility(View.GONE);
                bgVideo.start();
            });
            bgVideo.setOnErrorListener((mp, what, extra) -> {
                stopVideoSafe();
                bgVideo.setVisibility(View.GONE);
                bgImage.setVisibility(View.VISIBLE);
                bgImage.setImageResource(R.drawable.sampmobile_load);
                Toast.makeText(this, "Video MP4 tidak didukung, kembali ke default.", Toast.LENGTH_SHORT).show();
                return true;
            });
            bgVideo.setVideoURI(Uri.fromFile(file));
        } else if (ServerConfig.BG_TYPE_IMAGE.equals(type)) {
            Bitmap bmp = decodeSampledBitmap(file.getAbsolutePath(), 1920, 1080);
            if (bmp != null) {
                bgImage.setImageBitmap(bmp);
            } else {
                bgImage.setImageResource(R.drawable.sampmobile_load);
            }
        } else {
            bgImage.setImageResource(R.drawable.sampmobile_load);
        }
    }

    private static Bitmap decodeSampledBitmap(String path, int reqW, int reqH) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        int inSample = 1;
        while ((bounds.outWidth / inSample) > reqW * 2 || (bounds.outHeight / inSample) > reqH * 2) {
            inSample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = inSample;
        return BitmapFactory.decodeFile(path, opts);
    }

    private void openSettingsDialog() {
        ServerConfig.GameSettings current = ServerConfig.loadGameSettings(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_launcher_settings, null);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        RadioGroup rgFps = view.findViewById(R.id.rg_fps);
        if (current.fpsLimit <= 30) rgFps.check(R.id.rb_fps_30);
        else if (current.fpsLimit <= 60) rgFps.check(R.id.rb_fps_60);
        else if (current.fpsLimit <= 90) rgFps.check(R.id.rb_fps_90);
        else rgFps.check(R.id.rb_fps_120);

        Switch swShowFps = view.findViewById(R.id.sw_show_fps);
        Switch swAndroidKb = view.findViewById(R.id.sw_android_kb);
        Switch swAutoAim = view.findViewById(R.id.sw_auto_aim);
        Switch swVoiceChat = view.findViewById(R.id.sw_voice_chat);
        Switch swCutout = view.findViewById(R.id.sw_cutout);
        SeekBar sbChatLines = view.findViewById(R.id.sb_chat_lines);
        TextView tvChatVal = view.findViewById(R.id.tv_chat_lines_value);

        swShowFps.setChecked(current.showFps);
        swAndroidKb.setChecked(current.androidKeyboard);
        swAutoAim.setChecked(current.autoAim);
        swVoiceChat.setChecked(current.voiceChat);
        swCutout.setChecked(current.cutout);
        sbChatLines.setProgress(Math.max(0, Math.min(10, current.chatMaxMessages - 5)));
        tvChatVal.setText(current.chatMaxMessages + " baris");
        sbChatLines.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvChatVal.setText((progress + 5) + " baris");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        view.findViewById(R.id.btn_dlg_pick_image).setOnClickListener(v -> {
            dialog.dismiss();
            launchMediaPicker("image/*", REQ_PICK_IMAGE);
        });
        view.findViewById(R.id.btn_dlg_pick_video).setOnClickListener(v -> {
            dialog.dismiss();
            launchMediaPicker("video/mp4", REQ_PICK_VIDEO);
        });
        view.findViewById(R.id.btn_dlg_reset_bg).setOnClickListener(v -> {
            ServerConfig.clearCustomBackground(this);
            applySavedBackground();
            refreshQuickSummary();
            Toast.makeText(this, "Background dikembalikan ke default.", Toast.LENGTH_SHORT).show();
        });
        view.findViewById(R.id.btn_dlg_cancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_dlg_save).setOnClickListener(v -> {
            ServerConfig.GameSettings next = new ServerConfig.GameSettings();
            int checked = rgFps.getCheckedRadioButtonId();
            if (checked == R.id.rb_fps_30) next.fpsLimit = 30;
            else if (checked == R.id.rb_fps_60) next.fpsLimit = 60;
            else if (checked == R.id.rb_fps_90) next.fpsLimit = 90;
            else next.fpsLimit = 120;

            next.showFps = swShowFps.isChecked();
            next.androidKeyboard = swAndroidKb.isChecked();
            next.autoAim = swAutoAim.isChecked();
            next.voiceChat = swVoiceChat.isChecked();
            next.cutout = swCutout.isChecked();
            next.chatMaxMessages = sbChatLines.getProgress() + 5;

            boolean ok = ServerConfig.saveGameSettings(this, next);
            refreshQuickSummary();
            Toast.makeText(this, ok ? "Pengaturan disimpan." : "Gagal menyimpan settings.ini.", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        dialog.show();
    }

    private void refreshQuickSummary() {
        ServerConfig.GameSettings s = ServerConfig.loadGameSettings(this);
        String summary = String.format(
                Locale.US,
                "FPS: %d (%s)  •  Keyboard: %s  •  Voice: %s\nAuto-Aim: %s  •  Cutout: %s  •  Chat: %d baris",
                s.fpsLimit,
                s.showFps ? "Tampil" : "Sembunyi",
                s.androidKeyboard ? "Android" : "Custom",
                s.voiceChat ? "Aktif" : "Mati",
                s.autoAim ? "Aktif" : "Mati",
                s.cutout ? "Penuh" : "Normal",
                s.chatMaxMessages
        );
        if (tvQuickSummary != null) {
            tvQuickSummary.setText(summary);
        }
        if (tvBgInfo != null) {
            String bgType = ServerConfig.getCustomBackgroundType(this);
            String label = ServerConfig.BG_TYPE_VIDEO.equals(bgType)
                    ? "Background: Video MP4 Kustom"
                    : ServerConfig.BG_TYPE_IMAGE.equals(bgType)
                    ? "Background: Gambar PNG/JPG Kustom"
                    : "Background: Default (mendukung PNG / JPG / MP4)";
            tvBgInfo.setText(label);
        }
    }

    @Override
    public void onLockStateChanged(boolean locked, int pendingCount, long totalBytesToDownload) {
        assetsReady = !locked;
        if (locked) {
            setStepState(stepVerify, 2);
            setStepState(stepDownload, pendingCount > 0 ? 1 : 0);
            setStepState(stepReady, 0);
        }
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
        if (totalPendingFiles > 0) {
            setStepState(stepVerify, 2);
            setStepState(stepDownload, 1);
            setStepState(stepReady, 0);
        }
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
        btnRetry.setVisibility(View.GONE);
        tvManifestVersion.setText("v" + manifestVersion);
        progressBar.setProgress(100);
        tvPercent.setText("100%");
        tvStatus.setText("Semua file game lengkap dan siap dimainkan.");
        setStepState(stepVerify, 2);
        setStepState(stepDownload, 2);
        setStepState(stepReady, 2);
        mainHandler.postDelayed(() -> {
            if (!isFinishing() && assetsReady) {
                showMenuPhase();
            }
        }, 450);
    }

    @Override
    public void onError(String errorMessage) {
        assetsReady = false;
        showLoadingPhase();
        btnRetry.setVisibility(View.VISIBLE);
        tvStatus.setText(errorMessage);
        setStepState(stepVerify, 1);
        setStepState(stepDownload, 0);
        setStepState(stepReady, 0);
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

    private void stopVideoSafe() {
        try {
            if (bgVideo != null && bgVideo.isPlaying()) {
                bgVideo.stopPlayback();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (bgVideo != null && ServerConfig.BG_TYPE_VIDEO.equals(ServerConfig.getCustomBackgroundType(this))) {
            try {
                if (bgVideo.getVisibility() == View.VISIBLE && !bgVideo.isPlaying()) {
                    bgVideo.start();
                }
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onPause() {
        try {
            if (bgVideo != null && bgVideo.isPlaying()) {
                bgVideo.pause();
            }
        } catch (Exception ignored) {
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopVideoSafe();
        ioExecutor.shutdownNow();
        if (updater != null) {
            updater.shutdown();
            updater = null;
        }
        super.onDestroy();
    }
}
