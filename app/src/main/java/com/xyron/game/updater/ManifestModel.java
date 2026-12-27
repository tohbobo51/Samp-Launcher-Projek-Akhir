package com.xyron.game.updater;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Model parser manifest.json yang mendukung:
 * - version / versi
 * - force_update
 * - base_url
 * - multi-repo (setiap entri boleh memakai URL https:// penuh dari repo berbeda)
 * - filter GPU opsional ("gpu": "dxt" | "etc" | "pvr", atau otomatis dari nama file dxt/etc/pvr)
 * - files[] (name, path / target_path, url, sha256 / hash_sha256 / hash_md5, size, gpu)
 */
public final class ManifestModel {
    public final String version;
    public final boolean forceUpdate;
    public final String baseUrl;
    public final List<AssetEntry> files;

    private ManifestModel(String version, boolean forceUpdate, String baseUrl, List<AssetEntry> files) {
        this.version = version;
        this.forceUpdate = forceUpdate;
        this.baseUrl = baseUrl;
        this.files = Collections.unmodifiableList(files);
    }

    public static ManifestModel parse(String jsonText) throws JSONException {
        JSONObject root = new JSONObject(jsonText);
        String version = root.optString("version", "");
        if (version.isEmpty()) {
            version = root.optString("versi", "0.0.0");
        }
        boolean forceUpdate = root.optBoolean("force_update", true);
        String baseUrl = root.optString("base_url", "").trim();

        JSONArray arr = root.optJSONArray("files");
        List<AssetEntry> entries = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String rawPath = item.optString("path", "");
                if (rawPath.isEmpty()) {
                    rawPath = item.optString("target_path", "");
                }
                String cleanPath = normalizeRelativePath(rawPath);
                if (cleanPath.isEmpty()) {
                    throw new JSONException("Path file tidak valid pada index " + i + ": " + rawPath);
                }

                String name = item.optString("name", "").trim();
                if (name.isEmpty()) {
                    int slash = cleanPath.lastIndexOf('/');
                    name = slash >= 0 ? cleanPath.substring(slash + 1) : cleanPath;
                }

                String rawUrl = item.optString("url", "").trim();
                String resolvedUrl = resolveUrl(baseUrl, rawUrl, cleanPath);
                if (resolvedUrl.isEmpty()) {
                    throw new JSONException("URL kosong untuk file: " + name);
                }

                String sha256 = item.optString("sha256", "");
                if (sha256.isEmpty()) {
                    sha256 = item.optString("hash_sha256", "");
                }
                sha256 = sha256.trim().toLowerCase(Locale.US);

                String md5 = item.optString("hash_md5", item.optString("md5", "")).trim().toLowerCase(Locale.US);
                long size = Math.max(0L, item.optLong("size", 0L));

                String rawGpu = item.optString("gpu", item.optString("texture_format", ""));
                String gpu = GpuTextureDetector.normalizeFormat(rawGpu);
                if (gpu.isEmpty()) {
                    gpu = GpuTextureDetector.inferFormatFromName(name);
                }

                entries.add(new AssetEntry(name, cleanPath, resolvedUrl, sha256, md5, size, gpu));
            }
        }
        return new ManifestModel(version, forceUpdate, baseUrl, entries);
    }

    static String normalizeRelativePath(String rawPath) {
        if (rawPath == null) {
            return "";
        }
        String normalized = rawPath.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isEmpty() || normalized.contains("..") || normalized.contains(":")) {
            return "";
        }
        String[] segments = normalized.split("/");
        StringBuilder out = new StringBuilder();
        for (String seg : segments) {
            if (seg.isEmpty() || ".".equals(seg)) {
                continue;
            }
            if ("..".equals(seg)) {
                return "";
            }
            if (out.length() > 0) {
                out.append('/');
            }
            out.append(seg);
        }
        return out.toString();
    }

    private static String resolveUrl(String baseUrl, String rawUrl, String relativePath) {
        if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            return rawUrl;
        }
        String target = rawUrl.isEmpty() ? relativePath : rawUrl;
        while (target.startsWith("/")) {
            target = target.substring(1);
        }
        if (baseUrl.isEmpty()) {
            return "";
        }
        String cleanBase = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        return cleanBase + target;
    }

    public static final class AssetEntry {
        public final String name;
        public final String path;
        public final String url;
        public final String sha256;
        public final String md5;
        public final long size;
        public final String gpu;

        public AssetEntry(String name, String path, String url, String sha256, String md5, long size) {
            this(name, path, url, sha256, md5, size, "");
        }

        public AssetEntry(String name, String path, String url, String sha256, String md5, long size, String gpu) {
            this.name = name;
            this.path = path;
            this.url = url;
            this.sha256 = sha256;
            this.md5 = md5;
            this.size = size;
            this.gpu = gpu == null ? "" : gpu;
        }

        public boolean hasHash() {
            return !sha256.isEmpty() || !md5.isEmpty();
        }

        public boolean matchesGpu(String deviceGpuFormat) {
            if (gpu.isEmpty()) {
                return true;
            }
            return gpu.equalsIgnoreCase(deviceGpuFormat);
        }

        public String variantKey() {
            if (gpu.isEmpty()) {
                return "";
            }
            return path.toLowerCase(Locale.US).replace("." + gpu.toLowerCase(Locale.US) + ".", ".{gpu}.");
        }
    }
}
