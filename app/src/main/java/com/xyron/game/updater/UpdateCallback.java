package com.xyron.game.updater;

public interface UpdateCallback {
    void onLockStateChanged(boolean locked, int pendingCount, long totalBytesToDownload);

    void onProgress(
            String statusMessage,
            int globalPercent,
            long downloadedBytes,
            long totalBytes,
            long speedBytesPerSec,
            String currentFileName,
            int completedFiles,
            int totalPendingFiles
    );

    void onReady(String manifestVersion);

    void onError(String errorMessage);
}
