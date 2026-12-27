package com.xyron.game.updater;

import android.content.Context;
import android.content.SharedPreferences;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.util.Log;

import java.util.Locale;

/**
 * Deteksi otomatis format texture GTA SA Android yang cocok dengan GPU perangkat:
 * - Adreno (Qualcomm Snapdragon) -> "dxt"
 * - PowerVR (Imagination)        -> "pvr"
 * - Mali / Immortalis / Xclipse / lainnya -> "etc"
 */
public final class GpuTextureDetector {
    private static final String TAG = "GpuTextureDetector";
    private static final String PREFS_NAME = "samp_gpu_prefs";
    private static final String KEY_FORMAT = "detected_gpu_format";
    private static final String KEY_RENDERER = "detected_gpu_renderer";

    public static final String FORMAT_DXT = "dxt";
    public static final String FORMAT_ETC = "etc";
    public static final String FORMAT_PVR = "pvr";

    private GpuTextureDetector() {
    }

    public static final class GpuInfo {
        public final String format;
        public final String rendererLabel;

        public GpuInfo(String format, String rendererLabel) {
            this.format = format;
            this.rendererLabel = rendererLabel;
        }
    }

    public static GpuInfo detect(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String cachedFormat = prefs.getString(KEY_FORMAT, "");
        String cachedRenderer = prefs.getString(KEY_RENDERER, "");
        if (isValidFormat(cachedFormat) && cachedRenderer != null && !cachedRenderer.isEmpty()) {
            return new GpuInfo(cachedFormat, cachedRenderer);
        }

        String renderer = "";
        String extensions = "";
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
        EGLSurface surface = EGL14.EGL_NO_SURFACE;
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (display == EGL14.EGL_NO_DISPLAY) {
                return fallbackEtc("Default");
            }
            int[] version = new int[2];
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return fallbackEtc("Default");
            }
            int[] configAttribs = {
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
                    || numConfigs[0] <= 0) {
                return fallbackEtc("Default");
            }
            int[] contextAttribs = {
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
            };
            eglContext = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0);
            if (eglContext == null || eglContext == EGL14.EGL_NO_CONTEXT) {
                return fallbackEtc("Default");
            }
            int[] surfaceAttribs = {
                    EGL14.EGL_WIDTH, 1,
                    EGL14.EGL_HEIGHT, 1,
                    EGL14.EGL_NONE
            };
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttribs, 0);
            if (surface == null || surface == EGL14.EGL_NO_SURFACE) {
                return fallbackEtc("Default");
            }
            if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
                return fallbackEtc("Default");
            }
            String glRenderer = GLES20.glGetString(GLES20.GL_RENDERER);
            String glExtensions = GLES20.glGetString(GLES20.GL_EXTENSIONS);
            renderer = glRenderer == null ? "" : glRenderer.trim();
            extensions = glExtensions == null ? "" : glExtensions.trim();
        } catch (Throwable t) {
            Log.w(TAG, "Gagal deteksi EGL GPU, fallback ke ETC: " + t.getMessage());
            return fallbackEtc("Default");
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                try {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    if (surface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(display, surface);
                    }
                    if (eglContext != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(display, eglContext);
                    }
                    EGL14.eglTerminate(display);
                } catch (Throwable ignored) {
                }
            }
        }

        String rLower = renderer.toLowerCase(Locale.US);
        String eLower = extensions.toLowerCase(Locale.US);
        String format;
        if (rLower.contains("adreno")) {
            format = FORMAT_DXT;
        } else if (rLower.contains("powervr") || rLower.contains("rogue") || rLower.contains("sgx")) {
            format = FORMAT_PVR;
        } else if (rLower.contains("mali") || rLower.contains("immortalis")
                || rLower.contains("xclipse") || rLower.contains("maleoon")) {
            format = FORMAT_ETC;
        } else if (eLower.contains("gl_ext_texture_compression_s3tc")
                || eLower.contains("gl_ext_texture_compression_dxt1")) {
            format = FORMAT_DXT;
        } else if (eLower.contains("gl_img_texture_compression_pvrtc")) {
            format = FORMAT_PVR;
        } else {
            format = FORMAT_ETC;
        }

        String label = renderer.isEmpty() ? format.toUpperCase(Locale.US) : renderer;
        prefs.edit()
                .putString(KEY_FORMAT, format)
                .putString(KEY_RENDERER, label)
                .apply();
        Log.i(TAG, "GPU terdeteksi: " + label + " -> format " + format);
        return new GpuInfo(format, label);
    }

    public static String normalizeFormat(String raw) {
        if (raw == null) {
            return "";
        }
        String clean = raw.trim().toLowerCase(Locale.US);
        if (FORMAT_DXT.equals(clean) || FORMAT_ETC.equals(clean) || FORMAT_PVR.equals(clean)) {
            return clean;
        }
        return "";
    }

    public static String inferFormatFromName(String fileName) {
        if (fileName == null) {
            return "";
        }
        String lower = fileName.trim().toLowerCase(Locale.US);
        boolean isTexArchive = lower.endsWith(".dat") || lower.endsWith(".toc")
                || lower.endsWith(".tmb") || lower.endsWith(".img") || lower.endsWith(".txd");
        if (!isTexArchive) {
            return "";
        }
        if (lower.contains(".dxt.")) {
            return FORMAT_DXT;
        }
        if (lower.contains(".etc.")) {
            return FORMAT_ETC;
        }
        if (lower.contains(".pvr.")) {
            return FORMAT_PVR;
        }
        return "";
    }

    private static boolean isValidFormat(String format) {
        return FORMAT_DXT.equals(format) || FORMAT_ETC.equals(format) || FORMAT_PVR.equals(format);
    }

    private static GpuInfo fallbackEtc(String label) {
        return new GpuInfo(FORMAT_ETC, label);
    }
}
