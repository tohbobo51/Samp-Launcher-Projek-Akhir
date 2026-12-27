package com.xyron.game.config;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;

import org.ini4j.Wini;

import java.io.File;
import java.io.IOException;

/**
 * Konfigurasi tunggal untuk Dedicated Server Launcher.
 * Ubah konstanta di bawah ini dari Termux / MT Manager sebelum build.
 */
public final class ServerConfig {
    private static final String TAG = "ServerConfig";

    // === UBAH KONFIGURASI SERVER & CDN DI SINI ===
    public static final String SERVER_NAME = "My Dedicated SA-MP Server";
    public static final String SERVER_HOST = "51.68.107.75";
    public static final int SERVER_PORT = 10117;
    public static final String MANIFEST_URL = "https://raw.githubusercontent.com/tohbobo51/data-gta-base/main/manifest.json";
    // =============================================

    public static final String UI_ENTRY_RELATIVE_PATH = "ui/index.html";
    public static final String SETTINGS_INI_RELATIVE_PATH = "SAMP/settings.ini";
    public static final String DEFAULT_NICKNAME = "Player_Baru";

    public static final int CONNECT_TIMEOUT_MS = 15000;
    public static final int READ_TIMEOUT_MS = 30000;
    public static final int MAX_RETRY_ATTEMPTS = 3;
    public static final int DOWNLOAD_BUFFER_SIZE = 65536;

    private static final String PREFS_NAME = "samp_dedicated_prefs";
    private static final String KEY_NICKNAME = "nickname";
    private static final String KEY_MANIFEST_VERSION = "manifest_version";

    private ServerConfig() {
    }

    public static String getFormattedAddress() {
        return SERVER_HOST + ":" + SERVER_PORT;
    }

    public static String sanitizeNickname(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().replaceAll("[^A-Za-z0-9_\\[\\]\\(\\)\\.$@=]", "");
        if (trimmed.length() > 24) {
            trimmed = trimmed.substring(0, 24);
        }
        return trimmed;
    }

    public static boolean isValidNickname(String nickname) {
        return nickname != null && nickname.length() >= 3 && nickname.length() <= 24;
    }

    public static String getSavedNickname(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = sanitizeNickname(prefs.getString(KEY_NICKNAME, ""));
        return TextUtils.isEmpty(saved) ? DEFAULT_NICKNAME : saved;
    }

    public static void saveNickname(Context context, String nickname) {
        String clean = sanitizeNickname(nickname);
        if (TextUtils.isEmpty(clean)) {
            return;
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_NICKNAME, clean)
                .apply();
    }

    public static String getInstalledManifestVersion(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MANIFEST_VERSION, "");
    }

    public static void saveInstalledManifestVersion(Context context, String version) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MANIFEST_VERSION, version == null ? "" : version)
                .apply();
    }

    /**
     * Mengunci host, port, dan nickname langsung ke SAMP/settings.ini sebelum game dibuka.
     */
    public static boolean applyLockedServerToIni(Context context, String nickname) {
        File root = context.getExternalFilesDir(null);
        if (root == null) {
            Log.e(TAG, "External files dir null");
            return false;
        }
        File iniFile = new File(root, SETTINGS_INI_RELATIVE_PATH);
        File parent = iniFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            Log.e(TAG, "Gagal membuat folder SAMP/");
            return false;
        }
        try {
            if (!iniFile.exists() && !iniFile.createNewFile()) {
                Log.e(TAG, "Gagal membuat settings.ini");
                return false;
            }
            Wini wini = new Wini(iniFile);
            wini.put("client", "host", SERVER_HOST);
            wini.put("client", "port", String.valueOf(SERVER_PORT));
            String cleanNick = sanitizeNickname(nickname);
            if (!TextUtils.isEmpty(cleanNick)) {
                wini.put("client", "name", cleanNick);
            }
            wini.store();
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Gagal menulis settings.ini", e);
            return false;
        }
    }
}
