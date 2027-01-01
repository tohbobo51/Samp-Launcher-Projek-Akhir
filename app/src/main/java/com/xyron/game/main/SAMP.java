package com.xyron.game.main;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.util.DisplayMetrics;
import android.util.TypedValue;
//import android.media.SoundPool;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import java.io.ByteArrayOutputStream;
import org.json.JSONArray;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;
import com.xyron.game.R;
import com.xyron.game.launcher.LauncherMediaHelper;
import com.xyron.game.launcher.MainActivity;
import com.xyron.game.main.ui.AttachEdit;
import com.xyron.game.main.ui.CustomKeyboard;
import com.xyron.game.main.ui.dialog.DialogManager;
import com.xyron.game.main.ui.RadialMenu;
import com.xyron.game.main.ui.RadialVehicles;
import com.xyron.game.main.ui.Radinho;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;

//API
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;
import android.widget.EditText;
import android.widget.Button;
import android.widget.Toast;
import android.os.AsyncTask;
import java.net.URL;
import java.net.HttpURLConnection;
import java.io.OutputStream;
import java.util.Scanner;
import java.lang.reflect.Method;

//WEBVIEW
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;

import com.xyron.game.launcher.util.ConfigValidator;
import com.xyron.game.launcher.util.ServerConfigManager;
import com.xyron.game.config.ServerConfig;
import com.xyron.game.webui.SampJsBridge;
import com.xyron.game.webui.WebViewOverlayManager;
import org.ini4j.Wini;

public class SAMP extends com.raiferoleplay.game.game.SAMP implements CustomKeyboard.InputListener, HeightProvider.HeightListener {
    private static final String TAG = "SAMP";
    public static final String EXTRA_SERVER_IP = "server_ip";
    public static final String EXTRA_SERVER_PORT = "server_port";
    public static final String EXTRA_NICKNAME = "nickname";
    private static final String PHONE_OVERLAY_URL = "file:///android_asset/interfaces/celular/index.html";
    private static final String INVENTORY_OVERLAY_URL = "file:///android_asset/interfaces/inventario/index.html";
    private static final String MAP_OVERLAY_URL = "file:///android_asset/interfaces/map/index.html?mode=full";
    private static final String BANK_OVERLAY_URL = "file:///android_asset/interfaces/bank/index.html";
    private static final String WEAPON_WHEEL_OVERLAY_URL = "file:///android_asset/interfaces/weapon_wheel/index.html";
    private static final String SHOP_OVERLAY_URL = "file:///android_asset/interfaces/toko/index.html";
    private static final String AURION_OVERLAY_URL = "file:///android_asset/interfaces/aurion/host.html";
    private static final long AUTOMATIC_PAUSE_RESUME_SUPPRESSION_RELEASE_DELAY_MS = 1600L;
    private static final long[] NATIVE_MENU_RESUME_AFTER_BACKGROUND_DELAYS_MS = new long[]{220L, 760L, 1420L, 2200L};
    private static final long NATIVE_MENU_RESUME_AFTER_SYSTEM_UI_DELAY_MS = 450L;
    private static final long NATIVE_SETTINGS_FIRST_TAP_DELAY_MS = 380L;
    private static final long NATIVE_SETTINGS_SECOND_TAP_DELAY_MS = 720L;
    private static final long PHONE_OVERLAY_WARMUP_DELAY_MS = 2600L;
    private static final long PHONE_OVERLAY_WARMUP_LOW_RAM_DELAY_MS = 5200L;
    private static final long INVENTORY_OVERLAY_WARMUP_DELAY_MS = 4600L;
    private static final long INVENTORY_OVERLAY_LOW_RAM_DELAY_MS = 7200L;
    private static final boolean VERBOSE_OVERLAY_LOGS = false;
    private static final float NATIVE_MENU_RESUME_X_RATIO = 0.50f;
    private static final float NATIVE_MENU_RESUME_Y_RATIO = 0.893f;
    private static final float NATIVE_MENU_SETTINGS_X_RATIO = 0.631f;
    private static final float NATIVE_MENU_SETTINGS_Y_RATIO = 0.762f;
    private static final boolean USE_NATIVE_IMGUI_OVERLAYS = false;
    private static final int NATIVE_OVERLAY_NONE = 0;
    private static final int NATIVE_OVERLAY_PHONE = 1;
    private static final int NATIVE_OVERLAY_INVENTORY = 2;
    private static final int VOICE_COMMAND_REQUEST = 4402;
    private static final String HUD_RENDER_PREFS = "xyron_hud_render_settings";
    private static final int HUD_QUALITY_FPS = 0;
    private static final int HUD_QUALITY_BALANCED = 1;
    private static final int HUD_QUALITY_HIGH = 2;
    private static final int HUD_RENDER_DISTANCE_MIN = 30;
    private static final int HUD_RENDER_DISTANCE_MAX = 160;
    private static final int HUD_FPS_LIMIT_MIN = 30;
    private static final int HUD_FPS_LIMIT_MAX = 120;
    private static SAMP instance;

    native void sendCommandV(byte[] str);
    native void sendCustomPacket(int eventId, byte[] jsonPayload);
    private WebViewOverlayManager mWebViewOverlay;
    native void setNativeOverlayState(int overlayType);
    native int getNativeOverlayState();
    native void setAllowNextNativePauseMenu(boolean allow);
    native void forceEndNativeUserPause();
    native void sendSyntheticNativeTouch(int x, int y);
    native float[] getPlayerPlacementSnapshot();
    native boolean showLocalPickupPreview(int modelId, int pickupType, float x, float y, float z);
    native void selectWeapon(int weaponId);
    native void setPhoneCameraMode(int mode, float zoom, float yaw, float pitch);

    private CustomKeyboard mKeyboard;
    private DialogManager mDialog;
    private HeightProvider mHeightProvider;
    //webviewcell
    private WebView webcell;
    private FrameLayout framewebcell;
    private WebView webInventory;
    private FrameLayout framewebInventory;
    private WebView webMiniMap;
    private FrameLayout framewebMiniMap;
    private WebView webWeaponWheel;
    private FrameLayout framewebWeaponWheel;
    private WebView webshop;
    private WebView webAuth;
    private volatile String lastAuthPacket;
    private volatile boolean authOverlayPending;
    private WebView webBank;
    private boolean bankOverlayVisible = false;
    private WebView webAurion;
    private boolean aurionOverlayVisible = false;
    private volatile String lastAurionPacket;
    private volatile String lastBankResultPacket;
    private boolean fullMapOverlayActive = false;
    private float fullMapPlayerX = 0.0f;
    private float fullMapPlayerY = 0.0f;
    private boolean playerIsAdminCached = false;
    private FrameLayout framewebshop;
    private RuntimeOverlayBridge runtimeOverlayBridge;
    private View overlayBlurScrim;
    private WebView pendingVoiceTarget;
    private boolean runtimeLowRamMode;
    private boolean phoneOverlayConfigured;
    private boolean inventoryOverlayConfigured;
    private boolean mapOverlayConfigured;
    private boolean weaponWheelOverlayConfigured;
    private boolean shopOverlayConfigured;
    private boolean receivedNativeWeaponWheelSnapshot;
    private String lastWeaponWheelJson = "[{\"id\":0,\"ammo\":0,\"current\":true}]";
    private volatile String lastInventorySyncPacket;
    private volatile String lastPhoneSyncPacket;
    private volatile String lastBankPacket;
    private volatile String lastTaxiPacket;
    private volatile String lastTwitPacket;
    private volatile String lastNearbyPacket;
    private volatile String lastGpsPacket;
    private volatile String lastShopPacket;
    private volatile String lastIncomingAirdropPacket;
    private volatile String lastDataSyncPacket;
    private volatile String lastFactionSyncPacket;
    private volatile String lastAtmPacket;
    private boolean cameraFullscreenActive;
    private volatile String pendingPhoneAppTarget;
    private View hudSettingsPanel;
    private TextView hudSettingsSummary;
    private TextView hudRenderDistanceValue;
    private TextView hudFpsLimitValue;
    private TextView hudQualityLowButton;
    private TextView hudQualityBalancedButton;
    private TextView hudQualityHighButton;
    private TextView hudShadowsToggle;
    private TextView hudEffectsToggle;
    private SeekBar hudRenderDistanceSeek;
    private SeekBar hudFpsLimitSeek;
    private int hudRenderDistance = 70;
    private int hudFpsLimit = 60;
    private int hudQuality = HUD_QUALITY_BALANCED;
    private boolean hudShadowsEnabled = true;
    private boolean hudEffectsEnabled = true;
    private Runnable phoneOverlayWarmupRunnable;
    private Runnable inventoryOverlayWarmupRunnable;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean pendingSystemUiMenuDismiss;
    private boolean pendingBackgroundMenuDismiss;
    private int backgroundMenuDismissStep;
    private boolean backgroundReturnDismissArmed;
    private boolean suppressAutomaticNativePauseResume;
    private boolean skipNextAutomaticLifecycleResumeEvent;
    private volatile boolean localHostBootstrapRequested;
    private final Runnable clearAutomaticPauseResumeSuppressionRunnable = new Runnable() {
        @Override
        public void run() {
            suppressAutomaticNativePauseResume = false;
        }
    };
    private final Runnable dismissMenuAfterSystemUiRunnable = new Runnable() {
        @Override
        public void run() {
            pendingSystemUiMenuDismiss = false;
            if (!shouldHandleSystemUiMapMenu()) {
                return;
            }
            performNativeMenuTap(NATIVE_MENU_RESUME_X_RATIO, NATIVE_MENU_RESUME_Y_RATIO);
        }
    };
    private final Runnable dismissMenuAfterBackgroundRunnable = new Runnable() {
        @Override
        public void run() {
            Log.i(TAG, "backgroundMenuDismiss step=" + backgroundMenuDismissStep + " pending=" + pendingBackgroundMenuDismiss);
            if (!shouldAutoDismissNativeMenu()) {
                pendingBackgroundMenuDismiss = false;
                backgroundMenuDismissStep = 0;
                return;
            }
            requestNativeGameplayResume();
            performNativeMenuTap(NATIVE_MENU_RESUME_X_RATIO, NATIVE_MENU_RESUME_Y_RATIO);
            backgroundMenuDismissStep += 1;
            if (!pendingBackgroundMenuDismiss
                    || backgroundMenuDismissStep >= NATIVE_MENU_RESUME_AFTER_BACKGROUND_DELAYS_MS.length) {
                pendingBackgroundMenuDismiss = false;
                backgroundMenuDismissStep = 0;
                return;
            }

            long previousDelay = NATIVE_MENU_RESUME_AFTER_BACKGROUND_DELAYS_MS[backgroundMenuDismissStep - 1];
            long nextDelay = NATIVE_MENU_RESUME_AFTER_BACKGROUND_DELAYS_MS[backgroundMenuDismissStep];
            uiHandler.postDelayed(
                    dismissMenuAfterBackgroundRunnable,
                    nextDelay - previousDelay
            );
        }
    };

    //public static SoundPool soundPool = null;
    private AttachEdit mAttachEdit;
    private RadialMenu mRadialMenu;
    private RadialVehicles mRadialVehicles;
    private Radinho mRadinho;

    ConstraintLayout hud_main;
    ConstraintLayout loadingscreen;
    private LauncherMediaHelper loadingMediaHelper;
    private TextView loadingStatusText;

    private int iShowHud;
    private boolean iShowLogo;
    private boolean TeclasAbertas;
    //API
    private View connectScreenView;
    private View LoginScreenView;
    private View RegisterScreenView;
    private Handler handler;
    private Runnable apiCheckerRunnable;

    //WEBVIEW
    private View WebViewScreenView;

    long buttonLockCD;

    static String vmVersion;

    static {
        vmVersion = System.getProperty("java.vm.version");
        Log.i(TAG, "**** Loading SAMP native library (" + GTASA.getSampLibraryName() + ")");
        try {
            System.loadLibrary("bass");
            System.loadLibrary(GTASA.getSampLibraryName());
        } catch (ExceptionInInitializerError | UnsatisfiedLinkError e) {
            Log.e(TAG, "Gagal memuat library native: " + e.getMessage());
        }
    }


    public native void sendDialogResponse(int i, int i2, int i3, byte[] str);

    public static SAMP getInstance() {
        return instance;
    }

    private void showTab()
    {

    }

    private void hideTab()
    {

    }

    private void setTab(int id, String name, int score, int ping)
    {

    }

    private void clearTab()
    {

    }

