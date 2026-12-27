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
import java.util.List;
import java.util.Locale;

/**
 * Mengelola background (PNG/JPG/WEBP/MP4) dan playlist musik bawaan pemilik
 * dari folder assets/launcher/ dan assets/launcher/music/.
 * Dipakai bersama oleh MainActivity dan layar loading dalam game (SAMP).
 */
public final class LauncherMediaHelper {
    private static final String TAG = "LauncherMedia";
    private static final String ASSET_BG_DIR = "launcher";
    private static final String ASSET_MUSIC_DIR = "launcher/music";
    private static final String[] IMAGE_CANDIDATES = {"bg.png", "bg.jpg", "bg.jpeg", "bg.webp"};
    private static final String VIDEO_CANDIDATE = "bg.mp4";
    private static final String[] AUDIO_EXTS = {".mp3", ".ogg", ".opus", ".wav", ".m4a"};

    private final Activity activity;
    private ImageView bgImage;
    private VideoView bgVideo;
    private boolean usingVideo = false;
    private int fallbackDrawableRes = 0;

    private View musicContainer;
    private TextView musicTitle;
    private ImageButton btnPrev;
    private ImageButton btnPlayPause;
    private ImageButton btnNext;
    private SeekBar musicSeekbar;

    private final List<String> playlist = new ArrayList<>();
    private int currentTrackIndex = 0;
    private MediaPlayer mediaPlayer;
    private AudioManager audioManager;
    private boolean isPlaying = false;
    private boolean userPaused = false;
    private boolean released = false;

    public LauncherMediaHelper(Activity activity) {
        this.activity = activity;
    }

    /**
     * Memuat background bawaan pemilik dari assets/launcher/:
     * prioritas bg.mp4 -> bg.png/jpg/jpeg/webp -> drawable bawaan.
     */
    public void attachBackground(ImageView imageView, VideoView videoView, int fallbackResId) {
        this.bgImage = imageView;
        this.bgVideo = videoView;
        this.fallbackDrawableRes = fallbackResId;
        this.usingVideo = false;

        if (bgVideo != null) {
            stopVideoSafe();
            bgVideo.setVisibility(View.GONE);
        }
        if (bgImage != null) {
            bgImage.setVisibility(View.VISIBLE);
            if (fallbackResId != 0) {
                bgImage.setImageResource(fallbackResId);
            }
        }

        if (bgVideo != null && hasAsset(ASSET_BG_DIR + "/" + VIDEO_CANDIDATE)) {
            File cached = copyAssetVideoToCache(ASSET_BG_DIR + "/" + VIDEO_CANDIDATE);
            if (cached != null && cached.exists()) {
                usingVideo = true;
                bgVideo.setVisibility(View.VISIBLE);
                bgVideo.setOnPreparedListener(mp -> {
                    try {
                        mp.setLooping(true);
                        mp.setVolume(0f, 0f);
                    } catch (Exception ignored) {
                    }
                    if (bgImage != null) {
                        bgImage.setVisibility(View.GONE);
                    }
                    bgVideo.start();
                });
                bgVideo.setOnErrorListener((mp, what, extra) -> {
                    usingVideo = false;
                    stopVideoSafe();
                    if (bgVideo != null) {
                        bgVideo.setVisibility(View.GONE);
                    }
                    showBundledImageOrFallback();
                    return true;
                });
                bgVideo.setVideoURI(Uri.fromFile(cached));
                return;
            }
        }

        showBundledImageOrFallback();
    }

    private void showBundledImageOrFallback() {
        if (bgImage == null) {
            return;
        }
        bgImage.setVisibility(View.VISIBLE);
        AssetManager am = activity.getAssets();
        for (String name : IMAGE_CANDIDATES) {
            String assetPath = ASSET_BG_DIR + "/" + name;
            if (!hasAsset(assetPath)) {
                continue;
            }
            try (InputStream is = am.open(assetPath)) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) {
                    bgImage.setImageBitmap(bmp);
                    return;
                }
            } catch (Exception e) {
                Log.w(TAG, "Gagal memuat " + assetPath, e);
            }
        }
        if (fallbackDrawableRes != 0) {
            bgImage.setImageResource(fallbackDrawableRes);
        }
    }

    /**
     * Menghubungkan kontrol pemutar musik dengan lagu bawaan pemilik di assets/launcher/music/.
     * Jika folder kosong, kotak musik otomatis disembunyikan agar layar tetap bersih.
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
        this.musicContainer = container;
        this.musicTitle = titleView;
        this.btnPrev = prevBtn;
        this.btnPlayPause = playPauseBtn;
        this.btnNext = nextBtn;
        this.musicSeekbar = volumeSeekbar;
        this.released = false;

        loadBundledPlaylist();
        if (playlist.isEmpty()) {
            if (musicContainer != null) {
                musicContainer.setVisibility(View.GONE);
            }
            return;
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
        if (autoStart) {
            userPaused = false;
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
        if (musicTitle == null || playlist.isEmpty()) {
            return;
        }
        String path = playlist.get(currentTrackIndex);
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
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
            AssetFileDescriptor afd = activity.getAssets().openFd(assetPath);
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mediaPlayer.setLooping(playlist.size() == 1);
            mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();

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
        try {
            if (bgVideo != null && usingVideo && bgVideo.isPlaying()) {
                bgVideo.pause();
            }
        } catch (Exception ignored) {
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
        try {
            if (bgVideo != null && usingVideo && bgVideo.getVisibility() == View.VISIBLE && !bgVideo.isPlaying()) {
                bgVideo.start();
            }
        } catch (Exception ignored) {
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
        stopVideoSafe();
        releasePlayerOnly();
    }

    private void stopVideoSafe() {
        try {
            if (bgVideo != null && bgVideo.isPlaying()) {
                bgVideo.stopPlayback();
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

    private File copyAssetVideoToCache(String assetPath) {
        try {
            File outDir = new File(activity.getCacheDir(), "launcher_media");
            if (!outDir.exists() && !outDir.mkdirs()) {
                return null;
            }
            File outFile = new File(outDir, VIDEO_CANDIDATE);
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
