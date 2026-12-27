package com.xyron.game.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mengelola background foto/video per halaman (loading, menu, ingame)
 * serta pemutar musik latar dari assets/launcher/music/.
 */
public class LauncherMediaHelper {
    private static final String TAG = "LauncherMediaHelper";
    private static final String ASSET_LAUNCHER_ROOT = "launcher";
    private static final String ASSET_MUSIC_DIR = "launcher/music";
    private static final String VIDEO_CANDIDATE = "bg.mp4";
    private static final String[] IMAGE_CANDIDATES = {
            "bg.png", "bg.jpg", "bg.jpeg", "bg.webp"
    };
    private static final String[] AUDIO_EXTS = {
            ".mp3", ".ogg", ".opus", ".wav", ".m4a"
    };

    private static final class BackgroundSlot {
        ImageView imageView;
        VideoView videoView;
        boolean usingVideo;
        boolean prepared;
    }

    private final Activity activity;
    private final List<String> playlist = new ArrayList<>();
    private final Map<String, BackgroundSlot> backgroundSlots = new HashMap<>();
    private String activeBackgroundScope = "";
    private int currentTrackIndex = 0;

    private MediaPlayer mediaPlayer;
    private boolean isPlaying = false;
    private boolean userPaused = false;
    private boolean released = false;

    private View musicContainer;
    private TextView musicTitle;
    private ImageButton btnPrev;
    private ImageButton btnPlayPause;
    private ImageButton btnNext;
    private SeekBar musicSeekbar;
    private AudioManager audioManager;

    public LauncherMediaHelper(Activity activity) {
        this.activity = activity;
    }

    public void attachBackground(ImageView imageView, VideoView videoView, int fallbackResId) {
        attachBackgroundFromScope("", imageView, videoView, fallbackResId);
    }

    public void attachBackgroundFromScope(String scopeDir, ImageView imageView, VideoView videoView, int fallbackResId) {
        String key = normalizeScopeKey(scopeDir);
        BackgroundSlot slot = new BackgroundSlot();
        slot.imageView = imageView;
        slot.videoView = videoView;
        slot.usingVideo = false;
        slot.prepared = false;
        backgroundSlots.put(key, slot);

        if (videoView != null) {
            stopVideoSafe(videoView);
            videoView.setVisibility(View.GONE);
        }
        if (imageView != null) {
            imageView.setVisibility(View.VISIBLE);
            if (fallbackResId != 0) {
                imageView.setImageResource(fallbackResId);
            }
        }

        String videoAsset = resolveFirstAssetPath(scopeDir, VIDEO_CANDIDATE);
        if (videoView != null && videoAsset != null) {
            File cached = copyAssetVideoToCache(key, videoAsset);
            if (cached != null && cached.exists()) {
                slot.usingVideo = true;
                videoView.setVisibility(View.VISIBLE);
                videoView.setOnPreparedListener(mp -> {
                    slot.prepared = true;
                    try {
                        mp.setLooping(true);
                        mp.setVolume(0f, 0f);
                    } catch (Exception ignored) {
                    }
                    if (slot.imageView != null) {
                        slot.imageView.setVisibility(View.GONE);
                    }
                    if (TextUtils.isEmpty(activeBackgroundScope) || activeBackgroundScope.equals(key)) {
                        try {
                            videoView.start();
                        } catch (Exception ignored) {
                        }
                    }
                });
                videoView.setOnErrorListener((mp, what, extra) -> {
                    slot.usingVideo = false;
                    slot.prepared = false;
                    stopVideoSafe(videoView);
                    videoView.setVisibility(View.GONE);
                    showBundledImageOrFallback(scopeDir, imageView, fallbackResId);
                    return true;
                });
                videoView.setVideoURI(Uri.fromFile(cached));
                if (TextUtils.isEmpty(activeBackgroundScope)) {
                    activeBackgroundScope = key;
                }
                return;
            }
        }

        showBundledImageOrFallback(scopeDir, imageView, fallbackResId);
    }