    private void showLoadingScreen()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (loadingscreen != null) {
                    loadingscreen.setVisibility(View.VISIBLE);
                }
                if (loadingStatusText != null) {
                    loadingStatusText.setText("Menghubungkan ke Server...");
                }
                if (loadingMediaHelper != null) {
                    loadingMediaHelper.onResume();
                }
            }
        });
    }

    private void hideLoadingScreen()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (loadingscreen != null) {
                    loadingscreen.setVisibility(View.GONE);
                }
                if (loadingMediaHelper != null) {
                    loadingMediaHelper.release();
                    loadingMediaHelper = null;
                }
                //exibirTelaDeConexaoEVerificarAPI();
                MostrarChat();
            }
        });
    }

  private void setPauseState(boolean pause) {
    runOnUiThread(() -> {
        // Oculta/exibe a UI do sistema
        if (pause) {
            hideSystemUI();
        } else {
            showSystemUI();
        }

        // Oculta/exibe a WebView do CEF
        if (mWebViewOverlay != null) {
            if (pause) {
                mWebViewOverlay.onPause();
            } else {
                mWebViewOverlay.onResume();
            }
        }
    });
}


    public void exitGame(){
        finishAndRemoveTask();
        System.exit(0);
    }

    public void handleConnectionFailure(String host, int port, int attempts) {
        runOnUiThread(() -> {
            if (mWebViewOverlay != null) { mWebViewOverlay.destroy(); mWebViewOverlay = null; }
        destroyRuntimeOverlays();

            String address = (host == null || host.trim().isEmpty())
                    ? "server tidak dikenal"
                    : host + ":" + port;
            Toast.makeText(
                    this,
                    "Gagal terhubung ke " + address + ". Kembali ke launcher.",
                    Toast.LENGTH_LONG
            ).show();

            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        });
    }

    public void showDialog(int dialogId, int dialogTypeId, byte[] bArr, byte[] bArr2, byte[] bArr3, byte[] bArr4) {
        final String caption = new String(bArr, StandardCharsets.UTF_8);
        final String content = new String(bArr2, StandardCharsets.UTF_8);
        final String leftBtnText = new String(bArr3, StandardCharsets.UTF_8);
        final String rightBtnText = new String(bArr4, StandardCharsets.UTF_8);
        runOnUiThread(() -> { this.mDialog.show(dialogId, dialogTypeId, caption, content, leftBtnText, rightBtnText); });
    }

    public void hideWithoutReset()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                hud_main.setVisibility(View.GONE);
                mDialog.hideWithoutReset();
                mAttachEdit.hideWithoutReset();
            }
        });
    }

    public void showWithoutReset()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if(iShowHud == 1 && hud_main != null)
                    hud_main.setVisibility(View.VISIBLE);
                if(mAttachEdit.isShow)
                    mAttachEdit.showWithoutReset();
                if(mDialog.isShow)
                    mDialog.showWithOldContent();
            }
        });
    }

    private void showEditObject()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                mAttachEdit.show();
            }
        });
    }

    private void hideEditObject()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                mAttachEdit.hide();
            }
        });
    }

    @Override
    public void OnInputEnd(String str)
    {
        if (handleLocalRuntimeCommand(str)) {
            try {
                CancelChatInput();
            } catch (UnsatisfiedLinkError ignored) {
            }
            return;
        }

        byte[] toReturn = null;
        try
        {
            toReturn = str.getBytes("windows-1251");
        }
        catch(UnsupportedEncodingException e)
        {

        }

        onChatDraftChanged("");
        try {
            onInputEnd(toReturn);
        }
        catch (UnsatisfiedLinkError e5) {
            Log.e(TAG, e5.getMessage());
        }
    }

    public void onChatDraftChanged(String draft) {
        try {
            byte[] utf8 = (draft != null ? draft : "").getBytes("UTF-8");
            updateChatDraft(utf8);
        } catch (UnsatisfiedLinkError | UnsupportedEncodingException ignored) {
        }
    }

    private void showKeyboard()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Log.d("AXL", "showKeyboard()");
                mKeyboard.ShowInputLayout();
            }
        });
    }

    private void hideKeyboard()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                mKeyboard.HideInputLayout();
            }
        });
    }

    private void ensureNexionRadarAssets() {
        final File externalRoot = getExternalFilesDir(null);
        if (externalRoot == null) {
            return;
        }
        final File radarDir = new File(externalRoot, "SAMP/nexion_radar");
        if (!radarDir.exists() && !radarDir.mkdirs()) {
            Log.w(TAG, "Unable to create radar directory: " + radarDir.getAbsolutePath());
            return;
        }

        // Extract compact binary GPS road graph synchronously (~600KB, <10ms) so routing is ready on frame 1.
        final File graphTarget = new File(radarDir, "road_graph.bin");
        final File graphStamp = new File(radarDir, "road_graph_v1.stamp");
        final boolean needGraph = !(graphTarget.exists() && graphTarget.length() > 400000L && graphStamp.exists());
        if (needGraph) {
            byte[] graphBuf = new byte[64 * 1024];
            File tempGraph = new File(radarDir, "road_graph.bin.tmp");
            try (InputStream in = getAssets().open("nexion_radar/road_graph.bin");
                 FileOutputStream out = new FileOutputStream(tempGraph)) {
                int read;
                while ((read = in.read(graphBuf)) != -1) {
                    out.write(graphBuf, 0, read);
                }
                out.flush();
            } catch (IOException e) {
                Log.w(TAG, "Failed extracting GPS binary road graph: " + e.getMessage());
                if (tempGraph.exists()) tempGraph.delete();
            }
            if (tempGraph.exists() && tempGraph.length() > 400000L) {
                if (graphTarget.exists()) graphTarget.delete();
                if (tempGraph.renameTo(graphTarget)) {
                    try {
                        new FileOutputStream(graphStamp).close();
                    } catch (IOException ignored) {}
                    Log.i(TAG, "GPS road graph extracted: " + graphTarget.length());
                } else if (tempGraph.exists()) {
                    tempGraph.delete();
                }
            } else if (tempGraph.exists()) {
                tempGraph.delete();
            }
        }

        final File mapTarget = new File(radarDir, "map_minimap.rgba");
        final File nodesTarget = new File(radarDir, "nodes.json");
        final File nodesStamp = new File(radarDir, "nodes_v3.stamp");
        final long expectedMapBytes = 1024L * 1024L * 4L;
        final boolean needMap = !(mapTarget.exists() && mapTarget.length() == expectedMapBytes);
        final boolean needNodes = !(nodesTarget.exists() && nodesTarget.length() > 1000000L && nodesStamp.exists());
        if (!needMap && !needNodes) {
            return;
        }
        final Thread worker = new Thread(() -> {
            byte[] buffer = new byte[64 * 1024];
            if (needMap) {
                File tempMap = new File(radarDir, "map_minimap.rgba.tmp");
                try (InputStream in = getAssets().open("nexion_radar/map_minimap.rgba");
                     FileOutputStream out = new FileOutputStream(tempMap)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                } catch (IOException e) {
                    Log.w(TAG, "Failed extracting radar map asset: " + e.getMessage());
                    if (tempMap.exists()) tempMap.delete();
                }
                if (tempMap.exists() && tempMap.length() == expectedMapBytes) {
                    if (mapTarget.exists()) mapTarget.delete();
                    tempMap.renameTo(mapTarget);
                } else if (tempMap.exists()) {
                    tempMap.delete();
                }
            }
            if (needNodes) {
                File tempNodes = new File(radarDir, "nodes.json.tmp");
                try (InputStream raw = getAssets().open("nexion_radar/nodes.json.gz");
                     GZIPInputStream in = new GZIPInputStream(raw);
                     FileOutputStream out = new FileOutputStream(tempNodes)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                } catch (IOException e) {
                    Log.w(TAG, "Failed extracting GPS nodes asset: " + e.getMessage());
                    if (tempNodes.exists()) tempNodes.delete();
                }
                if (tempNodes.exists() && tempNodes.length() > 1000000L) {
                    if (nodesTarget.exists()) nodesTarget.delete();
                    if (tempNodes.renameTo(nodesTarget)) {
                        try {
                            new FileOutputStream(nodesStamp).close();
                        } catch (IOException ignored) {}
                        Log.i(TAG, "GPS road nodes extracted: " + nodesTarget.length());
                    } else if (tempNodes.exists()) {
                        tempNodes.delete();
                    }
                } else if (tempNodes.exists()) {
                    tempNodes.delete();
                }
            }
        }, "nexion-radar-copy");
        worker.setDaemon(true);
        worker.start();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        Log.i(TAG, "**** onCreate");

        // Keep the mobile HUD layout files in sync before the engine reads them.
        ConfigValidator.validateConfigFiles(this);
        ensureNexionRadarAssets();

        super.onCreate(savedInstanceState);
        
        //API
        handler = new Handler(Looper.getMainLooper());
        runtimeLowRamMode = detectLowRamMode();
        mHeightProvider = new HeightProvider(this);
        mHeightProvider.setHeightListener(this);

        mDialog = new DialogManager(this);

        mAttachEdit = new AttachEdit(this);

        mRadialMenu = new RadialMenu(this);

        mRadinho = new Radinho(this);

        hud_main = (ConstraintLayout) getLayoutInflater().inflate(R.layout.hud, null);
        addContentView(hud_main, new ConstraintLayout.LayoutParams(-1, -1));
        hud_main.setVisibility(View.GONE);
        initializeRuntimeOverlays();

        loadingscreen = (ConstraintLayout) getLayoutInflater().inflate(R.layout.loading_screen, null);
        addContentView(loadingscreen, new ConstraintLayout.LayoutParams(-1, -1));
        loadingscreen.setVisibility(View.VISIBLE);
        loadingStatusText = loadingscreen.findViewById(R.id.loadingStatusText);
        loadingMediaHelper = new LauncherMediaHelper(this);
        loadingMediaHelper.attachBackgroundFromScope(
                "ingame",
                loadingscreen.findViewById(R.id.loadingBackground),
                loadingscreen.findViewById(R.id.loadingVideo),
                R.drawable.xyron_loading_bg
        );
        loadingMediaHelper.attachMusicPlayer(
                loadingscreen.findViewById(R.id.musicPlayerLayout),
                loadingscreen.findViewById(R.id.musicTitle),
                loadingscreen.findViewById(R.id.btnPrev),
                loadingscreen.findViewById(R.id.btnPlayPause),
                loadingscreen.findViewById(R.id.btnNext),
                loadingscreen.findViewById(R.id.musicSeekbar),
                true
        );
        uiHandler.postDelayed(() -> {
            if (loadingscreen != null && loadingscreen.getVisibility() == View.VISIBLE && loadingStatusText != null) {
                loadingStatusText.setText("Menyiapkan Dunia Game...");
            }
        }, 2500);
        uiHandler.postDelayed(() -> {
            if (loadingscreen != null && loadingscreen.getVisibility() == View.VISIBLE && loadingStatusText != null) {
                loadingStatusText.setText("Menghubungkan ke Server...");
            }
        }, 5500);

        mKeyboard = new CustomKeyboard(this);
        // Overlay creator lama dihapus

        /*AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        soundPool = new SoundPool.Builder().setAudioAttributes(attributes).build();*/

        instance = this;
        //WEBVIEW
        // PrÃ©-inicializa o processo do WebView Chromium
        // InicializaÃ§Ã£o leve do WebView no inÃ­cio
        /*framewebcell = findViewById(R.id.framewebcell);
        webcell = findViewById(R.id.webcell);
        webcell.post(() -> {
            webcell.setBackgroundColor(Color.TRANSPARENT);
            webcell.getSettings().setJavaScriptEnabled(true);
            webcell.getSettings().setDomStorageEnabled(true);
            webcell.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT);

            // Desativa o zoom direto sem criar variÃ¡vel:
            webcell.getSettings().setSupportZoom(false);
            webcell.getSettings().setBuiltInZoomControls(false);
            webcell.getSettings().setDisplayZoomControls(false);

            // Bloqueia pinch-to-zoom de verdade
            webcell.getSettings().setUseWideViewPort(true);
            webcell.getSettings().setLoadWithOverviewMode(true);
            webcell.setInitialScale(100);

            webcell.setWebViewClient(new WebViewClient());
            webcell.loadUrl("file:///android_asset/interfaces/celular/index.html");  // Carregamento REAL antecipado
        
            webcellcarregada = true; // jÃ¡ marca como carregada

            webcell.setOnTouchListener((v, event) -> {
                if (event.getPointerCount() > 1) {
                    return true; // Bloqueia multi-toque (zoom com 2 dedos)
                }
                return false;
            });
        });
        webcell.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        framewebcell.setVisibility(View.GONE);
        webcell.setVisibility(View.GONE);*/

        applyDirectConnectExtras(getIntent());
        try {
            initializeSAMP();
            // Recovered native builds arm g_bPlaySAMP on the first call; replay once so StartGame sees it.
            initializeSAMP();
            setAllowNextNativePauseMenu(false);
        } catch (UnsatisfiedLinkError e5) {
            Log.e(TAG, e5.getMessage());
        }
        hideSystemUI();
        installSystemUiWatcher();
        attachSingleWebViewOverlay();

    }

    private void applyDirectConnectExtras(Intent intent) {
        if (intent == null) {
            return;
        }

        String receivedHost = sanitizeDirectConnectHost(intent.getStringExtra(EXTRA_SERVER_IP));
        int receivedPort = intent.getIntExtra(EXTRA_SERVER_PORT, 0);
        String receivedNickname = sanitizeDirectConnectNickname(intent.getStringExtra(EXTRA_NICKNAME));

        if (receivedHost.length() > 0 && receivedPort > 0 && receivedPort <= 65535) {
            ServerConfigManager.ServerOption option = ServerConfigManager.addOrUpdateServer(
                    this,
                    "Direct Connect",
                    receivedHost,
                    receivedPort,
                    true
            );

            if (option == null || !option.isValid()) {
                java.util.List<ServerConfigManager.ServerOption> servers = ServerConfigManager.getAvailableServers(this);
                if (!servers.isEmpty()) {
                    ServerConfigManager.removeServer(this, servers.get(servers.size() - 1));
                    option = ServerConfigManager.addOrUpdateServer(
                            this,
                            "Direct Connect",
                            receivedHost,
                            receivedPort,
                            true
                    );
                }
            }

            if (option == null || !option.isValid()) {
                option = new ServerConfigManager.ServerOption("Direct Connect", receivedHost, receivedPort, true);
            }

            boolean saved = ServerConfigManager.saveSelectedServer(this, option);
            Log.i(TAG, "Direct connect target received: " + receivedHost + ":" + receivedPort + " saved=" + saved);
        }

        if (receivedNickname.length() > 0) {
            saveDirectConnectNickname(receivedNickname);
        }
    }

    private String sanitizeDirectConnectHost(String host) {
        return host == null ? "" : host.trim();
    }

    private String sanitizeDirectConnectNickname(String nickname) {
        if (nickname == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        String trimmed = nickname.trim();
        for (int i = 0; i < trimmed.length() && builder.length() < 24; i++) {
            char value = trimmed.charAt(i);
            boolean accepted = (value >= 'A' && value <= 'Z')
                    || (value >= 'a' && value <= 'z')
                    || (value >= '0' && value <= '9')
                    || value == '_'
                    || value == '['
                    || value == ']'
                    || value == '('
                    || value == ')'
                    || value == '.'
                    || value == '$'
                    || value == '='
                    || value == '@';
            if (accepted) {
                builder.append(value);
            }
        }
        return builder.length() > 0 ? builder.toString() : "Developer_Player";
    }

    private void saveDirectConnectNickname(String nickname) {
        File settingsFile = new File(getExternalFilesDir(null), "SAMP/settings.ini");
        File parent = settingsFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            Log.w(TAG, "Could not create SAMP settings directory for direct nickname.");
            return;
        }

        try {
            if (!settingsFile.exists() && !settingsFile.createNewFile()) {
                Log.w(TAG, "Could not create settings.ini for direct nickname.");
                return;
            }

            Wini wini = new Wini(settingsFile);
            wini.put("client", "name", nickname);
            wini.store();
            Log.i(TAG, "Direct connect nickname applied: " + nickname);
        } catch (IOException e) {
            Log.e(TAG, "Failed to persist direct connect nickname.", e);
        }
    }

    // Local host bootstrap dihapus pada Tahap 4 (Dedicated Server Client)
     public void hideSystemUI() {
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    public void showSystemUI() {
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void installSystemUiWatcher() {
        View decorView = getWindow() != null ? getWindow().getDecorView() : null;
        if (decorView == null) {
            return;
        }

        decorView.setOnSystemUiVisibilityChangeListener(visibility -> {
            boolean fullscreenVisible = (visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) != 0;
            if (!fullscreenVisible) {
                pendingSystemUiMenuDismiss = shouldHandleSystemUiMapMenu();
                return;
            }
            hideSystemUI();
            if (!pendingSystemUiMenuDismiss) {
                return;
            }
            uiHandler.removeCallbacks(dismissMenuAfterSystemUiRunnable);
            uiHandler.postDelayed(
                    dismissMenuAfterSystemUiRunnable,
                    NATIVE_MENU_RESUME_AFTER_SYSTEM_UI_DELAY_MS
            );
        });
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        boolean ignoredTransientLoss = !hasFocus && shouldIgnoreTransientFocusLoss();
        if (ignoredTransientLoss) {
            hideSystemUI();
            return;
        }
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
            if (suppressAutomaticNativePauseResume) {
                scheduleAutomaticPauseResumeSuppressionRelease();
            }
            if (pendingBackgroundMenuDismiss) {
                scheduleBackgroundMenuDismissSequence();
            }
        }
    }
    public native void togglePlayer(int toggle);

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyDirectConnectExtras(intent);
    }


    @Override
    public void onStart() {
        Log.i(TAG, "**** onStart");
        super.onStart();
    }

    @Override
    public void onRestart() {
        Log.i(TAG, "**** onRestart");
        backgroundReturnDismissArmed = true;
        pendingBackgroundMenuDismiss = true;
        super.onRestart();
    }

    @Override
    public void onResume() {
        Log.i(TAG, "**** onResume");
        boolean suppressAutomaticResume = skipNextAutomaticLifecycleResumeEvent;
        boolean originalResumeEventDone = ResumeEventDone;
        if (suppressAutomaticResume) {
            ResumeEventDone = false;
        }
        try {
            super.onResume();
        } finally {
            ResumeEventDone = originalResumeEventDone;
            skipNextAutomaticLifecycleResumeEvent = false;
        }
        mHeightProvider.init(view);
        if (mWebViewOverlay != null) mWebViewOverlay.onResume();
        if (loadingMediaHelper != null && loadingscreen != null && loadingscreen.getVisibility() == View.VISIBLE) loadingMediaHelper.onResume();
        if (suppressAutomaticNativePauseResume) {
            scheduleAutomaticPauseResumeSuppressionRelease();
        }
        if (backgroundReturnDismissArmed) {
            backgroundReturnDismissArmed = false;
            pendingBackgroundMenuDismiss = true;
            requestNativeGameplayResume();
            scheduleBackgroundMenuDismissSequence();
        } else if (pendingBackgroundMenuDismiss) {
            scheduleBackgroundMenuDismissSequence();
        }
    }

    native void onClickButton(int action);
    //onClickButton(2);

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null) {
            int keyCode = event.getKeyCode();
            if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (!handleRuntimeBack()) {
                        onEventBackPressed();
                        hideSystemUI();
                    }
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    hideSystemUI();
                }
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (handleRuntimeBack()) {
            return;
        }
        onEventBackPressed();
        hideSystemUI();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if(keyCode == KeyEvent.KEYCODE_BACK)
        {
            if (handleRuntimeBack()) {
                return true;
            }
            onEventBackPressed();
            hideSystemUI();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            hideSystemUI();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public void onPause() {
        Log.i(TAG, "**** onPause");
        boolean suppressAutomaticPause = shouldSuppressAutomaticPauseMenu();
        suppressAutomaticNativePauseResume = suppressAutomaticPause;
        skipNextAutomaticLifecycleResumeEvent = suppressAutomaticPause;
        pendingBackgroundMenuDismiss = shouldAutoDismissNativeMenu();
        backgroundMenuDismissStep = 0;
        uiHandler.removeCallbacks(clearAutomaticPauseResumeSuppressionRunnable);
        uiHandler.removeCallbacks(dismissMenuAfterBackgroundRunnable);

        boolean originalResumeEventDone = ResumeEventDone;
        if (suppressAutomaticPause) {
            ResumeEventDone = false;
        }
        try {
            if (mWebViewOverlay != null) mWebViewOverlay.onPause();
            if (loadingMediaHelper != null) loadingMediaHelper.onPause();
        super.onPause();
        } finally {
            ResumeEventDone = originalResumeEventDone;
        }
    }

    @Override
    public void onStop() {
        Log.i(TAG, "**** onStop");
        super.onStop();
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "**** onDestroy");
        cancelOverlayWarmups();
        uiHandler.removeCallbacks(clearAutomaticPauseResumeSuppressionRunnable);
        uiHandler.removeCallbacks(dismissMenuAfterBackgroundRunnable);
        uiHandler.removeCallbacks(dismissMenuAfterSystemUiRunnable);
        if (loadingMediaHelper != null) {
            loadingMediaHelper.release();
            loadingMediaHelper = null;
        }
        destroyRuntimeOverlays();
        super.onDestroy();
    }

    @Override
    public void onHeightChanged(int orientation, int height) {
        mKeyboard.onHeightChanged(height);
        mDialog.onHeightChanged(height);
    }

    public ConstraintLayout logo;

    public ConstraintLayout hud1;
    private ProgressBar hpBar;
    private ProgressBar armourBar;
    private ProgressBar eatBar;
    private ProgressBar sedeBar;
    private ProgressBar sonoBar;
    private TextView moneyText;
    private TextView hpText;
    private TextView armourText;
    private ImageView gunImg;
    private TextView ammoText;
    private ImageView enter_passengerB;
    private ImageView lock_vehicle;

    public ConstraintLayout hud_y_v;
    public ConstraintLayout hud_f_v;

    public void ShowLogo(boolean show)
    {
        iShowLogo = show;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
            }
        });
    }

    public void togglePassengerButton(boolean toggle)
    {
        if(toggle)
        {
            runOnUiThread(new Runnable() {
                @Override
                public void run()
                {
                    if(hud_main == null) return;
                    enter_passengerB = hud_main.findViewById(R.id.enter_passenger);
                    enter_passengerB.setVisibility(View.VISIBLE);
                }
            });
        }
        else
        {
            runOnUiThread(new Runnable() {
                @Override
                public void run()
                {
                    if(hud_main == null) return;
                    enter_passengerB = hud_main.findViewById(R.id.enter_passenger);
                    enter_passengerB.setVisibility(View.INVISIBLE);
                }
            });
        }
    }
    void toggleLockButton(boolean toggle)
    {
        if(toggle)
        {
            runOnUiThread(new Runnable() {
                @Override
                public void run()
                {
                    if(hud_main == null) return;
                    lock_vehicle = hud_main.findViewById(R.id.vehicle_lock_butt);
                    lock_vehicle.setVisibility(View.VISIBLE);
                }
            });
        }
        else
        {
            runOnUiThread(new Runnable() {
                @Override
                public void run()
                {
                    if(hud_main == null) return;
                    lock_vehicle = hud_main.findViewById(R.id.vehicle_lock_butt);
                    lock_vehicle.setVisibility(View.INVISIBLE);
                }
            });
        }
    }

    void MostrarTeclas() {
        if (!TeclasAbertas) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (hud_main == null) return;
                    hud_y_v = hud_main.findViewById(R.id.hud_y);
                    hud_f_v = hud_main.findViewById(R.id.hud_f);
                    hud_y_v.setVisibility(View.VISIBLE);
                    hud_f_v.setVisibility(View.VISIBLE);
                    TeclasAbertas = true;
                }
            });
        }
    }
    void EsconderTeclas()
    {
        if (TeclasAbertas)
        {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (hud_main == null) return;
                    hud_y_v = hud_main.findViewById(R.id.hud_y);
                    hud_f_v = hud_main.findViewById(R.id.hud_f);
                    hud_y_v.setVisibility(View.INVISIBLE);
                    hud_f_v.setVisibility(View.INVISIBLE);
                    TeclasAbertas = false;
                }
            });
        }
    }
    
    native void ClickLockVehicleButton();
    public native void ClickEnterPassengerButton();
    public native void changeGun();
    native void MostrarChat();
    native void AbrirChatBotao();
    native void CancelChatInput();
    native void updateChatDraft(byte[] draftUtf8);

    private int dpToPx(float dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }

    private void applyHudLeftPanelLayout() {
        if (hud_main == null) return;
        View panel = hud_main.findViewById(R.id.hud_left_panel);
        if (panel == null) return;
        ConstraintLayout.LayoutParams lp = (ConstraintLayout.LayoutParams) panel.getLayoutParams();
        lp.leftMargin = 0;
        lp.topMargin = 0;
        lp.rightMargin = dpToPx(56.0f);
        lp.bottomMargin = dpToPx(12.0f);
        panel.setLayoutParams(lp);
    }

    private int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void initializeHudSettingsPanel() {
        if (hud_main == null) {
            return;
        }

        hudSettingsPanel = hud_main.findViewById(R.id.hud_settings_panel);
        if (hudSettingsPanel == null) {
            return;
        }

        hudSettingsSummary = hud_main.findViewById(R.id.hud_settings_summary);
        hudRenderDistanceValue = hud_main.findViewById(R.id.hud_render_distance_value);
        hudFpsLimitValue = hud_main.findViewById(R.id.hud_fps_limit_value);
        hudQualityLowButton = hud_main.findViewById(R.id.hud_quality_low);
        hudQualityBalancedButton = hud_main.findViewById(R.id.hud_quality_balanced);
        hudQualityHighButton = hud_main.findViewById(R.id.hud_quality_high);
        hudShadowsToggle = hud_main.findViewById(R.id.hud_shadows_toggle);
        hudEffectsToggle = hud_main.findViewById(R.id.hud_effects_toggle);
        hudRenderDistanceSeek = hud_main.findViewById(R.id.hud_render_distance_seek);
        hudFpsLimitSeek = hud_main.findViewById(R.id.hud_fps_limit_seek);

        loadHudRenderSettings();

        if (hudQualityLowButton != null) {
            hudQualityLowButton.setOnClickListener(v -> {
                hudQuality = HUD_QUALITY_FPS;
                syncHudRenderSettingsUi();
            });
        }
        if (hudQualityBalancedButton != null) {
            hudQualityBalancedButton.setOnClickListener(v -> {
                hudQuality = HUD_QUALITY_BALANCED;
                syncHudRenderSettingsUi();
            });
        }
        if (hudQualityHighButton != null) {
            hudQualityHighButton.setOnClickListener(v -> {
                hudQuality = HUD_QUALITY_HIGH;
                syncHudRenderSettingsUi();
            });
        }
        if (hudShadowsToggle != null) {
            hudShadowsToggle.setOnClickListener(v -> {
                hudShadowsEnabled = !hudShadowsEnabled;
                syncHudRenderSettingsUi();
            });
        }
        if (hudEffectsToggle != null) {
            hudEffectsToggle.setOnClickListener(v -> {
                hudEffectsEnabled = !hudEffectsEnabled;
                syncHudRenderSettingsUi();
            });
        }
        if (hudRenderDistanceSeek != null) {
            hudRenderDistanceSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    hudRenderDistance = clampInt(
                            HUD_RENDER_DISTANCE_MIN + progress,
                            HUD_RENDER_DISTANCE_MIN,
                            HUD_RENDER_DISTANCE_MAX
                    );
                    syncHudRenderSettingsText();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }
        if (hudFpsLimitSeek != null) {
            hudFpsLimitSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    hudFpsLimit = clampInt(
                            HUD_FPS_LIMIT_MIN + progress,
                            HUD_FPS_LIMIT_MIN,
                            HUD_FPS_LIMIT_MAX
                    );
                    syncHudRenderSettingsText();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }

        View closeButton = hud_main.findViewById(R.id.hud_settings_close);
        if (closeButton != null) {
            closeButton.setOnClickListener(v -> hideHudSettingsPanel());
        }
        View applyButton = hud_main.findViewById(R.id.hud_settings_apply);
        if (applyButton != null) {
            applyButton.setOnClickListener(v -> {
                saveHudRenderSettings();
                applyHudRenderSettingsRuntime();
                hideHudSettingsPanel();
                Toast.makeText(this, "Pengaturan render diterapkan.", Toast.LENGTH_SHORT).show();
            });
        }

        syncHudRenderSettingsUi();
        applyHudRenderSettingsRuntime();
    }

    private void loadHudRenderSettings() {
        SharedPreferences preferences = getSharedPreferences(HUD_RENDER_PREFS, MODE_PRIVATE);
        hudRenderDistance = clampInt(
                preferences.getInt("render_distance", hudRenderDistance),
                HUD_RENDER_DISTANCE_MIN,
                HUD_RENDER_DISTANCE_MAX
        );
        hudFpsLimit = clampInt(
                preferences.getInt("fps_limit", hudFpsLimit),
                HUD_FPS_LIMIT_MIN,
                HUD_FPS_LIMIT_MAX
        );
        hudQuality = clampInt(
                preferences.getInt("quality", hudQuality),
                HUD_QUALITY_FPS,
                HUD_QUALITY_HIGH
        );
        hudShadowsEnabled = preferences.getBoolean("shadows", hudShadowsEnabled);
        hudEffectsEnabled = preferences.getBoolean("effects", hudEffectsEnabled);
    }

    private void saveHudRenderSettings() {
        getSharedPreferences(HUD_RENDER_PREFS, MODE_PRIVATE)
                .edit()
                .putInt("render_distance", hudRenderDistance)
                .putInt("fps_limit", hudFpsLimit)
                .putInt("quality", hudQuality)
                .putBoolean("shadows", hudShadowsEnabled)
                .putBoolean("effects", hudEffectsEnabled)
                .apply();
        writeHudRenderSettingsFile();
    }

    private void writeHudRenderSettingsFile() {
        File root = getExternalFilesDir(null);
        if (root == null) {
            return;
        }

        File settingsFile = new File(root, "SAMP/render_settings.ini");
        File parent = settingsFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            Log.w(TAG, "Could not create render settings directory.");
            return;
        }

        try {
            Wini wini = new Wini(settingsFile);
            wini.put("render", "profile", hudQualityLabel());
            wini.put("render", "distance", hudRenderDistance);
            wini.put("render", "fps_limit", hudFpsLimit);
            wini.put("render", "shadows", hudShadowsEnabled ? 1 : 0);
            wini.put("render", "effects", hudEffectsEnabled ? 1 : 0);
            wini.store();
        } catch (IOException error) {
            Log.e(TAG, "Could not store render settings.", error);
        }
    }

    private void applyHudRenderSettingsRuntime() {
        runtimeLowRamMode = detectLowRamMode()
                || hudQuality == HUD_QUALITY_FPS
                || !hudEffectsEnabled;
        if (getWindow() != null) {
            android.view.WindowManager.LayoutParams params = getWindow().getAttributes();
            params.preferredRefreshRate = (float) hudFpsLimit;
            getWindow().setAttributes(params);
        }
        updateRuntimeOverlayExecutionState();
        hideSystemUI();
    }

    private String hudQualityLabel() {
        if (hudQuality == HUD_QUALITY_FPS) {
            return "fps";
        }
        if (hudQuality == HUD_QUALITY_HIGH) {
            return "high";
        }
        return "balanced";
    }

    private void syncHudRenderSettingsUi() {
        if (hudRenderDistanceSeek != null) {
            hudRenderDistanceSeek.setProgress(hudRenderDistance - HUD_RENDER_DISTANCE_MIN);
        }
        if (hudFpsLimitSeek != null) {
            hudFpsLimitSeek.setProgress(hudFpsLimit - HUD_FPS_LIMIT_MIN);
        }
        syncHudRenderSettingsText();
        setHudQualityButtonState(hudQualityLowButton, hudQuality == HUD_QUALITY_FPS);
        setHudQualityButtonState(hudQualityBalancedButton, hudQuality == HUD_QUALITY_BALANCED);
        setHudQualityButtonState(hudQualityHighButton, hudQuality == HUD_QUALITY_HIGH);
        setHudToggleState(hudShadowsToggle, "Bayangan", hudShadowsEnabled);
        setHudToggleState(hudEffectsToggle, "Efek", hudEffectsEnabled);
    }

    private void syncHudRenderSettingsText() {
        if (hudRenderDistanceValue != null) {
            hudRenderDistanceValue.setText(hudRenderDistance + "m");
        }
        if (hudFpsLimitValue != null) {
            hudFpsLimitValue.setText(hudFpsLimit + " FPS");
        }
        if (hudSettingsSummary != null) {
            String profile = hudQuality == HUD_QUALITY_FPS
                    ? "Profil FPS"
                    : hudQuality == HUD_QUALITY_HIGH ? "Profil Tinggi" : "Profil Sedang";
            hudSettingsSummary.setText(
                    profile + " | " + hudRenderDistance + "m | " + hudFpsLimit + " FPS"
            );
        }
    }

    private void setHudQualityButtonState(TextView view, boolean selected) {
        if (view == null) {
            return;
        }
        view.setBackgroundResource(selected
                ? R.drawable.home_server_select_button
                : R.drawable.launcher_field_surface_dark);
        view.setTextColor(Color.parseColor(selected ? "#FFFFFFFF" : "#D4DEE4"));
    }

    private void setHudToggleState(TextView view, String label, boolean enabled) {
        if (view == null) {
            return;
        }
        view.setText(label + ": " + (enabled ? "ON" : "OFF"));
        view.setBackgroundResource(enabled
                ? R.drawable.home_server_select_button
                : R.drawable.launcher_field_surface_dark);
        view.setTextColor(Color.parseColor(enabled ? "#FFFFFFFF" : "#D4DEE4"));
    }

    private boolean isHudSettingsVisible() {
        return hudSettingsPanel != null && hudSettingsPanel.getVisibility() == View.VISIBLE;
    }

    private void showHudSettingsPanel() {
        initializeHudSettingsPanel();
        if (hudSettingsPanel == null) {
            Toast.makeText(this, "Panel pengaturan tidak tersedia.", Toast.LENGTH_SHORT).show();
            return;
        }
        hidePhoneOverlayInternal();
        hideInventoryOverlayInternal();
        hideMapOverlayInternal();
        hideWeaponWheelOverlayInternal();
        if (RadialMenu.menuVisible && mRadialMenu != null) {
            mRadialMenu.hide();
        }
        if (Radinho.radinhoVisible && mRadinho != null) {
            mRadinho.hide();
        }
        hudSettingsPanel.bringToFront();
        hudSettingsPanel.setVisibility(View.VISIBLE);
        refreshRuntimeChrome();
        hideSystemUI();
    }

    private void hideHudSettingsPanel() {
        if (hudSettingsPanel != null) {
            hudSettingsPanel.setVisibility(View.GONE);
        }
        refreshRuntimeChrome();
        hideSystemUI();
    }

    private int clampHudStatus(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private void setCircularStatusProgress(ProgressBar progressBar, int value) {
        if (progressBar == null) {
            return;
        }
        int safeValue = clampHudStatus(value);
        progressBar.setMax(100);
        progressBar.setProgress(safeValue);
        if (progressBar.getProgressDrawable() != null) {
            progressBar.getProgressDrawable().setLevel(safeValue * 100);
        }
    }

    public void showhud()
    {
        iShowHud = 1;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if(hud_main == null) return;
                hud_main.setVisibility(View.VISIBLE);
                hud1 = hud_main.findViewById(R.id.hud);
                if (hud1 != null) {
                    hud1.setVisibility(View.VISIBLE);
                    hud1.setAlpha(1.0f);
                }
                applyHudLeftPanelLayout();
                initializeHudSettingsPanel();

                //TESTEWEBVIEW
                //ShowCell();

                // BotÃ£o para sentar como passageiro
                enter_passengerB = hud_main.findViewById(R.id.enter_passenger);
                enter_passengerB.setVisibility(View.INVISIBLE);

                // BotÃ£o para trancar e destrancar
                lock_vehicle = hud_main.findViewById(R.id.vehicle_lock_butt);
                lock_vehicle.setVisibility(View.INVISIBLE);

                hud_y_v = hud_main.findViewById(R.id.hud_y);
                hud_f_v = hud_main.findViewById(R.id.hud_f);
                hud_y_v.setVisibility(View.INVISIBLE);
                hud_f_v.setVisibility(View.INVISIBLE);
                TeclasAbertas = false;
                if (authOverlayPending && lastAuthPacket != null && !isAuthOverlayVisible()) {
                    showAuthOverlay(null);
                } else if (isAuthOverlayVisible() && webAuth != null) {
                    webAuth.bringToFront();
                }
                refreshRuntimeChrome();
                schedulePhoneOverlayWarmup();
                scheduleInventoryOverlayWarmup();

                hud_main.findViewById(R.id.WeaponShowLayout).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called weapon wheel");
                        toggleWeaponWheelOverlay();
                    }
                });
                hud_main.findViewById(R.id.btn_weapon_wheel).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called weapon wheel button");
                        toggleWeaponWheelOverlay();
                    }
                });
                hud_main.findViewById(R.id.btn_2).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change RadialVehicles");
                        sendCommandV("/app mv".getBytes(StandardCharsets.UTF_8));
                    }
                });
                hud_main.findViewById(R.id.btn_1).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change RadialMenu");
                        mRadialMenu.show();
                    }
                });
                hud_main.findViewById(R.id.btn_0).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change keys");
                        if (TeclasAbertas)
                        {
                            EsconderTeclas();
                        } else if (!TeclasAbertas)
                        {
                            MostrarTeclas();
                        }
                    }
                });
                hud_main.findViewById(R.id.enter_passenger).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change Passager");
                        ClickEnterPassengerButton();
                    }
                });
                hud_main.findViewById(R.id.vehicle_lock_butt).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change Trancar");
                        long currTime = System.currentTimeMillis()/1000;
                        if(buttonLockCD > currTime)
                        {
                            return;
                        }
                        buttonLockCD = currTime+2;
                        ClickLockVehicleButton();
                    }
                });
                hud_main.findViewById(R.id.hud_y).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change y");
                        onClickButton(1);
                        //EsconderTeclas();
                    }
                });
                hud_main.findViewById(R.id.hud_f).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called change f");
                        onClickButton(2);
                        //EsconderTeclas();
                    }
                });
                hud_main.findViewById(R.id.hide_chat).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called open chat keyboard");
                        AbrirChatBotao();
                    }
                });
                hud_main.findViewById(R.id.btn_game_settings).setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View view)
                    {
                        Log.i("LogCat","Called safe HUD settings");
                        openSafeHudSettings();
                    }
                });
                refreshRuntimeChrome();
            }
        });
    }

    int DialogId = 0;

    public void hidehud()
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if(hud_main == null) return;
                iShowHud = 0;
                cancelOverlayWarmups();
                hidePhoneOverlayInternal();
                hideInventoryOverlayInternal();
                hideMapOverlayInternal();
                hideWeaponWheelOverlayInternal();
                hideShopOverlayInternal();
                hideBankOverlayInternal();
            hideAurionOverlayInternal();
                setOverlayBlurEnabledInternal(false);
                hideHudSettingsPanel();
                hud1 = hud_main.findViewById(R.id.hud);
                if (hud1 != null) {
                    hud1.setVisibility(View.GONE);
                    hud1.setAlpha(1.0f);
                }
                hud_main.setVisibility(View.GONE);
                hud_main.setAlpha(1.0f);

            }
        });
    }

    public void UpdateHud(int hp, int armour, int eat, int money,int gunId,int ammo)
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if(hud_main == null) return;

                hpBar = hud_main.findViewById(R.id.progressBarHeart);
                armourBar = hud_main.findViewById(R.id.progressBarArmour);
                eatBar = hud_main.findViewById(R.id.progressBarEat);
                sedeBar = hud_main.findViewById(R.id.progressBarSede);
                sonoBar = hud_main.findViewById(R.id.progressBarSono);
                moneyText = hud_main.findViewById(R.id.money);
                hpText = hud_main.findViewById(R.id.hpText);
                armourText= hud_main.findViewById(R.id.Armourtext);

                setCircularStatusProgress(hpBar, hp);
                setCircularStatusProgress(armourBar, armour);
                setCircularStatusProgress(eatBar, eat);
                // Tampilkan semua 5 indikator HUD (darah, armour, makan, minum, tidur)
                if (sedeBar != null) {
                    if (sedeBar.getParent() instanceof View) {
                        ((View) sedeBar.getParent()).setVisibility(View.VISIBLE);
                    }
                    setCircularStatusProgress(sedeBar, 100);
                }
                if (sonoBar != null) {
                    if (sonoBar.getParent() instanceof View) {
                        ((View) sonoBar.getParent()).setVisibility(View.VISIBLE);
                    }
                    setCircularStatusProgress(sonoBar, 100);
                }

                String moneyStr = String.format(Locale.ITALY, "%,d", money);

                moneyText.setText(moneyStr);

                hpText.setText(Integer.toString(hp) + "%");
                armourText.setText(Integer.toString(armour) + "%");
                
                gunImg = hud_main.findViewById(R.id.gunImg);
                ammoText = hud_main.findViewById(R.id.ammo);

                //Fist Update
                View wepLayout = hud_main.findViewById(R.id.WeaponShowLayout);
                View fistView = hud_main.findViewById(R.id.Fist);
                if (wepLayout != null) {
                    wepLayout.setVisibility(isAnyModalOverlayVisible() ? View.INVISIBLE : View.VISIBLE);
                }
                if (fistView != null) {
                    fistView.setVisibility(gunId == 0 ? View.VISIBLE : View.GONE);
                }


                int resId = getResources().getIdentifier("weapon_" + gunId, "drawable", getPackageName());
                if (resId != 0) {
                    gunImg.setImageResource(resId);
                }
                ammoText.setText(Integer.toString(ammo));
                if (mWebViewOverlay != null) {
                    mWebViewOverlay.sendServerEvent("hud", "{\"hp\":" + hp + ",\"armour\":" + armour + ",\"eat\":" + eat + ",\"money\":" + money + ",\"gunId\":" + gunId + ",\"ammo\":" + ammo + "}");
                }
                if (!receivedNativeWeaponWheelSnapshot) {
                    updateWeaponWheelFallback(gunId, ammo);
                }

            }
        });
    }

    public void UpdateWeaponWheel(String weaponsJson)
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                receivedNativeWeaponWheelSnapshot = true;
                lastWeaponWheelJson = sanitizeWeaponWheelJson(weaponsJson);
                syncWeaponWheelPayload();
            }
        });
    }
    //API
    private String lerNomeDoPlayer() {
        try {
            File file = new File(getExternalFilesDir(null) + "/SAMP/settings.ini");
            if (file.exists()) {
                BufferedReader reader = new BufferedReader(new FileReader(file));
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.trim().startsWith("name")) {
                        String[] parts = line.split("=");
                        if (parts.length == 2) {
                            return parts[1].trim();
                        }
                    }
                }
                reader.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "Pemain"; // fallback se der erro
    }
    //WEBVIEW
    // Flag para verificar se a pÃ¡gina jÃ¡ foi carregada
    private boolean webcellcarregada = false;
    public void ShowCell() {
        showPhoneOverlay();
    }
    private void HideWebView(WebView WebView) {
        if (WebView.getVisibility() == View.VISIBLE) {
            WebView.setVisibility(View.GONE);
            Log.i("WebView", "WebView ocultada com sucesso.");
        } else {
            Log.i("WebView", "WebView jÃ¡ estava oculta.");
        }
    }
    @SuppressLint("SetJavaScriptEnabled")
    private void initializeRuntimeOverlays() {
        framewebcell = hud_main.findViewById(R.id.framewebcell);
        webcell = hud_main.findViewById(R.id.webcell);
        framewebInventory = hud_main.findViewById(R.id.framewebacess);
        webInventory = hud_main.findViewById(R.id.webacess);
        framewebMiniMap = hud_main.findViewById(R.id.framewebmap);
        webMiniMap = hud_main.findViewById(R.id.webmap);
        framewebWeaponWheel = hud_main.findViewById(R.id.framewebweaponwheel);
        webWeaponWheel = hud_main.findViewById(R.id.webweaponwheel);
        framewebshop = hud_main.findViewById(R.id.framewebshop);
        webshop = hud_main.findViewById(R.id.webshop);
        overlayBlurScrim = hud_main.findViewById(R.id.overlay_blur_scrim);
        runtimeOverlayBridge = new RuntimeOverlayBridge();

        if (USE_NATIVE_IMGUI_OVERLAYS) {
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            setOverlayBlurEnabledInternal(false);
            setNativeOverlayState(NATIVE_OVERLAY_NONE);
            return;
        }

        phoneOverlayConfigured = false;
        inventoryOverlayConfigured = false;
        mapOverlayConfigured = false;
        weaponWheelOverlayConfigured = false;
        shopOverlayConfigured = false;
        hidePhoneOverlayInternal();
        hideInventoryOverlayInternal();
        hideMapOverlayInternal();
        hideWeaponWheelOverlayInternal();
        setOverlayBlurEnabledInternal(false);
        schedulePhoneOverlayWarmup();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureRuntimeOverlay(WebView webView, String assetUrl) {
        if (webView == null) {
            return;
        }

        final String overlayName = PHONE_OVERLAY_URL.equals(assetUrl)
                ? "phone"
                : INVENTORY_OVERLAY_URL.equals(assetUrl)
                ? "inventory"
                : MAP_OVERLAY_URL.equals(assetUrl)
                ? "map"
                : WEAPON_WHEEL_OVERLAY_URL.equals(assetUrl) ? "weaponWheel"
                : SHOP_OVERLAY_URL.equals(assetUrl) ? "shop" : assetUrl;
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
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

        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setInitialScale(100);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setLongClickable(false);
        webView.setHapticFeedbackEnabled(false);
        webView.setOnLongClickListener(v -> true);
        webView.addJavascriptInterface(runtimeOverlayBridge, "Android");
        webView.addJavascriptInterface(runtimeOverlayBridge, "XyronBridge");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                if (VERBOSE_OVERLAY_LOGS) {
                    Log.d(
                            TAG,
                            "Overlay[" + overlayName + "] "
                                    + consoleMessage.message()
                                    + " @"
                                    + consoleMessage.sourceId()
                                    + ":"
                                    + consoleMessage.lineNumber()
                    );
                }
                return true;
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (VERBOSE_OVERLAY_LOGS) {
                    Log.d(TAG, "Overlay[" + overlayName + "] loaded " + url);
                }
                syncRuntimeOverlay(view);
                if (view == webWeaponWheel) {
                    syncWeaponWheelPayload();
                }
                if (view == webcell) {
                    webcellcarregada = true;
                    replayCachedPhonePackets();
                    if (pendingPhoneAppTarget != null && !pendingPhoneAppTarget.isEmpty()) {
                        final String target = pendingPhoneAppTarget;
                        pendingPhoneAppTarget = null;
                        evaluateOverlayJavascript(webcell, "window.XyronOpenApp&&window.XyronOpenApp(" + JSONObject.quote(target) + ");");
                    }
                }
                if (view == webshop && lastShopPacket != null) {
                    evaluateOverlayJavascript(webshop, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastShopPacket) + ");");
                }
                if (view == webMiniMap) {
                    pushFullMapInitState();
                }
            }
        });
        webView.loadUrl(assetUrl);
        webView.setLayerType(View.LAYER_TYPE_NONE, null);
    }

    private void syncRuntimeOverlay(WebView webView) {
        if (webView == null) {
            return;
        }
        webView.post(() -> webView.evaluateJavascript(
                "window.XyronHydrate && window.XyronHydrate();",
                null
        ));
    }

    private String sanitizeWeaponWheelJson(String weaponsJson) {
        if (weaponsJson == null) {
            return "[{\"id\":0,\"ammo\":0,\"current\":true}]";
        }
        String trimmed = weaponsJson.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            return trimmed;
        }
        return "[{\"id\":0,\"ammo\":0,\"current\":true}]";
    }

    private void updateWeaponWheelFallback(int gunId, int ammo) {
        int safeGunId = gunId >= 0 && gunId <= 46 ? gunId : 0;
        int safeAmmo = Math.max(0, ammo);
        if (safeGunId == 0) {
            lastWeaponWheelJson = "[{\"id\":0,\"ammo\":0,\"current\":true}]";
        } else {
            lastWeaponWheelJson = "[{\"id\":0,\"ammo\":0,\"current\":false},"
                    + "{\"id\":" + safeGunId
                    + ",\"ammo\":" + safeAmmo
                    + ",\"current\":true}]";
        }
        syncWeaponWheelPayload();
    }

    private void syncWeaponWheelPayload() {
        if (!weaponWheelOverlayConfigured || webWeaponWheel == null) {
            return;
        }
        String payload = sanitizeWeaponWheelJson(lastWeaponWheelJson);
        evaluateOverlayJavascript(
                webWeaponWheel,
                "window.NewsRpWeaponWheelSetInventory&&window.NewsRpWeaponWheelSetInventory("
                        + JSONObject.quote(payload)
                        + ");"
        );
    }

    private void replayCachedPhonePackets() {
        if (webcell == null || !phoneOverlayConfigured) return;
        String[] cached = new String[] {
                lastPhoneSyncPacket,
                lastBankPacket,
                lastTaxiPacket,
                lastTwitPacket,
                lastNearbyPacket,
                lastGpsPacket,
                lastDataSyncPacket,
                lastFactionSyncPacket
        };
        for (String pkt : cached) {
            if (pkt != null && !pkt.isEmpty()) {
                evaluateOverlayJavascript(
                        webcell,
                        "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(pkt) + ");"
                );
            }
        }
        if (lastIncomingAirdropPacket != null && !lastIncomingAirdropPacket.isEmpty()) {
            String ad = lastIncomingAirdropPacket;
            lastIncomingAirdropPacket = null;
            evaluateOverlayJavascript(
                    webcell,
                    "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(ad) + ");"
            );
        }
    }

    public void showPhoneOverlay() {
        showPhoneOverlayOnApp(null);
    }

    public void showPhoneOverlayOnApp(String appTarget) {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            runOnUiThread(() -> {
                hideHudSettingsPanel();
                hideInventoryOverlayInternal();
                hideMapOverlayInternal();
                hideWeaponWheelOverlayInternal();
                hideShopOverlayInternal();
                setNativeOverlayState(NATIVE_OVERLAY_PHONE);
                refreshRuntimeChrome();
            });
            return;
        }
        runOnUiThread(() -> {
            if (appTarget != null && !appTarget.isEmpty()) {
                pendingPhoneAppTarget = appTarget;
            }
            WebView overlay = ensureRuntimeOverlayConfigured("phone");
            if (framewebcell == null || overlay == null) {
                return;
            }
            hideHudSettingsPanel();
            hideInventoryOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            hideShopOverlayInternal();
            framewebcell.setAlpha(1.0f);
            framewebcell.bringToFront();
            framewebcell.setVisibility(View.VISIBLE);
            overlay.setVisibility(View.VISIBLE);
            updateRuntimeOverlayExecutionState();
            refreshRuntimeChrome();
            replayCachedPhonePackets();
            if (appTarget != null && !appTarget.isEmpty() && webcellcarregada) {
                pendingPhoneAppTarget = null;
                evaluateOverlayJavascript(
                        overlay,
                        "window.XyronOpenApp&&window.XyronOpenApp(" + JSONObject.quote(appTarget) + ");"
                );
            }
        });
    }

    public void showShopOverlay(String packetJson) {
        runOnUiThread(() -> {
            if (packetJson != null && !packetJson.isEmpty()) {
                lastShopPacket = packetJson;
            }
            WebView overlay = ensureRuntimeOverlayConfigured("shop");
            if (framewebshop == null || overlay == null) {
                return;
            }
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            framewebshop.bringToFront();
            framewebshop.setVisibility(View.VISIBLE);
            overlay.setVisibility(View.VISIBLE);
            updateRuntimeOverlayExecutionState();
            refreshRuntimeChrome();
            if (lastShopPacket != null) {
                evaluateOverlayJavascript(
                        overlay,
                        "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastShopPacket) + ");"
                );
            }
        });
    }

    public void showAuthOverlay(String packetJson) {
        if (packetJson != null && !packetJson.isEmpty()) {
            lastAuthPacket = packetJson;
        }
        authOverlayPending = true;
        Log.i(TAG, "showAuthOverlay called hasPacket=" + (lastAuthPacket != null));
        runOnUiThread(() -> {
            hideLoadingScreen();
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideShopOverlayInternal();
            hideBankOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            if (runtimeOverlayBridge == null) {
                runtimeOverlayBridge = new RuntimeOverlayBridge();
            }
            if (webAuth == null) {
                webAuth = new WebView(this);
                android.webkit.WebSettings ws = webAuth.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(true);
                ws.setAllowFileAccess(true);
                ws.setAllowFileAccessFromFileURLs(true);
                webAuth.setBackgroundColor(Color.parseColor("#020617"));
                webAuth.setWebChromeClient(new android.webkit.WebChromeClient());
                webAuth.addJavascriptInterface(runtimeOverlayBridge, "Android");
                webAuth.addJavascriptInterface(runtimeOverlayBridge, "XyronBridge");
                webAuth.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        if (lastAuthPacket != null) {
                            evaluateOverlayJavascript(
                                    view,
                                    "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastAuthPacket) + ");"
                            );
                        }
                    }
                });
                android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );
                addContentView(webAuth, lp);
                webAuth.loadUrl("file:///android_asset/interfaces/auth/index.html");
            }
            webAuth.setAlpha(1.0f);
            webAuth.setVisibility(View.VISIBLE);
            webAuth.setElevation(2000f);
            webAuth.setFocusable(true);
            webAuth.setFocusableInTouchMode(true);
            webAuth.bringToFront();
            webAuth.requestFocus();
            refreshRuntimeChrome();
            if (lastAuthPacket != null) {
                evaluateOverlayJavascript(
                        webAuth,
                        "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastAuthPacket) + ");"
                );
            }
        });
    }

    public void hideAuthOverlay() {
        authOverlayPending = false;
        runOnUiThread(() -> {
            if (webAuth != null) {
                webAuth.setVisibility(View.GONE);
            }
            if (hud_main != null) {
                hud_main.setAlpha(1.0f);
                hud_main.setVisibility(iShowHud == 1 ? View.VISIBLE : View.GONE);
            }
            refreshRuntimeChrome();
        });
    }

    private boolean isAuthOverlayVisible() {
        return webAuth != null && webAuth.getVisibility() == View.VISIBLE;
    }

    public void showBankOverlay() {
        runOnUiThread(() -> {
            if (hud_main == null) return;
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideShopOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            hideAurionOverlayInternal();
            if (webBank == null) {
                webBank = new WebView(this);
                android.webkit.WebSettings ws = webBank.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(true);
                ws.setAllowFileAccess(true);
                ws.setAllowFileAccessFromFileURLs(true);
                webBank.setBackgroundColor(Color.TRANSPARENT);
                webBank.addJavascriptInterface(runtimeOverlayBridge, "Android");
                webBank.addJavascriptInterface(runtimeOverlayBridge, "XyronBridge");
                webBank.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        if (lastBankPacket != null) {
                            evaluateOverlayJavascript(view, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastBankPacket) + ");");
                        }
                        if (lastAtmPacket != null) {
                            evaluateOverlayJavascript(view, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastAtmPacket) + ");");
                        }
                    }
                });
                ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );
                hud_main.addView(webBank, lp);
                webBank.loadUrl(BANK_OVERLAY_URL);
            }
            bankOverlayVisible = true;
            webBank.setVisibility(View.VISIBLE);
            webBank.setElevation(900f);
            webBank.bringToFront();
            refreshRuntimeChrome();
            if (lastBankPacket != null) {
                evaluateOverlayJavascript(webBank, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastBankPacket) + ");");
            }
            if (lastAtmPacket != null) {
                evaluateOverlayJavascript(webBank, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastAtmPacket) + ");");
            }
        });
    }

    private void hideBankOverlayInternal() {
        bankOverlayVisible = false;
        if (webBank != null) {
            webBank.setVisibility(View.GONE);
        }
        refreshRuntimeChrome();
    }

    public void showAurionOverlay(String packetJson) {
        if (packetJson != null && !packetJson.isEmpty()) {
            lastAurionPacket = packetJson;
        }
        runOnUiThread(() -> {
            if (hud_main == null) return;
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideShopOverlayInternal();
            hideBankOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            if (webAurion == null) {
                webAurion = new WebView(this);
                android.webkit.WebSettings ws = webAurion.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(true);
                ws.setAllowFileAccess(true);
                ws.setAllowContentAccess(true);
                ws.setAllowFileAccessFromFileURLs(true);
                ws.setAllowUniversalAccessFromFileURLs(true);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    ws.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
                }
                webAurion.setBackgroundColor(Color.TRANSPARENT);
                webAurion.addJavascriptInterface(runtimeOverlayBridge, "Android");
                webAurion.addJavascriptInterface(runtimeOverlayBridge, "XyronBridge");
                webAurion.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        if (lastAurionPacket != null) {
                            evaluateOverlayJavascript(view, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastAurionPacket) + ");");
                        }
                    }
                });
                ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );
                hud_main.addView(webAurion, lp);
                webAurion.loadUrl(AURION_OVERLAY_URL);
            }
            aurionOverlayVisible = true;
            webAurion.setVisibility(View.VISIBLE);
            webAurion.setElevation(920f);
            webAurion.bringToFront();
            refreshRuntimeChrome();
            if (lastAurionPacket != null) {
                evaluateOverlayJavascript(webAurion, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastAurionPacket) + ");");
            }
        });
    }

    private void hideAurionOverlayInternal() {
        aurionOverlayVisible = false;
        if (webAurion != null) {
            webAurion.setVisibility(View.GONE);
        }
        refreshRuntimeChrome();
    }

    private void pushFullMapInitState() {
        if (webMiniMap == null) return;
        try {
            JSONObject initObj = new JSONObject();
            initObj.put("x", fullMapPlayerX);
            initObj.put("y", fullMapPlayerY);
            initObj.put("isAdmin", playerIsAdminCached);
            initObj.put("mode", "full");
            evaluateOverlayJavascript(
                    webMiniMap,
                    "window.XyronMapInit&&window.XyronMapInit(" + initObj.toString() + ");"
            );
            if (lastGpsPacket != null) {
                evaluateOverlayJavascript(
                        webMiniMap,
                        "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(lastGpsPacket) + ");"
                );
            }
        } catch (Throwable ignored) {}
    }

    public void showFullMapOverlay(float px, float py) {
        runOnUiThread(() -> {
            fullMapPlayerX = px;
            fullMapPlayerY = py;
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideShopOverlayInternal();
            hideBankOverlayInternal();
            hideWeaponWheelOverlayInternal();
            WebView overlay = ensureRuntimeOverlayConfigured("map");
            if (framewebMiniMap == null || overlay == null) return;
            ViewGroup.LayoutParams rawLp = framewebMiniMap.getLayoutParams();
            if (rawLp instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) {
                androidx.constraintlayout.widget.ConstraintLayout.LayoutParams clp =
                        (androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) rawLp;
                clp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                clp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                clp.setMargins(0, 0, 0, 0);
                clp.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
                clp.bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
                clp.startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
                clp.endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
                framewebMiniMap.setLayoutParams(clp);
            }
            fullMapOverlayActive = true;
            framewebMiniMap.setVisibility(View.VISIBLE);
            overlay.setVisibility(View.VISIBLE);
            framewebMiniMap.bringToFront();
            updateRuntimeOverlayExecutionState();
            refreshRuntimeChrome();
            pushFullMapInitState();
        });
    }

    public void hideShopOverlay() {
        runOnUiThread(this::hideShopOverlayInternal);
    }

    public void hidePhoneOverlay() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            runOnUiThread(() -> {
                if (getNativeOverlayState() == NATIVE_OVERLAY_PHONE) {
                    setNativeOverlayState(NATIVE_OVERLAY_NONE);
                }
                refreshRuntimeChrome();
            });
            return;
        }
        runOnUiThread(this::hidePhoneOverlayInternal);
    }

    public void showInventoryOverlay() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            runOnUiThread(() -> {
                hideHudSettingsPanel();
                hidePhoneOverlayInternal();
                hideMapOverlayInternal();
                hideWeaponWheelOverlayInternal();
                setNativeOverlayState(NATIVE_OVERLAY_INVENTORY);
                refreshRuntimeChrome();
            });
            return;
        }
        runOnUiThread(() -> {
            WebView overlay = ensureRuntimeOverlayConfigured("inventory");
            if (framewebInventory == null || overlay == null) {
                return;
            }
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideMapOverlayInternal();
            hideWeaponWheelOverlayInternal();
            framewebInventory.bringToFront();
            framewebInventory.setVisibility(View.VISIBLE);
            overlay.setVisibility(View.VISIBLE);
            updateRuntimeOverlayExecutionState();
            refreshRuntimeChrome();
            sendCustomPacketSafe(2, "{}");
            if (lastInventorySyncPacket != null) {
                overlay.evaluateJavascript(
                        "window.XyronOnServerPacket&&window.XyronOnServerPacket("
                                + JSONObject.quote(lastInventorySyncPacket) + ");",
                        null
                );
            }
            overlay.evaluateJavascript(
                    "window.XyronInventoryOpened&&window.XyronInventoryOpened();",
                    null
            );
        });
    }

    public void hideInventoryOverlay() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            runOnUiThread(() -> {
                if (getNativeOverlayState() == NATIVE_OVERLAY_INVENTORY) {
                    setNativeOverlayState(NATIVE_OVERLAY_NONE);
                }
                refreshRuntimeChrome();
            });
            return;
        }
        runOnUiThread(this::hideInventoryOverlayInternal);
    }

    public void toggleWeaponWheelOverlay() {
        if (isWeaponWheelOverlayVisible()) {
            hideWeaponWheelOverlay();
        } else {
            showWeaponWheelOverlay();
        }
    }

    public void showWeaponWheelOverlay() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            return;
        }
        runOnUiThread(() -> {
            WebView overlay = ensureRuntimeOverlayConfigured("weaponWheel");
            if (framewebWeaponWheel == null || overlay == null) {
                Toast.makeText(this, "Roda senjata tidak tersedia.", Toast.LENGTH_SHORT).show();
                return;
            }
            hideHudSettingsPanel();
            hidePhoneOverlayInternal();
            hideInventoryOverlayInternal();
            hideMapOverlayInternal();
            if (RadialMenu.menuVisible && mRadialMenu != null) {
                mRadialMenu.hide();
            }
            if (Radinho.radinhoVisible && mRadinho != null) {
                mRadinho.hide();
            }
            framewebWeaponWheel.bringToFront();
            framewebWeaponWheel.setVisibility(View.VISIBLE);
            overlay.setVisibility(View.VISIBLE);
            syncWeaponWheelPayload();
            updateRuntimeOverlayExecutionState();
            refreshRuntimeChrome();
            hideSystemUI();
        });
    }

    public void hideWeaponWheelOverlay() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            return;
        }
        runOnUiThread(this::hideWeaponWheelOverlayInternal);
    }

    private void hidePhoneOverlayInternal() {
        if (cameraFullscreenActive) {
            cameraFullscreenActive = false;
            try { setPhoneCameraMode(0, 1.0f, 0.0f, 0.0f); } catch (UnsatisfiedLinkError ignored) {}
            if (hud_main != null) {
                View mRow = hud_main.findViewById(R.id.hud_money_row);
                if (mRow != null) mRow.setVisibility(View.VISIBLE);
            }
            showMapOverlayInternal();
        }
        setPhoneOverlayHiddenState(phoneOverlayConfigured ? View.INVISIBLE : View.GONE);
        updateRuntimeOverlayExecutionState();
        refreshRuntimeChrome();
    }

    private void hideInventoryOverlayInternal() {
        setInventoryOverlayHiddenState(inventoryOverlayConfigured ? View.INVISIBLE : View.GONE);
        updateRuntimeOverlayExecutionState();
        refreshRuntimeChrome();
    }

    private void hideWeaponWheelOverlayInternal() {
        setWeaponWheelOverlayHiddenState(weaponWheelOverlayConfigured ? View.INVISIBLE : View.GONE);
        updateRuntimeOverlayExecutionState();
        refreshRuntimeChrome();
    }

    private void hideShopOverlayInternal() {
        setShopOverlayHiddenState(shopOverlayConfigured ? View.INVISIBLE : View.GONE);
        updateRuntimeOverlayExecutionState();
        refreshRuntimeChrome();
    }

    private boolean isPhoneOverlayVisible() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            return getNativeOverlayState() == NATIVE_OVERLAY_PHONE;
        }
        return framewebcell != null && framewebcell.getVisibility() == View.VISIBLE;
    }

    private boolean isInventoryOverlayVisible() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            return getNativeOverlayState() == NATIVE_OVERLAY_INVENTORY;
        }
        return framewebInventory != null && framewebInventory.getVisibility() == View.VISIBLE;
    }

    private boolean isWeaponWheelOverlayVisible() {
        return !USE_NATIVE_IMGUI_OVERLAYS
                && framewebWeaponWheel != null
                && framewebWeaponWheel.getVisibility() == View.VISIBLE;
    }

    private boolean isShopOverlayVisible() {
        return !USE_NATIVE_IMGUI_OVERLAYS
                && framewebshop != null
                && framewebshop.getVisibility() == View.VISIBLE;
    }

    private boolean isLegacyCreatorVisible() { return false; }

    private boolean handleRuntimeBack() {
        if (mKeyboard != null && mKeyboard.isShowing()) {
            try {
                CancelChatInput();
            } catch (UnsatisfiedLinkError ignored) {
                hideKeyboard();
            }
            return true;
        }
        if (isHudSettingsVisible()) {
            hideHudSettingsPanel();
            return true;
        }
        if (isPhoneOverlayVisible()) {
            hidePhoneOverlay();
            return true;
        }
        if (isInventoryOverlayVisible()) {
            hideInventoryOverlay();
            return true;
        }
        if (isWeaponWheelOverlayVisible()) {
            hideWeaponWheelOverlay();
            return true;
        }
        if (isShopOverlayVisible()) {
            hideShopOverlay();
            return true;
        }
        if (aurionOverlayVisible) {
            if (webAurion != null) {
                evaluateOverlayJavascript(webAurion, "window.XyronCloseAurionHost&&window.XyronCloseAurionHost();");
            } else {
                hideAurionOverlayInternal();
            }
            return true;
        }
        if (bankOverlayVisible) {
            hideBankOverlayInternal();
            sendCustomPacketSafe(16, "{\"act\":\"close_session\"}");
            return true;
        }
        if (fullMapOverlayActive) {
            hideMapOverlayInternal();
            return true;
        }
        if (RadialMenu.menuVisible) {
            mRadialMenu.hide();
            return true;
        }
        if (Radinho.radinhoVisible) {
            mRadinho.hide();
            return true;
        }
        return false;
    }

    private void destroyRuntimeOverlays() {
        if (USE_NATIVE_IMGUI_OVERLAYS) {
            setNativeOverlayState(NATIVE_OVERLAY_NONE);
            return;
        }
        destroyWebView(webcell);
        destroyWebView(webInventory);
        destroyWebView(webMiniMap);
        destroyWebView(webWeaponWheel);
        destroyWebView(webshop);
        destroyWebView(webBank);
        destroyWebView(webAurion);
    }

    private void destroyWebView(WebView webView) {
        if (webView == null) {
            return;
        }
        webView.removeJavascriptInterface("Android");
        webView.loadUrl("about:blank");
        webView.stopLoading();
        webView.destroy();
    }

    private void dispatchRuntimeCommand(String command) {
        if (command == null) {
            return;
        }
        String sanitized = command.trim();
        if (sanitized.isEmpty()) {
            return;
        }
        if (handleLocalRuntimeCommand(sanitized)) {
            return;
        }
        sendCommandV(sanitized.getBytes(StandardCharsets.UTF_8));
    }

    private boolean handleLocalRuntimeCommand(String command) {
        if (command == null) {
            return false;
        }
        String sanitized = command.trim();
        if (sanitized.isEmpty()) {
            return false;
        }

        String normalized = sanitized.toLowerCase(Locale.US);
        if ("/criarpickup".equals(normalized)
                || normalized.startsWith("/criarpickup ")
                || "/pickupstudio".equals(normalized)) {
            runOnUiThread(this::openLegacyCreatorDisabled);
            return true;
        }
        return false;
    }

    private void openLegacyCreatorDisabled() {
        hideKeyboard();
        hidePhoneOverlay();
        hideInventoryOverlay();
        hideWeaponWheelOverlay();
        hideMapOverlayInternal();
        hideSystemUI();
    }

    private String getSelectedServerName() {
        ServerConfigManager.ServerOption option = ServerConfigManager.getSelectedServer(this);
        return option.name;
    }

    private String getSelectedServerAddress() {
        ServerConfigManager.ServerOption option = ServerConfigManager.getSelectedServer(this);
        return option.getAddress();
    }

    private boolean isAnyModalOverlayVisible() {
        return fullMapOverlayActive
                || bankOverlayVisible
                || aurionOverlayVisible
                || isAuthOverlayVisible()
                || isPhoneOverlayVisible()
                || isInventoryOverlayVisible()
                || isWeaponWheelOverlayVisible()
                || isShopOverlayVisible()
                || isLegacyCreatorVisible()
                || isHudSettingsVisible();
    }

    private void showMapOverlayInternal() {
        if (!fullMapOverlayActive) {
            hideMapOverlayInternal();
        }
    }

    private void hideMapOverlayInternal() {
        boolean wasActive = fullMapOverlayActive;
        fullMapOverlayActive = false;
        if (framewebMiniMap != null) {
            framewebMiniMap.setVisibility(View.GONE);
        }
        if (webMiniMap != null) {
            webMiniMap.setVisibility(View.GONE);
        }
        updateRuntimeOverlayExecutionState();
        if (wasActive) {
            refreshRuntimeChrome();
        }
    }

    private void refreshRuntimeChrome() {
        boolean modalVisible = isAnyModalOverlayVisible();
        boolean authVisible = isAuthOverlayVisible();
        boolean hudChildOverlayVisible = fullMapOverlayActive
                || bankOverlayVisible
                || isPhoneOverlayVisible()
                || isInventoryOverlayVisible()
                || isWeaponWheelOverlayVisible()
                || isShopOverlayVisible()
                || isHudSettingsVisible();
        setOverlayBlurEnabledInternal(modalVisible);
        if (hud_main != null) {
            hud_main.setAlpha(1.0f);
            if (authVisible) {
                hud_main.setVisibility(View.GONE);
            } else if (hudChildOverlayVisible) {
                hud_main.setVisibility(View.VISIBLE);
            } else if (iShowHud == 1) {
                hud_main.setVisibility(View.VISIBLE);
            } else {
                hud_main.setVisibility(View.GONE);
            }
            // Hide/restore only non-overlay HUD controls when a modal inside hud_main is open
            for (int i = 0; i < hud_main.getChildCount(); i++) {
                View child = hud_main.getChildAt(i);
                if (child == null) continue;
                boolean isOverlayChild = child == framewebcell
                        || child == framewebInventory
                        || child == framewebMiniMap
                        || child == framewebWeaponWheel
                        || child == framewebshop
                        || child == webBank
                        || child == webAurion
                        || child == webAuth
                        || child == overlayBlurScrim
                        || child.getId() == R.id.hud_settings_panel;
                if (isOverlayChild) continue;
                if (hudChildOverlayVisible || authVisible) {
                    if (child.getVisibility() == View.VISIBLE) {
                        child.setTag(R.id.hud, Boolean.TRUE);
                        child.setVisibility(View.INVISIBLE);
                    }
                } else if (Boolean.TRUE.equals(child.getTag(R.id.hud))) {
                    child.setTag(R.id.hud, null);
                    child.setVisibility(View.VISIBLE);
                }
            }
        }
        if (authVisible && webAuth != null) {
            webAuth.setAlpha(1.0f);
            webAuth.setVisibility(View.VISIBLE);
            webAuth.bringToFront();
        }
        if (!fullMapOverlayActive) {
            if (framewebMiniMap != null) framewebMiniMap.setVisibility(View.GONE);
            if (webMiniMap != null) webMiniMap.setVisibility(View.GONE);
        }
    }

    private void openNativePauseMenu() {
        try {
            setAllowNextNativePauseMenu(true);
            pauseEvent();
        } catch (UnsatisfiedLinkError error) {
            Log.e(TAG, "Gagal membuka menu bawaan.", error);
        }
    }

    private void requestNativeGameplayResume() {
        try {
            setAllowNextNativePauseMenu(false);
            forceEndNativeUserPause();
            resumeEvent();
        } catch (UnsatisfiedLinkError error) {
            Log.e(TAG, "Gagal melanjutkan permainan.", error);
        }
        hideSystemUI();
    }

    private void openSafeHudSettings() {
        if (isHudSettingsVisible()) {
            hideHudSettingsPanel();
            return;
        }
        showHudSettingsPanel();
    }

    private void openNativeGameSettings() {
        openNativePauseMenu();
        uiHandler.postDelayed(
                () -> performNativeMenuTap(
                        NATIVE_MENU_SETTINGS_X_RATIO,
                        NATIVE_MENU_SETTINGS_Y_RATIO
                ),
                NATIVE_SETTINGS_FIRST_TAP_DELAY_MS
        );
        uiHandler.postDelayed(
                () -> performNativeMenuTap(
                        NATIVE_MENU_SETTINGS_X_RATIO,
                        NATIVE_MENU_SETTINGS_Y_RATIO
                ),
                NATIVE_SETTINGS_SECOND_TAP_DELAY_MS
        );
    }

    private void performNativeMenuTap(float xRatio, float yRatio) {
        View decorView = getWindow() != null ? getWindow().getDecorView() : null;
        if (decorView == null) {
            Log.w(TAG, "performNativeMenuTap ignored: decorView null");
            return;
        }

        int width = decorView.getWidth();
        int height = decorView.getHeight();
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "performNativeMenuTap ignored: invalid bounds " + width + "x" + height);
            return;
        }

        float x = width * xRatio;
        float y = height * yRatio;
        if (injectTouchWithInputManager(x, y)) {
            return;
        }
        try {
            sendSyntheticNativeTouch(Math.round(x), Math.round(y));
            return;
        } catch (UnsatisfiedLinkError error) {
            Log.e(TAG, "Gagal mengirim sentuhan ke game.", error);
        }
        Log.i(TAG, "performNativeMenuTap x=" + x + " y=" + y + " size=" + width + "x" + height);
        Thread injectorThread = new Thread(() -> {
            long downTime = SystemClock.uptimeMillis();
            MotionEvent downEvent = MotionEvent.obtain(
                    downTime,
                    downTime,
                    MotionEvent.ACTION_DOWN,
                    x,
                    y,
                    0
            );
            MotionEvent upEvent = MotionEvent.obtain(
                    downTime,
                    downTime + 24L,
                    MotionEvent.ACTION_UP,
                    x,
                    y,
                    0
            );
            downEvent.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            upEvent.setSource(InputDevice.SOURCE_TOUCHSCREEN);

            try {
                Instrumentation instrumentation = new Instrumentation();
                instrumentation.sendPointerSync(downEvent);
                instrumentation.sendPointerSync(upEvent);
            } catch (RuntimeException error) {
                Log.e(TAG, "Gagal memproses sentuhan ke game.", error);
            } finally {
                downEvent.recycle();
                upEvent.recycle();
            }
        }, "xyron-native-menu-tap");
        injectorThread.start();
    }

    private boolean injectTouchWithInputManager(float x, float y) {
        try {
            InputManager inputManager = (InputManager) getSystemService(INPUT_SERVICE);
            if (inputManager == null) {
                return false;
            }

            Method injectMethod = InputManager.class.getMethod(
                    "injectInputEvent",
                    android.view.InputEvent.class,
                    int.class
            );
            injectMethod.setAccessible(true);

            long downTime = SystemClock.uptimeMillis();
            MotionEvent downEvent = MotionEvent.obtain(
                    downTime,
                    downTime,
                    MotionEvent.ACTION_DOWN,
                    x,
                    y,
                    0
            );
            MotionEvent upEvent = MotionEvent.obtain(
                    downTime,
                    downTime + 24L,
                    MotionEvent.ACTION_UP,
                    x,
                    y,
                    0
            );
            downEvent.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            upEvent.setSource(InputDevice.SOURCE_TOUCHSCREEN);

            boolean injectedDown;
            boolean injectedUp;
            try {
                injectedDown = (boolean) injectMethod.invoke(inputManager, downEvent, 0);
                injectedUp = (boolean) injectMethod.invoke(inputManager, upEvent, 0);
            } finally {
                downEvent.recycle();
                upEvent.recycle();
            }

            return injectedDown && injectedUp;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean shouldIgnoreTransientFocusLoss() {
        return !isFinishing()
                && !isChangingConfigurations()
                && !isLegacyCreatorVisible()
                && !isPhoneOverlayVisible()
                && !isInventoryOverlayVisible()
                && !isShopOverlayVisible()
                && !RadialMenu.menuVisible
                && !Radinho.radinhoVisible;
    }

    private boolean shouldHandleSystemUiMapMenu() {
        return !isFinishing()
                && !isChangingConfigurations()
                && !isLegacyCreatorVisible()
                && !isPhoneOverlayVisible()
                && !isInventoryOverlayVisible()
                && !isShopOverlayVisible()
                && !RadialMenu.menuVisible
                && !Radinho.radinhoVisible;
    }

    private boolean shouldSuppressAutomaticPauseMenu() {
        return shouldHandleSystemUiMapMenu();
    }

    private boolean shouldAutoDismissNativeMenu() {
        return !isFinishing() && !isChangingConfigurations();
    }

    @Override
    protected boolean shouldDispatchAutomaticPauseResume() {
        return !suppressAutomaticNativePauseResume;
    }

    private void scheduleAutomaticPauseResumeSuppressionRelease() {
        uiHandler.removeCallbacks(clearAutomaticPauseResumeSuppressionRunnable);
        uiHandler.postDelayed(
                clearAutomaticPauseResumeSuppressionRunnable,
                AUTOMATIC_PAUSE_RESUME_SUPPRESSION_RELEASE_DELAY_MS
        );
    }

    private void scheduleBackgroundMenuDismissSequence() {
        if (!pendingBackgroundMenuDismiss) {
            Log.i(TAG, "scheduleBackgroundMenuDismissSequence skipped: pending=false");
            return;
        }
        uiHandler.removeCallbacks(dismissMenuAfterBackgroundRunnable);
        backgroundMenuDismissStep = 0;
        Log.i(TAG, "scheduleBackgroundMenuDismissSequence start");
        uiHandler.postDelayed(
                dismissMenuAfterBackgroundRunnable,
                NATIVE_MENU_RESUME_AFTER_BACKGROUND_DELAYS_MS[0]
        );
    }

    private void setOverlayBlurEnabledInternal(boolean enabled) {
        if (overlayBlurScrim != null) {
            overlayBlurScrim.setVisibility(View.GONE);
            overlayBlurScrim.setAlpha(0.0f);
        }

        ViewGroup contentRoot = findViewById(android.R.id.content);
        if (contentRoot == null) {
            return;
        }

        for (int i = 0; i < contentRoot.getChildCount(); i += 1) {
            View child = contentRoot.getChildAt(i);
            if (child == null || child == hud_main) {
                continue;
            }
            if (child.getAlpha() != 1.0f) {
                child.setAlpha(1.0f);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                child.setRenderEffect(null);
            }
        }
    }

    private String extractHostFromAddress(String address) {
        if (address == null) {
            return "";
        }
        String value = address.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (value.contains("://")) {
            try {
                return new java.net.URI(value).getHost();
            } catch (Exception error) {
                return "";
            }
        }
        int colonIndex = value.indexOf(':');
        if (colonIndex > 0) {
            return value.substring(0, colonIndex);
        }
        return value;
    }

    private String buildRuntimeConfigJson() {
        JSONObject root = new JSONObject();
        try {
            root.put("playerName", lerNomeDoPlayer());
            root.put("serverName", getSelectedServerName());
            root.put("serverAddress", getSelectedServerAddress());

            JSONObject live = new JSONObject();
            live.put("enabled", false);
            live.put("port", 8766);
            live.put("path", "/live");
            live.put("reconnectMs", 1800);
            live.put("previewUrl", "ws://127.0.0.1:8766/live");

            String host = extractHostFromAddress(getSelectedServerAddress());
            if (!host.isEmpty()) {
                live.put("runtimeUrl", "ws://" + host + ":8766/live");
            }

            JSONObject cdn = new JSONObject();
            cdn.put("enabled", true);
            cdn.put("baseUrl", "https://raw.githubusercontent.com/qbcore-framework/qb-inventory/main/html");

            JSONObject performance = new JSONObject();
            performance.put("lowRam", runtimeLowRamMode);

            root.put("liveReload", live);
            root.put("cdn", cdn);
            root.put("performance", performance);
        } catch (JSONException error) {
            Log.e(TAG, "Runtime config JSON failed", error);
        }
        return root.toString();
    }

    private boolean detectLowRamMode() {
        ActivityManager activityManager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (activityManager == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT && activityManager.isLowRamDevice()) {
            return true;
        }
        return activityManager.getMemoryClass() <= 192;
    }

    private void setPhoneOverlayHiddenState(int visibility) {
        if (framewebcell != null) {
            framewebcell.setVisibility(visibility);
        }
        if (webcell != null) {
            webcell.setVisibility(visibility);
        }
    }

    private void setInventoryOverlayHiddenState(int visibility) {
        if (framewebInventory != null) {
            framewebInventory.setVisibility(visibility);
        }
        if (webInventory != null) {
            webInventory.setVisibility(visibility);
        }
    }

    private void setWeaponWheelOverlayHiddenState(int visibility) {
        if (framewebWeaponWheel != null) {
            framewebWeaponWheel.setVisibility(visibility);
        }
        if (webWeaponWheel != null) {
            webWeaponWheel.setVisibility(visibility);
        }
    }

    private void setShopOverlayHiddenState(int visibility) {
        if (framewebshop != null) {
            framewebshop.setVisibility(visibility);
        }
        if (webshop != null) {
            webshop.setVisibility(visibility);
        }
    }

    private void schedulePhoneOverlayWarmup() {
        if (USE_NATIVE_IMGUI_OVERLAYS || phoneOverlayConfigured || handler == null) {
            return;
        }

        if (phoneOverlayWarmupRunnable == null) {
            phoneOverlayWarmupRunnable = () -> {
                if (phoneOverlayConfigured) {
                    return;
                }
                WebView overlay = ensureRuntimeOverlayConfigured("phone");
                if (overlay == null) {
                    return;
                }
                syncRuntimeOverlay(overlay);
                setPhoneOverlayHiddenState(View.INVISIBLE);
                updateRuntimeOverlayExecutionState();
            };
        }

        handler.removeCallbacks(phoneOverlayWarmupRunnable);
        handler.postDelayed(
                phoneOverlayWarmupRunnable,
                runtimeLowRamMode ? PHONE_OVERLAY_WARMUP_LOW_RAM_DELAY_MS : PHONE_OVERLAY_WARMUP_DELAY_MS
        );
    }

    private void scheduleInventoryOverlayWarmup() {
        if (USE_NATIVE_IMGUI_OVERLAYS || inventoryOverlayConfigured || handler == null) {
            return;
        }

        if (inventoryOverlayWarmupRunnable == null) {
            inventoryOverlayWarmupRunnable = () -> {
                if (inventoryOverlayConfigured || iShowHud != 1) {
                    return;
                }
                WebView overlay = ensureRuntimeOverlayConfigured("inventory");
                if (overlay == null) {
                    return;
                }
                syncRuntimeOverlay(overlay);
                setInventoryOverlayHiddenState(View.INVISIBLE);
                updateRuntimeOverlayExecutionState();
            };
        }

        handler.removeCallbacks(inventoryOverlayWarmupRunnable);
        handler.postDelayed(
                inventoryOverlayWarmupRunnable,
                runtimeLowRamMode ? INVENTORY_OVERLAY_LOW_RAM_DELAY_MS : INVENTORY_OVERLAY_WARMUP_DELAY_MS
        );
    }

    private void cancelOverlayWarmups() {
        if (handler == null) {
            return;
        }
        if (phoneOverlayWarmupRunnable != null) {
            handler.removeCallbacks(phoneOverlayWarmupRunnable);
        }
        if (inventoryOverlayWarmupRunnable != null) {
            handler.removeCallbacks(inventoryOverlayWarmupRunnable);
        }
    }

    private WebView ensureRuntimeOverlayConfigured(String overlayName) {
        if ("phone".equalsIgnoreCase(overlayName)) {
            if (!phoneOverlayConfigured && webcell != null) {
                configureRuntimeOverlay(webcell, PHONE_OVERLAY_URL);
                phoneOverlayConfigured = true;
            }
            return webcell;
        }

        if ("inventory".equalsIgnoreCase(overlayName)) {
            if (!inventoryOverlayConfigured && webInventory != null) {
                configureRuntimeOverlay(webInventory, INVENTORY_OVERLAY_URL);
                inventoryOverlayConfigured = true;
            }
            return webInventory;
        }

        if ("map".equalsIgnoreCase(overlayName)) {
            if (!mapOverlayConfigured && webMiniMap != null) {
                configureRuntimeOverlay(webMiniMap, MAP_OVERLAY_URL);
                mapOverlayConfigured = true;
            }
            return webMiniMap;
        }

        if ("weaponWheel".equalsIgnoreCase(overlayName)) {
            if (!weaponWheelOverlayConfigured && webWeaponWheel != null) {
                configureRuntimeOverlay(webWeaponWheel, WEAPON_WHEEL_OVERLAY_URL);
                weaponWheelOverlayConfigured = true;
            }
            return webWeaponWheel;
        }
        if ("shop".equalsIgnoreCase(overlayName)) {
            if (!shopOverlayConfigured && webshop != null) {
                configureRuntimeOverlay(webshop, SHOP_OVERLAY_URL);
                shopOverlayConfigured = true;
            }
            return webshop;
        }

        return null;
    }

    private void setRuntimeOverlayActive(WebView webView, boolean active) {
        if (webView == null) {
            return;
        }

        boolean keepHot = !active && shouldKeepOverlayHot(webView);
        evaluateOverlayJavascript(
                webView,
                "(function(d){if(!d||!d.documentElement){return;}d.documentElement.dataset.xyronVisible="
                        + (active ? "'1'" : "'0'")
                        + ";window.XyronOverlayVisibilityChanged&&window.XyronOverlayVisibilityChanged("
                        + (active ? "true" : "false")
                        + ");})(document);"
        );

        if (active || keepHot) {
            webView.onResume();
            webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        } else {
            webView.onPause();
            webView.clearFocus();
            webView.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    private boolean shouldKeepOverlayHot(WebView webView) {
        return !runtimeLowRamMode && webView == webcell && phoneOverlayConfigured && iShowHud == 1;
    }

    private void updateRuntimeOverlayExecutionState() {
        if (phoneOverlayConfigured) {
            setRuntimeOverlayActive(
                    webcell,
                    framewebcell != null
                            && framewebcell.getVisibility() == View.VISIBLE
                            && webcell != null
                            && webcell.getVisibility() == View.VISIBLE
            );
        }

        if (inventoryOverlayConfigured) {
            setRuntimeOverlayActive(
                    webInventory,
                    framewebInventory != null
                            && framewebInventory.getVisibility() == View.VISIBLE
                            && webInventory != null
                            && webInventory.getVisibility() == View.VISIBLE
            );
        }

        if (mapOverlayConfigured) {
            setRuntimeOverlayActive(
                    webMiniMap,
                    framewebMiniMap != null
                            && framewebMiniMap.getVisibility() == View.VISIBLE
                            && webMiniMap != null
                            && webMiniMap.getVisibility() == View.VISIBLE
            );
        }

        if (weaponWheelOverlayConfigured) {
            setRuntimeOverlayActive(
                    webWeaponWheel,
                    framewebWeaponWheel != null
                            && framewebWeaponWheel.getVisibility() == View.VISIBLE
                            && webWeaponWheel != null
                            && webWeaponWheel.getVisibility() == View.VISIBLE
            );
        }
        if (shopOverlayConfigured) {
            setRuntimeOverlayActive(
                    webshop,
                    framewebshop != null
                            && framewebshop.getVisibility() == View.VISIBLE
                            && webshop != null
                            && webshop.getVisibility() == View.VISIBLE
            );
        }
    }

    private WebView resolveOverlayWebView(String overlayName) {
        if ("inventory".equalsIgnoreCase(overlayName)) {
            return ensureRuntimeOverlayConfigured("inventory");
        }
        if ("weaponWheel".equalsIgnoreCase(overlayName)) {
            return ensureRuntimeOverlayConfigured("weaponWheel");
        }
        if ("shop".equalsIgnoreCase(overlayName)) {
            return ensureRuntimeOverlayConfigured("shop");
        }
        if ("map".equalsIgnoreCase(overlayName)) {
            return null;
        }
        if ("phone".equalsIgnoreCase(overlayName)) {
            return ensureRuntimeOverlayConfigured("phone");
        }
        if (isPhoneOverlayVisible()) {
            return webcell;
        }
        if (isInventoryOverlayVisible()) {
            return webInventory;
        }
        if (isWeaponWheelOverlayVisible()) {
            return webWeaponWheel;
        }
        return webcell;
    }

    private void evaluateOverlayJavascript(WebView webView, String script) {
        if (webView == null || script == null || script.isEmpty()) {
            return;
        }
        webView.post(() -> webView.evaluateJavascript(script, null));
    }

    private void dispatchRuntimeCallback(WebView webView, String callbackName, JSONObject payload) {
        if (webView == null || callbackName == null || callbackName.isEmpty()) {
            return;
        }
        JSONObject safePayload = payload != null ? payload : new JSONObject();
        String raw = safePayload.toString();
        evaluateOverlayJavascript(
                webView,
                callbackName + " && " + callbackName + "(" + JSONObject.quote(raw) + ");"
        );
    }

    private boolean launchVoiceCommand(String overlayName) {
        WebView target = resolveOverlayWebView(overlayName);
        pendingVoiceTarget = target;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            JSONObject payload = new JSONObject();
            try {
                payload.put("status", "error");
                payload.put("error", "permission");
            } catch (JSONException ignored) {
            }
            dispatchRuntimeCallback(target, "window.XyronRuntimeReceiveVoice", payload);
            Toast.makeText(this, "Izin mikrofon tidak diberikan.", Toast.LENGTH_SHORT).show();
            return false;
        }

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan perintah server");

        if (intent.resolveActivity(getPackageManager()) == null) {
            JSONObject payload = new JSONObject();
            try {
                payload.put("status", "error");
                payload.put("error", "recognizer_unavailable");
            } catch (JSONException ignored) {
            }
            dispatchRuntimeCallback(target, "window.XyronRuntimeReceiveVoice", payload);
            Toast.makeText(this, "Pengenalan suara tidak tersedia.", Toast.LENGTH_SHORT).show();
            return false;
        }

        try {
            startActivityForResult(intent, VOICE_COMMAND_REQUEST);
            return true;
        } catch (Exception error) {
            JSONObject payload = new JSONObject();
            try {
                payload.put("status", "error");
                payload.put("error", "launch_failed");
            } catch (JSONException ignored) {
            }
            dispatchRuntimeCallback(target, "window.XyronRuntimeReceiveVoice", payload);
            Log.e(TAG, "Voice command launch failed", error);
            return false;
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == VOICE_COMMAND_REQUEST) {
            WebView target = pendingVoiceTarget != null ? pendingVoiceTarget : resolveOverlayWebView("phone");
            pendingVoiceTarget = null;
            JSONObject payload = new JSONObject();
            try {
                if (resultCode != RESULT_OK) {
                    payload.put("status", "cancelled");
                } else {
                    ArrayList<String> results = data != null
                            ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                            : null;
                    String transcript = (results != null && !results.isEmpty()) ? results.get(0) : "";
                    if (transcript.isEmpty()) {
                        payload.put("status", "error");
                        payload.put("error", "empty");
                    } else {
                        payload.put("status", "ok");
                        payload.put("transcript", transcript);
                    }
                }
            } catch (JSONException error) {
                Log.e(TAG, "Voice result JSON failed", error);
            }

            dispatchRuntimeCallback(target, "window.XyronRuntimeReceiveVoice", payload);
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    private final class RuntimeOverlayBridge {
        @JavascriptInterface
        public void closePhone() {
            hidePhoneOverlay();
        }

        @JavascriptInterface
        public void closeInventory() {
            hideInventoryOverlay();
        }

        @JavascriptInterface
        public void closeWeaponWheel() {
            hideWeaponWheelOverlay();
        }

        @JavascriptInterface
        public void openPhone() {
            showPhoneOverlay();
        }

        @JavascriptInterface
        public void openInventory() {
            showInventoryOverlay();
        }

        @JavascriptInterface
        public void openWeaponWheel() {
            showWeaponWheelOverlay();
        }

        @JavascriptInterface
        public void selectWeapon(int weaponId) {
            runOnUiThread(() -> {
                int safeWeaponId = weaponId >= 0 && weaponId <= 46 ? weaponId : 0;
                try {
                    SAMP.this.selectWeapon(safeWeaponId);
                } catch (UnsatisfiedLinkError error) {
                    Log.e(TAG, "Native selectWeapon indisponivel.", error);
                }
                hideWeaponWheelOverlayInternal();
            });
        }

        @JavascriptInterface
        public void runCommand(String command) {
            runOnUiThread(() -> dispatchRuntimeCommand(command));
        }

        @JavascriptInterface
        public String getPlayerName() {
            return lerNomeDoPlayer();
        }

        @JavascriptInterface
        public String getServerName() {
            return getSelectedServerName();
        }

        @JavascriptInterface
        public String getServerAddress() {
            return getSelectedServerAddress();
        }

        @JavascriptInterface
        public String getRuntimeConfig() {
            return buildRuntimeConfigJson();
        }

        @JavascriptInterface
        public void sendCustomPacketJson(int eventId, String jsonPayload) {
            final String safePayload = (jsonPayload == null || jsonPayload.isEmpty()) ? "{}" : jsonPayload;
            sendCustomPacketSafe(eventId, safePayload);
        }

        @JavascriptInterface
        public String getLastInventorySync() {
            return lastInventorySyncPacket != null ? lastInventorySyncPacket : "";
        }

        @JavascriptInterface
        public String getLastShopSync() {
            return lastShopPacket != null ? lastShopPacket : "";
        }

        @JavascriptInterface
        public void closeShop() {
            hideShopOverlay();
        }
        @JavascriptInterface
        public void closeAuthOverlay() {
            hideAuthOverlay();
        }

        @JavascriptInterface
        public void closeMap() {
            runOnUiThread(() -> hideMapOverlayInternal());
        }

        @JavascriptInterface
        public void closeFullMap() {
            closeMap();
        }

        @JavascriptInterface
        public void closeAurionUi() {
            runOnUiThread(() -> hideAurionOverlayInternal());
        }

        @JavascriptInterface
        public void closeBank() {
            runOnUiThread(() -> {
                hideBankOverlayInternal();
                sendCustomPacketSafe(16, "{\"act\":\"close_session\"}");
            });
        }

        @JavascriptInterface
        public String getLastBankSync() {
            return lastBankPacket != null ? lastBankPacket : "";
        }

        @JavascriptInterface
        public void captureGamePhoto() {
            runOnUiThread(() -> {
                final SurfaceView sv = (mSurfaceView != null) ? mSurfaceView
                        : (view != null ? view : (SurfaceView) findViewById(R.id.main_sv));
                if (sv == null || sv.getWidth() <= 0 || sv.getHeight() <= 0) {
                    evaluateOverlayJavascript(webcell, "window.XyronOnCameraCapture&&window.XyronOnCameraCapture('');");
                    return;
                }
                final float prevPhoneAlpha = framewebcell != null ? framewebcell.getAlpha() : 1.0f;
                final int prevHudVis = hud_main != null ? hud_main.getVisibility() : View.VISIBLE;
                if (framewebcell != null) {
                    framewebcell.setAlpha(0.0f);
                }
                uiHandler.postDelayed(() -> {
                    int outW = Math.min(640, Math.max(320, sv.getWidth()));
                    int outH = Math.max(240, Math.round(outW * (sv.getHeight() / (float) Math.max(1, sv.getWidth()))));
                    final Bitmap bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
                    Runnable restorePhone = () -> {
                        if (framewebcell != null) {
                            framewebcell.setAlpha(prevPhoneAlpha);
                        }
                        if (hud_main != null && prevHudVis == View.VISIBLE) {
                            hud_main.setVisibility(View.VISIBLE);
                        }
                    };
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        try {
                            PixelCopy.request(sv, bmp, copyResult -> {
                                restorePhone.run();
                                if (copyResult == PixelCopy.SUCCESS) {
                                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos);
                                    bmp.recycle();
                                    String dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
                                    evaluateOverlayJavascript(
                                            webcell,
                                            "window.XyronOnCameraCapture&&window.XyronOnCameraCapture(" + JSONObject.quote(dataUrl) + ");"
                                    );
                                } else {
                                    bmp.recycle();
                                    evaluateOverlayJavascript(webcell, "window.XyronOnCameraCapture&&window.XyronOnCameraCapture('');");
                                }
                            }, uiHandler);
                            return;
                        } catch (Throwable err) {
                            Log.w(TAG, "PixelCopy failed", err);
                        }
                    }
                    restorePhone.run();
                    bmp.recycle();
                    evaluateOverlayJavascript(webcell, "window.XyronOnCameraCapture&&window.XyronOnCameraCapture('');");
                }, 70L);
            });
        }

        @JavascriptInterface
        public void setPhoneCameraLens(int mode, float zoom, float yaw, float pitch) {
            runOnUiThread(() -> {
                cameraFullscreenActive = (mode == 1 || mode == 2);
                if (hud_main != null) {
                    View radarTop = hud_main.findViewById(R.id.hud_money_row);
                    if (radarTop != null) radarTop.setVisibility(cameraFullscreenActive ? View.INVISIBLE : View.VISIBLE);
                }
                if (cameraFullscreenActive) {
                    hideMapOverlayInternal();
                } else {
                    showMapOverlayInternal();
                }
                try {
                    setPhoneCameraMode(mode, zoom, yaw, pitch);
                } catch (UnsatisfiedLinkError ignored) {}
            });
        }

        @JavascriptInterface
        public void captureGamePhotoWithMeta(String filterName, String locationName) {
            runOnUiThread(() -> {
                final SurfaceView sv = (mSurfaceView != null) ? mSurfaceView
                        : (view != null ? view : (SurfaceView) findViewById(R.id.main_sv));
                if (sv == null || sv.getWidth() <= 0 || sv.getHeight() <= 0) {
                    evaluateOverlayJavascript(webcell, "window.XyronOnCameraCapture&&window.XyronOnCameraCapture('','','{}');");
                    return;
                }
                final float prevPhoneAlpha = framewebcell != null ? framewebcell.getAlpha() : 1.0f;
                if (framewebcell != null) framewebcell.setAlpha(0.0f);
                uiHandler.postDelayed(() -> {
                    int srcW = sv.getWidth();
                    int srcH = sv.getHeight();
                    int capH = Math.min(960, Math.max(540, srcH));
                    int capW = Math.max(360, Math.round(capH * (srcW / (float) Math.max(1, srcH))));
                    final Bitmap bmp = Bitmap.createBitmap(capW, capH, Bitmap.Config.ARGB_8888);
                    Runnable restorePhone = () -> {
                        if (framewebcell != null) framewebcell.setAlpha(prevPhoneAlpha);
                    };
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        try {
                            PixelCopy.request(sv, bmp, copyResult -> {
                                restorePhone.run();
                                if (copyResult == PixelCopy.SUCCESS) {
                                    Bitmap outBmp = bmp;
                                    int cropW = Math.round(capH * (9.0f / 16.0f));
                                    if (capW > cropW + 8 && cropW >= 180) {
                                        int cropX = Math.max(0, (capW - cropW) / 2);
                                        Bitmap cropped = Bitmap.createBitmap(bmp, cropX, 0, cropW, capH);
                                        outBmp = Bitmap.createScaledBitmap(cropped, 540, 960, true);
                                        if (outBmp != cropped) cropped.recycle();
                                        bmp.recycle();
                                    }
                                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                                    outBmp.compress(Bitmap.CompressFormat.JPEG, 84, baos);
                                    byte[] jpg = baos.toByteArray();
                                    outBmp.recycle();
                                    String fileName = "xyron_" + System.currentTimeMillis() + ".jpg";
                                    String savedPath = "";
                                    try {
                                        File galDir = new File(getFilesDir(), "gallery");
                                        if (!galDir.exists()) galDir.mkdirs();
                                        File outFile = new File(galDir, fileName);
                                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                                            fos.write(jpg);
                                        }
                                        savedPath = outFile.getAbsolutePath();
                                    } catch (Throwable ignored) {}
                                    String dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(jpg, Base64.NO_WRAP);
                                    String metaJson = "{}";
                                    try {
                                        JSONObject meta = new JSONObject();
                                        meta.put("name", fileName);
                                        meta.put("ts", System.currentTimeMillis());
                                        meta.put("filter", filterName == null ? "Normal" : filterName);
                                        meta.put("location", locationName == null ? "Los Santos" : locationName);
                                        meta.put("sizeKb", Math.max(1, jpg.length / 1024));
                                        metaJson = meta.toString();
                                    } catch (Throwable ignored) {}
                                    evaluateOverlayJavascript(
                                            webcell,
                                            "window.XyronOnCameraCapture&&window.XyronOnCameraCapture("
                                                    + JSONObject.quote(dataUrl) + ","
                                                    + JSONObject.quote(savedPath) + ","
                                                    + JSONObject.quote(metaJson) + ");"
                                    );
                                } else {
                                    bmp.recycle();
                                    evaluateOverlayJavascript(webcell, "window.XyronOnCameraCapture&&window.XyronOnCameraCapture('','','{}');");
                                }
                            }, uiHandler);
                            return;
                        } catch (Throwable err) {
                            Log.w(TAG, "PixelCopy failed", err);
                        }
                    }
                    restorePhone.run();
                    bmp.recycle();
                    evaluateOverlayJavascript(webcell, "window.XyronOnCameraCapture&&window.XyronOnCameraCapture('','','{}');");
                }, 60L);
            });
        }

        @JavascriptInterface
        public String listGalleryPhotos() {
            JSONArray arr = new JSONArray();
            try {
                File galDir = new File(getFilesDir(), "gallery");
                File[] files = galDir.listFiles((d, n) -> n.endsWith(".jpg"));
                if (files != null) {
                    java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                    int limit = Math.min(20, files.length);
                    for (int i = 0; i < limit; i++) {
                        JSONObject o = new JSONObject();
                        o.put("name", files[i].getName());
                        o.put("path", "file://" + files[i].getAbsolutePath());
                        o.put("ts", files[i].lastModified());
                        o.put("sizeKb", Math.max(1, (int) (files[i].length() / 1024)));
                        arr.put(o);
                    }
                }
            } catch (Throwable ignored) {}
            return arr.toString();
        }

        @JavascriptInterface
        public boolean deleteGalleryPhoto(String fileName) {
            if (fileName == null || fileName.contains("/") || fileName.contains("..")) return false;
            try {
                File f = new File(new File(getFilesDir(), "gallery"), fileName);
                return f.exists() && f.delete();
            } catch (Throwable ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public void setOverlayBlurEnabled(boolean enabled) {
            runOnUiThread(() -> setOverlayBlurEnabledInternal(enabled));
        }

        @JavascriptInterface
        public boolean startVoiceCommand(String overlayName) {
            final boolean[] result = { false };
            CountDownLatch latch = new CountDownLatch(1);
            runOnUiThread(() -> {
                result[0] = launchVoiceCommand(overlayName);
                latch.countDown();
            });
            try {
                latch.await();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
            return result[0];
        }

        @JavascriptInterface
        public void mensagem() {
            runOnUiThread(() -> Toast.makeText(
                    SAMP.this,
                    "Bridge aktif.",
                    Toast.LENGTH_SHORT
            ).show());
        }
    }

    /*@JavascriptInterface
    public void fecharWebAcessJS() {
        runOnUiThread(() -> {
            framewebacess.setVisibility(View.GONE);
            webacess.setVisibility(View.GONE);
        });
    }*/

    private void attachSingleWebViewOverlay() {
        if (mWebViewOverlay != null) {
            return;
        }
        mWebViewOverlay = new WebViewOverlayManager(this, new SampJsBridge.HostListener() {
            @Override
            public void onSendCommand(String command) {
                dispatchRuntimeCommand(command);
            }

            @Override
            public void onSendPacket(int eventId, String jsonPayload) {
                try {
                    sendCustomPacket(eventId, jsonPayload.getBytes(StandardCharsets.UTF_8));
                } catch (UnsatisfiedLinkError err) {
                    Log.w(TAG, "Native sendCustomPacket belum tersedia di libSAMP prebuilt.", err);
                }
            }

            @Override
            public void onSetTouchPassthrough(boolean passthrough) {
                // Dikelola langsung oleh PassthroughFrameLayout di WebViewOverlayManager
            }

            @Override
            public void onSetInteractiveRects(String rectsJson) {
                // Dikelola langsung oleh WebViewOverlayManager
            }

            @Override
            public String getNickname() {
                return ServerConfig.getSavedNickname(SAMP.this);
            }
        });
        mWebViewOverlay.attach();
    }

    /**
     * Dipanggil dari JNI (CJavaWrapper::OnServerEvent) untuk meneruskan event server ke SPA JS.
     */
    public void ApplyUiBatch(String batchJson) {
        if (mWebViewOverlay != null && batchJson != null && !batchJson.isEmpty()) {
            mWebViewOverlay.sendServerEvent("batch", batchJson);
        }
    }

    private void sendCustomPacketSafe(int eventId, String jsonPayload) {
        final String safePayload = (jsonPayload == null || jsonPayload.isEmpty()) ? "{}" : jsonPayload;
        try {
            sendCustomPacket(eventId, safePayload.getBytes(StandardCharsets.UTF_8));
        } catch (UnsatisfiedLinkError err) {
            Log.w(TAG, "Native sendCustomPacket belum tersedia di libSAMP prebuilt.", err);
        }
    }

    public void onServerEvent(String eventName, String jsonPayload) {
        if ("openFullMap".equals(eventName)) {
            float px = fullMapPlayerX;
            float py = fullMapPlayerY;
            try {
                if (jsonPayload != null && !jsonPayload.isEmpty()) {
                    JSONObject o = new JSONObject(jsonPayload);
                    px = (float) o.optDouble("x", px);
                    py = (float) o.optDouble("y", py);
                }
            } catch (Throwable ignored) {}
            showFullMapOverlay(px, py);
            return;
        }
        if ("extraHudLayout".equals(eventName) && jsonPayload != null && hud_main != null) {
            final String layoutJson = jsonPayload;
            runOnUiThread(() -> {
                try {
                    JSONObject obj = new JSONObject(layoutJson);
                    int screenW = hud_main.getWidth();
                    int screenH = hud_main.getHeight();
                    if (screenW <= 0 || screenH <= 0) return;
                    String[][] map = new String[][] {
                        {"extra_passenger", "enter_passenger"},
                        {"extra_veh_lock", "vehicle_lock_butt"}
                    };
                    for (String[] pair : map) {
                        JSONObject item = obj.optJSONObject(pair[0]);
                        if (item == null || item.optInt("c", 0) == 0) continue;
                        int resId = getResources().getIdentifier(pair[1], "id", getPackageName());
                        View v = resId != 0 ? hud_main.findViewById(resId) : null;
                        if (v == null) continue;
                        float scale = (float) Math.max(0.5, Math.min(1.5, item.optDouble("s", 1.0)));
                        float alpha = (float) Math.max(0.25, Math.min(1.0, item.optDouble("o", 1.0)));
                        float tx = (float) (item.optDouble("x", 0.5) * screenW) - (v.getLeft() + v.getWidth() * 0.5f);
                        float ty = (float) (item.optDouble("y", 0.5) * screenH) - (v.getTop() + v.getHeight() * 0.5f);
                        v.setTranslationX(tx);
                        v.setTranslationY(ty);
                        v.setScaleX(scale);
                        v.setScaleY(scale);
                        v.setAlpha(alpha);
                    }
                } catch (Throwable ignored) {}
            });
            return;
        }
        if (mWebViewOverlay != null) {
            mWebViewOverlay.sendServerEvent(eventName, jsonPayload);
        }
        if ("packet".equals(eventName) && jsonPayload != null && !jsonPayload.isEmpty()) {
            try {
                JSONObject wrapper = new JSONObject(jsonPayload);
                int evId = wrapper.optInt("eventId", -1);
                JSONObject dataObj = wrapper.optJSONObject("data");
                final String forwardPayload = jsonPayload;
                if (evId == 1 && dataObj != null) {
                    playerIsAdminCached = dataObj.optInt("admin", 0) >= 3;
                    if (dataObj.has("money")) {
                        final int srvMoney = dataObj.optInt("money", 0);
                        runOnUiThread(() -> {
                            if (hud_main != null) {
                                TextView mt = hud_main.findViewById(R.id.money);
                                if (mt != null) {
                                    mt.setText(String.format(Locale.ITALY, "%,d", srvMoney));
                                }
                            }
                        });
                    }
                }
                if (evId == 2) {
                    lastInventorySyncPacket = forwardPayload;
                } else if (evId == 3) {
                    lastPhoneSyncPacket = forwardPayload;
                } else if (evId == 6) {
                    lastGpsPacket = forwardPayload;
                } else if (evId == 13) {
                    lastNearbyPacket = forwardPayload;
                } else if (evId == 15) {
                    lastBankPacket = forwardPayload;
                } else if (evId == 18) {
                    lastTaxiPacket = forwardPayload;
                } else if (evId == 21) {
                    lastTwitPacket = forwardPayload;
                } else if (evId == 23) {
                    lastIncomingAirdropPacket = forwardPayload;
                } else if (evId == 24) {
                    lastShopPacket = forwardPayload;
                    showShopOverlay(forwardPayload);
                } else if (evId == 26) {
                    lastDataSyncPacket = forwardPayload;
                } else if (evId == 29) {
                    lastFactionSyncPacket = forwardPayload;
                } else if (evId == 30) {
                    lastAtmPacket = forwardPayload;
                } else if (evId == 44) {
                    lastBankResultPacket = forwardPayload;
                } else if (evId == 45) {
                    if (dataObj != null && "close".equalsIgnoreCase(dataObj.optString("op", ""))) {
                        runOnUiThread(() -> hideAurionOverlayInternal());
                    } else {
                        showAurionOverlay(forwardPayload);
                    }
                } else if (evId == 46) {
                    runOnUiThread(() -> {
                        if (webAurion != null && aurionOverlayVisible) {
                            evaluateOverlayJavascript(webAurion, "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(forwardPayload) + ");");
                        }
                    });
                } else if (evId == 36) {
                    Log.i(TAG, "onServerEvent EV_AUTH_OPEN len=" + forwardPayload.length());
                    showAuthOverlay(forwardPayload);
                } else if (evId == 38) {
                    final boolean authOk = dataObj != null && dataObj.optBoolean("ok", false);
                    if (authOk) {
                        authOverlayPending = false;
                        lastAuthPacket = null;
                    }
                    runOnUiThread(() -> {
                        if (webAuth != null) {
                            evaluateOverlayJavascript(
                                    webAuth,
                                    "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(forwardPayload) + ");"
                            );
                        }
                    });
                }

                if (evId == 9 && dataObj != null) {
                    String uiName = dataObj.optString("ui", "").trim().toLowerCase(Locale.US);
                    if ("auth".equals(uiName) || "ucp".equals(uiName)) {
                        showAuthOverlay(null);
                    } else if ("inventory".equals(uiName)) {
                        showInventoryOverlay();
                    } else if ("toko".equals(uiName) || "elektronik".equals(uiName)) {
                        showShopOverlay("{\"eventId\":24,\"data\":{\"mode\":\"" + uiName + "\"}}");
                    } else if ("bank_teller".equals(uiName) || "bank_atm".equals(uiName)) {
                        showBankOverlay();
                    } else if (uiName.matches("^(body|medical|mdc|alpr|forensics|evidence|armory|locker|faction|fleet|pharmacy|veh|garage|paint|tune|mechanic|hood|dealer|clothes|furniture|home|furnish|furnish_mode|warehouse|drone|cinecam|cine_hud|graffiti|fisherman|miner|lumber|mill|farmer|rancher|courier|harbour|bus|trucker|sweeper|shipper)$")) {
                        showAurionOverlay("{\"eventId\":45,\"data\":" + dataObj.toString() + "}");
                    } else if (!uiName.isEmpty()) {
                        showPhoneOverlayOnApp(uiName);
                    }
                }

                if (evId == 23) {
                    showPhoneOverlayOnApp("airdrop");
                }

                if (evId == 2 || evId == 13) {
                    runOnUiThread(() -> {
                        if (webInventory != null && inventoryOverlayConfigured) {
                            webInventory.evaluateJavascript(
                                    "window.XyronOnServerPacket&&window.XyronOnServerPacket("
                                            + JSONObject.quote(forwardPayload) + ");",
                                    null
                            );
                        }
                    });
                }

                if (evId == 15 || evId == 30 || evId == 44) {
                    runOnUiThread(() -> {
                        if (webBank != null && bankOverlayVisible) {
                            evaluateOverlayJavascript(
                                    webBank,
                                    "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(forwardPayload) + ");"
                            );
                        }
                    });
                }
                if (evId == 6 && fullMapOverlayActive && webMiniMap != null) {
                    runOnUiThread(() -> evaluateOverlayJavascript(
                            webMiniMap,
                            "window.XyronOnServerPacket&&window.XyronOnServerPacket(" + JSONObject.quote(forwardPayload) + ");"
                    ));
                }
                if (evId == 3 || evId == 6 || evId == 13 || evId == 15 || evId == 18 || evId == 21 || evId == 23 || evId == 26 || evId == 28 || evId == 29 || evId == 30 || evId == 33 || evId == 39 || evId == 40 || evId == 41 || evId == 44 || evId == 47 || evId == 48 || evId == 50 || evId == 52) {
                    runOnUiThread(() -> {
                        if (webcell != null && webcellcarregada && phoneOverlayConfigured) {
                            if (evId == 23) lastIncomingAirdropPacket = null;
                            webcell.evaluateJavascript(
                                    "window.XyronOnServerPacket&&window.XyronOnServerPacket("
                                            + JSONObject.quote(forwardPayload) + ");",
                                    null
                            );
                        }
                    });
                }
            } catch (Exception ignored) {
                // Abaikan paket yang bukan JSON valid
            }
        }
    }
}
