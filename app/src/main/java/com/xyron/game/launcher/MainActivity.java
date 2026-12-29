package com.xyron.game.launcher;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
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

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Locale;

public class MainActivity extends SampActivity implements UpdateCallback {
    private static final String SCOPE_LOADING = "loading";
    private static final String SCOPE_MENU = "menu";

    private static final long SERVER_STATUS_POLL_MS = 15000L;
    private static final int SERVER_QUERY_TIMEOUT_MS = 2500;
    private static final int COLOR_IP_ONLINE = Color.parseColor("#8EE6C5");
    private static final int COLOR_IP_OFFLINE = Color.parseColor("#FF4D4D");

    private View viewServerDot;
    private TextView tvServerName;
    private TextView tvServerAddress;
    private TextView tvManifestVersion;
    private boolean statusPolling = false;
    private final Runnable statusPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!statusPolling || isFinishing() || isDestroyed()) {
                return;
            }
            checkServerStatusAsync();
            mainHandler.postDelayed(this, SERVER_STATUS_POLL_MS);
        }
    };

    private View pageLoading;
    private View pageMenu;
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

    private EditText etNickname;
    private Button btnPlay;

    private LauncherMediaHelper mediaHelper;
    private AssetQueueDownloader updater;
    private boolean assetsReady = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        bindViews();
        populateServerInfo();

        mediaHelper = new LauncherMediaHelper(this);
        ImageView bgLoadingImage = findViewById(R.id.bg_loading_image);
        VideoView bgLoadingVideo = findViewById(R.id.bg_loading_video);
        mediaHelper.attachBackgroundFromScope(SCOPE_LOADING, bgLoadingImage, bgLoadingVideo, R.drawable.xyron_loading_awal_bg);

        ImageView bgMenuImage = findViewById(R.id.bg_menu_image);
        VideoView bgMenuVideo = findViewById(R.id.bg_menu_video);
        mediaHelper.attachBackgroundFromScope(SCOPE_MENU, bgMenuImage, bgMenuVideo, R.drawable.xyron_menu_bg);

        showLoadingPhase();
        startAssetCheck();
    }

    private void bindViews() {
        viewServerDot = findViewById(R.id.view_server_dot);
        tvServerName = findViewById(R.id.tv_server_name);
        tvServerAddress = findViewById(R.id.tv_server_address);
        tvManifestVersion = findViewById(R.id.tv_manifest_version);

        pageLoading = findViewById(R.id.page_loading);
        pageMenu = findViewById(R.id.page_menu);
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

        etNickname = findViewById(R.id.et_nickname);
        btnPlay = findViewById(R.id.btn_play);

        btnPlay.setOnClickListener(v -> launchGame());
        btnRetry.setOnClickListener(v -> startAssetCheck());

        findViewById(R.id.btn_discord).setOnClickListener(v -> openDiscord());
        findViewById(R.id.btn_recheck).setOnClickListener(v -> startAssetCheck());
        findViewById(R.id.btn_settings).setOnClickListener(v -> openSettingsDialog());
    }

    private void populateServerInfo() {
        tvServerName.setText(ServerConfig.SERVER_NAME);
        tvServerAddress.setText(ServerConfig.getFormattedAddress());
        String ver = ServerConfig.getInstalledManifestVersion(this);
        tvManifestVersion.setText(TextUtils.isEmpty(ver) ? "v-" : "v" + ver);
        etNickname.setText(ServerConfig.getSavedNickname(this));
    }

    private void showLoadingPhase() {
        pageLoading.setVisibility(View.VISIBLE);
        pageMenu.setVisibility(View.GONE);
        if (mediaHelper != null) {
            mediaHelper.setActiveBackgroundScope(SCOPE_LOADING);
            mediaHelper.bindMusicControls(
                    findViewById(R.id.loading_music_player_layout),
                    findViewById(R.id.loading_music_title),
                    findViewById(R.id.loading_btn_music_prev),
                    findViewById(R.id.loading_btn_music_play_pause),
                    findViewById(R.id.loading_btn_music_next),
                    findViewById(R.id.loading_music_seekbar),
                    true
            );
        }
    }

    private void showMenuPhase() {
        pageLoading.setVisibility(View.GONE);
        pageMenu.setAlpha(0f);
        pageMenu.setVisibility(View.VISIBLE);
        pageMenu.animate().alpha(1f).setDuration(260).start();
        if (mediaHelper != null) {
            mediaHelper.setActiveBackgroundScope(SCOPE_MENU);
            mediaHelper.bindMusicControls(
                    findViewById(R.id.menu_music_player_layout),
                    findViewById(R.id.menu_music_title),
                    findViewById(R.id.menu_btn_music_prev),
                    findViewById(R.id.menu_btn_music_play_pause),
                    findViewById(R.id.menu_btn_music_next),
                    findViewById(R.id.menu_music_seekbar),
                    true
            );
        }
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
            etNickname.setError("Nama minimal 3 karakter (A-Z, 0-9, _).");
            etNickname.requestFocus();
            return;
        }
        ServerConfig.saveNickname(this, nickname);
        if (!ServerConfig.applyLockedServerToIni(this, nickname)) {
            Toast.makeText(this, "Gagal menyimpan konfigurasi server.", Toast.LENGTH_LONG).show();
            return;
        }
        if (mediaHelper != null) {
            mediaHelper.release();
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

    private void openSettingsDialog() {
        ServerConfig.GameSettings current = ServerConfig.loadGameSettings(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_launcher_settings, null);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();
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
            Toast.makeText(this, ok ? "Pengaturan disimpan." : "Gagal menyimpan settings.ini.", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        dialog.show();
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
        tvStatus.setText("Semua file game lengkap.");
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

    private void startServerStatusPolling() {
        if (statusPolling) {
            return;
        }
        statusPolling = true;
        mainHandler.removeCallbacks(statusPollRunnable);
        mainHandler.post(statusPollRunnable);
    }

    private void stopServerStatusPolling() {
        statusPolling = false;
        mainHandler.removeCallbacks(statusPollRunnable);
    }

    private void checkServerStatusAsync() {
        final String host = ServerConfig.SERVER_HOST;
        final int port = ServerConfig.SERVER_PORT;
        Thread pingThread = new Thread(() -> {
            final boolean online = querySampServerOnline(host, port);
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                applyServerStatusUi(online);
            });
        }, "samp-status-ping");
        pingThread.setDaemon(true);
        pingThread.start();
    }

    private void applyServerStatusUi(boolean online) {
        if (tvServerAddress != null) {
            tvServerAddress.setTextColor(online ? COLOR_IP_ONLINE : COLOR_IP_OFFLINE);
        }
        if (viewServerDot != null) {
            viewServerDot.setBackgroundResource(online ? R.drawable.home_online_dot : R.drawable.home_offline_dot);
        }
    }

    private static boolean querySampServerOnline(String host, int port) {
        DatagramSocket socket = null;
        try {
            InetAddress address = InetAddress.getByName(host);
            byte[] ipBytes = address.getAddress();
            if (ipBytes == null || ipBytes.length != 4) {
                return false;
            }
            byte[] packet = new byte[11];
            packet[0] = 'S';
            packet[1] = 'A';
            packet[2] = 'M';
            packet[3] = 'P';
            packet[4] = ipBytes[0];
            packet[5] = ipBytes[1];
            packet[6] = ipBytes[2];
            packet[7] = ipBytes[3];
            packet[8] = (byte) (port & 0xFF);
            packet[9] = (byte) ((port >> 8) & 0xFF);
            packet[10] = 'i';

            socket = new DatagramSocket();
            socket.setSoTimeout(SERVER_QUERY_TIMEOUT_MS);
            DatagramPacket sendPacket = new DatagramPacket(packet, packet.length, address, port);
            socket.send(sendPacket);

            byte[] recvBuf = new byte[256];
            DatagramPacket recvPacket = new DatagramPacket(recvBuf, recvBuf.length);
            socket.receive(recvPacket);
            return recvPacket.getLength() >= 11
                    && recvBuf[0] == 'S'
                    && recvBuf[1] == 'A'
                    && recvBuf[2] == 'M'
                    && recvBuf[3] == 'P';
        } catch (Exception ignored) {
            return false;
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mediaHelper != null) {
            mediaHelper.onResume();
        }
        startServerStatusPolling();
    }

    @Override
    protected void onPause() {
        stopServerStatusPolling();
        if (mediaHelper != null) {
            mediaHelper.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopServerStatusPolling();
        mainHandler.removeCallbacksAndMessages(null);
        if (mediaHelper != null) {
            mediaHelper.release();
            mediaHelper = null;
        }
        if (updater != null) {
            updater.shutdown();
            updater = null;
        }
        super.onDestroy();
    }
}