    public void setActiveBackgroundScope(String scopeDir) {
        String key = normalizeScopeKey(scopeDir);
        activeBackgroundScope = key;
        for (Map.Entry<String, BackgroundSlot> entry : backgroundSlots.entrySet()) {
            BackgroundSlot slot = entry.getValue();
            if (slot == null || slot.videoView == null || !slot.usingVideo) {
                continue;
            }
            if (entry.getKey().equals(key)) {
                try {
                    if (slot.prepared && !slot.videoView.isPlaying()) {
                        slot.videoView.start();
                    }
                } catch (Exception ignored) {
                }
            } else {
                try {
                    if (slot.videoView.isPlaying()) {
                        slot.videoView.pause();
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void showBundledImageOrFallback(String scopeDir, ImageView imageView, int fallbackResId) {
        if (imageView == null) {
            return;
        }
        imageView.setVisibility(View.VISIBLE);
        AssetManager am = activity.getAssets();
        for (String name : IMAGE_CANDIDATES) {
            String assetPath = resolveFirstAssetPath(scopeDir, name);
            if (assetPath == null) {
                continue;
            }
            try (InputStream is = am.open(assetPath)) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) {
                    imageView.setImageBitmap(bmp);
                    return;
                }
            } catch (Exception e) {
                Log.w(TAG, "Gagal memuat " + assetPath, e);
            }
        }
        if (fallbackResId != 0) {
            imageView.setImageResource(fallbackResId);
        }
    }

    /**
     * Menghubungkan kontrol pemutar musik popup.
     * Widget tetap ditampilkan di layar agar konsisten dengan desain launcher modern.
     */
    public void attachMusicPlayer(
            View container,
            TextView titleView,
            ImageButton prevBtn,
            ImageButton playPauseBtn,
            ImageButton nextBtn,
            SeekBar volumeSeekbar,
            boolean autoStart
    ) {
        bindMusicControls(container, titleView, prevBtn, playPauseBtn, nextBtn, volumeSeekbar, autoStart);
    }

    public void bindMusicControls(
            View container,
            TextView titleView,
            ImageButton prevBtn,
            ImageButton playPauseBtn,
            ImageButton nextBtn,
            SeekBar volumeSeekbar,
            boolean autoStart
    ) {
        this.musicContainer = container;
        this.musicTitle = titleView;
        this.btnPrev = prevBtn;
        this.btnPlayPause = playPauseBtn;
        this.btnNext = nextBtn;
        this.musicSeekbar = volumeSeekbar;
        this.released = false;

        if (playlist.isEmpty()) {
            loadBundledPlaylist();
        }

        if (musicContainer != null) {
            musicContainer.setVisibility(View.VISIBLE);
        }

        audioManager = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager != null && musicSeekbar != null) {
            int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            musicSeekbar.setMax(Math.max(1, maxVol));
            musicSeekbar.setProgress(curVol);
            musicSeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && audioManager != null) {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }

        if (btnPrev != null) {
            btnPrev.setOnClickListener(v -> playPrev());
        }
        if (btnNext != null) {
            btnNext.setOnClickListener(v -> playNext());
        }
        if (btnPlayPause != null) {
            btnPlayPause.setOnClickListener(v -> togglePlayPause());
        }

        updateTitle();
        setPlayIcon(isPlaying);

        if (playlist.isEmpty()) {
            return;
        }

        if (autoStart && mediaPlayer == null && !userPaused) {
            playCurrentTrack();
        }
    }

    public boolean hasMusic() {
        return !playlist.isEmpty();
    }

    private void loadBundledPlaylist() {
        playlist.clear();
        currentTrackIndex = 0;
        try {
            String[] list = activity.getAssets().list(ASSET_MUSIC_DIR);
            if (list == null || list.length == 0) {
                return;
            }
            Arrays.sort(list);
            for (String fileName : list) {
                String lower = fileName.toLowerCase(Locale.US);
                for (String ext : AUDIO_EXTS) {
                    if (lower.endsWith(ext)) {
                        playlist.add(ASSET_MUSIC_DIR + "/" + fileName);
                        break;
                    }
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "Gagal membaca daftar musik assets/" + ASSET_MUSIC_DIR, e);
        }
    }

    private void updateTitle() {
        if (musicTitle == null) {
            return;
        }
        if (playlist.isEmpty()) {
            musicTitle.setText("Musik Server (Siap)");
            return;
        }
        String path = playlist.get(currentTrackIndex);
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        if ("loading_bg".equalsIgnoreCase(name)) {
            musicTitle.setText("Theme Launcher");
            return;
        }
        name = name.replace('_', ' ').replace('-', ' ').trim();
        musicTitle.setText(name.isEmpty() ? "Musik Server" : name);
    }

    private void setPlayIcon(boolean playing) {
        if (btnPlayPause != null) {
            btnPlayPause.setImageResource(
                    playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play
            );
        }
    }

    private void playCurrentTrack() {
        if (released || playlist.isEmpty()) {
            return;
        }
        releasePlayerOnly();
        updateTitle();
        String assetPath = playlist.get(currentTrackIndex);
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mediaPlayer.setLooping(playlist.size() == 1);
            try {
                AssetFileDescriptor afd = activity.getAssets().openFd(assetPath);
                mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } catch (IOException compressedEx) {
                File cachedAudio = copyAssetFileToCache("audio", assetPath);
                if (cachedAudio == null || !cachedAudio.exists()) {
                    throw compressedEx;
                }
                mediaPlayer.setDataSource(cachedAudio.getAbsolutePath());
            }

            mediaPlayer.setOnPreparedListener(mp -> {
                if (released || userPaused) {
                    return;
                }
                try {
                    mp.start();
                    isPlaying = true;
                    setPlayIcon(true);
                } catch (Exception ignored) {
                }
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                if (released || playlist.size() <= 1) {
                    return;
                }
                playNext();
            });
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                isPlaying = false;
                setPlayIcon(false);
                return true;
            });
            mediaPlayer.prepareAsync();
        } catch (Exception e) {
            Log.w(TAG, "Gagal memutar lagu " + assetPath, e);
            isPlaying = false;
            setPlayIcon(false);
        }
    }

