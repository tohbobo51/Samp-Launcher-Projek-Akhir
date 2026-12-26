package com.xyron.game.updater;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Penghitung hash streaming (buffer 64 KB) agar hemat RAM untuk file .img/.txd besar.
 */
public final class Sha256Util {
    private static final int BUFFER_SIZE = 65536;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Sha256Util() {
    }

    public static String sha256(File file) throws IOException {
        return digestFile(file, "SHA-256");
    }

    public static String md5(File file) throws IOException {
        return digestFile(file, "MD5");
    }

    public static boolean verifyFile(File file, ManifestModel.AssetEntry entry) {
        if (file == null || !file.exists() || !file.isFile()) {
            return false;
        }
        if (entry.size > 0L && file.length() != entry.size) {
            return false;
        }
        try {
            if (!entry.sha256.isEmpty()) {
                return entry.sha256.equalsIgnoreCase(sha256(file));
            }
            if (!entry.md5.isEmpty()) {
                return entry.md5.equalsIgnoreCase(md5(file));
            }
            return file.length() > 0L;
        } catch (IOException e) {
            return false;
        }
    }

    private static String digestFile(File file, String algorithm) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance(algorithm);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithm + " tidak tersedia", e);
        }
        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), BUFFER_SIZE)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return toHex(digest.digest());
    }

    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}
