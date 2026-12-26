package com.xyron.game.webui;

import android.util.Log;
import android.webkit.JavascriptInterface;

import com.xyron.game.config.ServerConfig;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Bridge JavaScript <-> Java/Kotlin <-> C++ JNI (window.SAMPBridge).
 */
public final class SampJsBridge {
    private static final String TAG = "SAMPBridge";

    public interface HostListener {
        void onSendCommand(String command);
        void onSendPacket(int eventId, String jsonPayload);
        void onSetTouchPassthrough(boolean passthrough);
        void onSetInteractiveRects(String rectsJson);
        String getNickname();
    }

    private final HostListener listener;

    public SampJsBridge(HostListener listener) {
        this.listener = listener;
    }

    @JavascriptInterface
    public void sendCommand(String command) {
        if (command == null || command.trim().isEmpty()) {
            return;
        }
        String sanitized = command.trim();
        if (sanitized.length() > 144) {
            sanitized = sanitized.substring(0, 144);
        }
        listener.onSendCommand(sanitized);
    }

    @JavascriptInterface
    public void sendPacket(int eventId, String jsonPayload) {
        String safeJson = (jsonPayload == null || jsonPayload.trim().isEmpty()) ? "{}" : jsonPayload;
        if (safeJson.length() > 4096) {
            Log.w(TAG, "Payload packet terlalu besar (>4KB), diabaikan: eventId=" + eventId);
            return;
        }
        listener.onSendPacket(eventId, safeJson);
    }

    @JavascriptInterface
    public void setTouchPassthrough(boolean passthrough) {
        listener.onSetTouchPassthrough(passthrough);
    }

    /**
     * Daftar area tombol interaktif saat mode passthrough aktif (CSS px).
     * Contoh: [{"x":16,"y":16,"w":110,"h":40}]
     */
    @JavascriptInterface
    public void setInteractiveRects(String rectsJson) {
        listener.onSetInteractiveRects(rectsJson == null ? "[]" : rectsJson);
    }

    @JavascriptInterface
    public String getServerInfo() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("name", ServerConfig.SERVER_NAME);
            obj.put("host", ServerConfig.SERVER_HOST);
            obj.put("port", ServerConfig.SERVER_PORT);
            obj.put("nickname", listener.getNickname());
        } catch (JSONException ignored) {
        }
        return obj.toString();
    }

    @JavascriptInterface
    public void log(String message) {
        if (message != null) {
            Log.d(TAG, "[JS] " + message);
        }
    }
}