    private void togglePlayPause() {
        if (playlist.isEmpty()) {
            setPlayIcon(false);
            return;
        }
        if (mediaPlayer != null) {
            if (isPlaying) {
                try {
                    mediaPlayer.pause();
                } catch (Exception ignored) {
                }
                isPlaying = false;
                userPaused = true;
                setPlayIcon(false);
            } else {
                try {
                    mediaPlayer.start();
                    isPlaying = true;
                    userPaused = false;
                    setPlayIcon(true);
                } catch (Exception e) {
                    userPaused = false;
                    playCurrentTrack();
                }
            }
        } else {
            userPaused = false;
            playCurrentTrack();
        }
    }

    private void playNext() {
        if (playlist.isEmpty()) {
            return;
        }
        userPaused = false;
        currentTrackIndex = (currentTrackIndex + 1) % playlist.size();
        playCurrentTrack();
    }

    private void playPrev() {
        if (playlist.isEmpty()) {
            return;
        }
        userPaused = false;
        currentTrackIndex = (currentTrackIndex - 1 + playlist.size()) % playlist.size();
        playCurrentTrack();
    }

    public void onPause() {
        for (BackgroundSlot slot : backgroundSlots.values()) {
            if (slot != null && slot.videoView != null && slot.usingVideo) {
                try {
                    if (slot.videoView.isPlaying()) {
                        slot.videoView.pause();
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (mediaPlayer != null && isPlaying) {
            try {
                mediaPlayer.pause();
            } catch (Exception ignored) {
            }
            isPlaying = false;
            setPlayIcon(false);
        }
    }

    public void onResume() {
        if (released) {
            return;
        }
        for (Map.Entry<String, BackgroundSlot> entry : backgroundSlots.entrySet()) {
            BackgroundSlot slot = entry.getValue();
            if (slot != null && slot.videoView != null && slot.usingVideo
                    && slot.videoView.getVisibility() == View.VISIBLE
                    && (TextUtils.isEmpty(activeBackgroundScope) || activeBackgroundScope.equals(entry.getKey()))) {
                try {
                    if (slot.prepared && !slot.videoView.isPlaying()) {
                        slot.videoView.start();
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (mediaPlayer != null && !isPlaying && !userPaused) {
            try {
                mediaPlayer.start();
                isPlaying = true;
                setPlayIcon(true);
            } catch (Exception ignored) {
            }
        }
    }

    public void release() {
        released = true;
        for (BackgroundSlot slot : backgroundSlots.values()) {
            if (slot != null && slot.videoView != null) {
                stopVideoSafe(slot.videoView);
            }
        }
        backgroundSlots.clear();
        releasePlayerOnly();
    }

    private static String normalizeScopeKey(String scopeDir) {
        return TextUtils.isEmpty(scopeDir) ? "_root" : scopeDir.trim().toLowerCase(Locale.US);
    }

    private String resolveFirstAssetPath(String scopeDir, String fileName) {
        if (!TextUtils.isEmpty(scopeDir)) {
            String scoped = ASSET_LAUNCHER_ROOT + "/" + scopeDir.trim() + "/" + fileName;
            if (hasAsset(scoped)) {
                return scoped;
            }
        }
        String fallbackRoot = ASSET_LAUNCHER_ROOT + "/" + fileName;
        if (hasAsset(fallbackRoot)) {
            return fallbackRoot;
        }
        return null;
    }

    private void stopVideoSafe(VideoView videoView) {
        try {
            if (videoView != null && videoView.isPlaying()) {
                videoView.stopPlayback();
            }
        } catch (Exception ignored) {
        }
    }

    private void releasePlayerOnly() {
        if (mediaPlayer != null) {
            try {
                if (isPlaying) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
        isPlaying = false;
        setPlayIcon(false);
    }

    private boolean hasAsset(String assetPath) {
        try {
            int slash = assetPath.lastIndexOf('/');
            String dir = slash >= 0 ? assetPath.substring(0, slash) : "";
            String name = slash >= 0 ? assetPath.substring(slash + 1) : assetPath;
            String[] entries = activity.getAssets().list(dir);
            if (entries == null) {
                return false;
            }
            for (String entry : entries) {
                if (name.equals(entry)) {
                    return true;
                }
            }
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    private File copyAssetVideoToCache(String scopeKey, String assetPath) {
        return copyAssetFileToCache(scopeKey + "_" + VIDEO_CANDIDATE, assetPath);
    }

    private File copyAssetFileToCache(String cachePrefix, String assetPath) {
        try {
            File outDir = new File(activity.getCacheDir(), "launcher_media");
            if (!outDir.exists() && !outDir.mkdirs()) {
                return null;
            }
            int slash = assetPath.lastIndexOf('/');
            String baseName = slash >= 0 ? assetPath.substring(slash + 1) : assetPath;
            File outFile = new File(outDir, cachePrefix + "_" + baseName);
            long expectedSize = -1L;
            try (AssetFileDescriptor afd = activity.getAssets().openFd(assetPath)) {
                expectedSize = afd.getLength();
            } catch (Exception ignored) {
            }
            if (outFile.exists() && expectedSize > 0 && outFile.length() == expectedSize) {
                return outFile;
            }
            try (InputStream in = activity.getAssets().open(assetPath);
                 FileOutputStream out = new FileOutputStream(outFile)) {
                byte[] buf = new byte[32768];
                int read;
                while ((read = in.read(buf)) != -1) {
                    out.write(buf, 0, read);
                }
                out.flush();
            }
            return outFile;
        } catch (Exception e) {
            Log.w(TAG, "Gagal menyalin video background asset", e);
            return null;
        }
    }
}
