package com.xyron.game.webui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import com.xyron.game.config.ServerConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Single transparent full-screen WebView overlay (SPA) aman untuk GPU Mali/MediaTek & Adreno.
 * Memuat UI dari penyimpanan internal yang dikelola manifest.json (<externalFilesDir>/ui/index.html),
 * dengan fallback ke file:///android_asset/ui/index.html jika UI lokal belum ada.
 */
public final class WebViewOverlayManager {
    private static final String TAG = "WebViewOverlay";
    private static final String FALLBACK_ASSET_URL = "file:///android_asset/ui/index.html";
    private static final int MAX_PENDING_EVENTS = 32;

    private final Activity activity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SampJsBridge bridge;
    private final Queue<String> pendingScripts = new ArrayDeque<>();
    private final List<RectF> interactiveRectsPx = new ArrayList<>();

    private WebView webView;
    private boolean pageReady = false;
    private volatile boolean touchPassthrough = true;
    private float density = 1.0f;

    public WebViewOverlayManager(Activity activity, SampJsBridge.HostListener hostListener) {
        this.activity = activity;
        this.density = activity.getResources().getDisplayMetrics().density;
        this.bridge = new SampJsBridge(new SampJsBridge.HostListener() {
            @Override
            public void onSendCommand(String command) {
                mainHandler.post(() -> hostListener.onSendCommand(command));
            }

            @Override
            public void onSendPacket(int eventId, String jsonPayload) {
                mainHandler.post(() -> hostListener.onSendPacket(eventId, jsonPayload));
            }

            @Override
            public void onSetTouchPassthrough(boolean passthrough) {
                mainHandler.post(() -> setTouchPassthrough(passthrough));
                hostListener.onSetTouchPassthrough(passthrough);
            }

            @Override
            public void onSetInteractiveRects(String rectsJson) {
                mainHandler.post(() -> updateInteractiveRects(rectsJson));
            }

            @Override
            public String getNickname() {
                return hostListener.getNickname();
            }
        });
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    public void attach() {
        if (webView != null) {
            return;
        }
        webView = new WebView(activity);
        webView.setBackgroundColor(Color.TRANSPARENT);
        // LAYER_TYPE_NONE mencegah flicker / layar hitam di GPU Mali/MediaTek & Adreno di atas GLSurfaceView
        webView.setLayerType(View.LAYER_TYPE_NONE, null);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setLongClickable(false);
        webView.setHapticFeedbackEnabled(false);
        webView.setOnLongClickListener(v -> true);
        webView.setInitialScale(100);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(false);
        settings.setLoadWithOverviewMode(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            settings.setOffscreenPreRaster(false);
        }

        webView.addJavascriptInterface(bridge, "SAMPBridge");

        webView.setOnTouchListener((v, event) -> {
            if (!touchPassthrough) {
                // Menu aktif (Phone/Inventory/Radial/Dialog): tangkap semua sentuhan
                return false;
            }
            // Mode passthrough (HUD/Speedometer): cek apakah sentuhan mengenai tombol interaktif HUD
            if (isPointInsideInteractiveRect(event.getX(), event.getY())) {
                return false;
            }
            return false; // Akan dilewatkan oleh dispatchTouchEvent override di WebView kustom jika diperlukan
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage msg) {
                Log.d(TAG, "JS[" + msg.lineNumber() + "] " + msg.message());
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                pageReady = true;
                Log.i(TAG, "SPA overlay siap: " + url);
                flushPendingEvents();
            }
        });

        // Gunakan container custom yang memfilter dispatchTouchEvent dengan presisi
        PassthroughFrameLayout container = new PassthroughFrameLayout(activity);
        container.setBackgroundColor(Color.TRANSPARENT);
        container.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        activity.addContentView(container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        String targetUrl = resolveUiUrl();
        Log.i(TAG, "Memuat UI overlay dari: " + targetUrl);
        webView.loadUrl(targetUrl);
        setTouchPassthrough(true);
    }

    private String resolveUiUrl() {
        File root = activity.getExternalFilesDir(null);
        if (root != null) {
            File localEntry = new File(root, ServerConfig.UI_ENTRY_RELATIVE_PATH);
            if (localEntry.exists() && localEntry.isFile() && localEntry.length() > 0L) {
                return localEntry.toURI().toString();
            }
        }
        return FALLBACK_ASSET_URL;
    }

    public void setTouchPassthrough(boolean passthrough) {
        this.touchPassthrough = passthrough;
        if (webView != null) {
            webView.setFocusable(!passthrough);
            webView.setFocusableInTouchMode(!passthrough);
            if (!passthrough) {
                webView.requestFocus();
            }
        }
    }

    private void updateInteractiveRects(String rectsJson) {
        synchronized (interactiveRectsPx) {
            interactiveRectsPx.clear();
            try {
                JSONArray arr = new JSONArray(rectsJson);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    float x = (float) o.optDouble("x", 0.0) * density;
                    float y = (float) o.optDouble("y", 0.0) * density;
                    float w = (float) o.optDouble("w", 0.0) * density;
                    float h = (float) o.optDouble("h", 0.0) * density;
                    if (w > 0f && h > 0f) {
                        interactiveRectsPx.add(new RectF(x, y, x + w, y + h));
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Format interactive rects tidak valid: " + e.getMessage());
            }
        }
    }

    private boolean isPointInsideInteractiveRect(float x, float y) {
        synchronized (interactiveRectsPx) {
            for (RectF rect : interactiveRectsPx) {
                if (rect.contains(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void sendServerEvent(String eventName, String jsonPayload) {
        String safeEvent = JSONObject.quote(eventName == null ? "" : eventName);
        String safePayload = (jsonPayload == null || jsonPayload.trim().isEmpty()) ? "{}" : jsonPayload;
        final String js = "if (window.onServerEvent) { window.onServerEvent(" + safeEvent + ", " + safePayload + "); }";
        mainHandler.post(() -> {
            if (webView == null) {
                return;
            }
            if (!pageReady) {
                if (pendingScripts.size() >= MAX_PENDING_EVENTS) {
                    pendingScripts.poll();
                }
                pendingScripts.offer(js);
                return;
            }
            webView.evaluateJavascript(js, null);
        });
    }

    private void flushPendingEvents() {
        if (webView == null) {
            return;
        }
        while (!pendingScripts.isEmpty()) {
            String js = pendingScripts.poll();
            if (js != null) {
                webView.evaluateJavascript(js, null);
            }
        }
    }

    public void onPause() {
        if (webView != null) {
            webView.onPause();
        }
    }

    public void onResume() {
        if (webView != null) {
            webView.setBackgroundColor(Color.TRANSPARENT);
            webView.onResume();
        }
    }

    public void destroy() {
        if (webView != null) {
            pendingScripts.clear();
            webView.removeJavascriptInterface("SAMPBridge");
            webView.loadUrl("about:blank");
            webView.stopLoading();
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.destroy();
            webView = null;
            pageReady = false;
        }
    }

    private final class PassthroughFrameLayout extends FrameLayout {
        private boolean capturingCurrentGesture = false;

        PassthroughFrameLayout(Activity ctx) {
            super(ctx);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (!touchPassthrough) {
                capturingCurrentGesture = true;
                return super.dispatchTouchEvent(ev);
            }
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                capturingCurrentGesture = isPointInsideInteractiveRect(ev.getX(), ev.getY());
                if (!capturingCurrentGesture) {
                    return false; // Tembus langsung ke kontrol game GTA SA
                }
            } else if (!capturingCurrentGesture) {
                return false;
            }
            boolean handled = super.dispatchTouchEvent(ev);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                capturingCurrentGesture = false;
            }
            return handled;
        }
    }
}
