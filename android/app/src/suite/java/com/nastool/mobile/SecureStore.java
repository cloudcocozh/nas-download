package com.nastool.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SecureStore {
    private static final Object LOCK = new Object();
    private static final String STORE = "nastool_secure_v1";
    private static final String ALIAS = "nastool_mobile_credentials_v1";
    private final SharedPreferences prefs;

    SecureStore(Context context) {
        prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }

    private String encrypt(String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] cipherText = cipher.doFinal((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        ByteBuffer packed = ByteBuffer.allocate(4 + iv.length + cipherText.length);
        packed.putInt(iv.length);
        packed.put(iv);
        packed.put(cipherText);
        return Base64.encodeToString(packed.array(), Base64.NO_WRAP);
    }

    void put(String key, String value) throws Exception {
        synchronized (LOCK) {
            if (!prefs.edit().putString(key, encrypt(value)).putString("auth_revision", revision()).commit())
                throw new java.io.IOException("无法安全保存登录信息");
        }
    }

    static final class Credentials {
        final String server, username, password, revision;
        Credentials(String server, String username, String password, String revision) {
            this.server=server; this.username=username; this.password=password; this.revision=revision;
        }
    }

    Credentials credentials() {
        synchronized (LOCK) {
            return new Credentials(get("server"), get("username"), get("password"), prefs.getString("auth_revision", ""));
        }
    }

    void saveCredentials(String server, String username, String password, String token) throws Exception {
        synchronized (LOCK) {
            if (!prefs.edit().putString("server",encrypt(server)).putString("username",encrypt(username))
                    .putString("password",encrypt(password)).putString("token",encrypt(token))
                    .putString("auth_revision",revision()).commit())
                throw new java.io.IOException("无法安全保存登录信息");
        }
    }

    boolean replaceToken(Credentials expected, String token) throws Exception {
        synchronized (LOCK) {
            if (!expected.revision.equals(prefs.getString("auth_revision", ""))) return false;
            if (!prefs.edit().putString("token",encrypt(token)).putString("auth_revision",revision()).commit())
                throw new java.io.IOException("无法安全保存登录信息");
            return true;
        }
    }

    private static String revision() { return java.util.UUID.randomUUID().toString(); }

    synchronized String get(String key) {
        String encoded = prefs.getString(key, null);
        if (encoded == null || encoded.length() == 0) return "";
        try {
            ByteBuffer packed = ByteBuffer.wrap(Base64.decode(encoded, Base64.NO_WRAP));
            int ivLength = packed.getInt();
            if (ivLength < 12 || ivLength > 32) return "";
            byte[] iv = new byte[ivLength];
            packed.get(iv);
            byte[] cipherText = new byte[packed.remaining()];
            packed.get(cipherText);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }

    void clear() {
        synchronized (LOCK) { prefs.edit().clear().putString("auth_revision",revision()).commit(); }
    }

    void clearPasswordAndBiometric() {
        synchronized (LOCK) { prefs.edit().remove("password").remove("token").putString("auth_revision",revision())
                .putBoolean("biometric_enabled", false).commit(); }
    }

    void setBiometricEnabled(boolean enabled) {
        prefs.edit().putBoolean("biometric_enabled", enabled).apply();
    }

    boolean isBiometricEnabled() {
        return prefs.getBoolean("biometric_enabled", false);
    }

    boolean hasStoredCredentials() {
        return prefs.contains("server") && prefs.contains("username") && prefs.contains("password");
    }

    boolean hasCredentials() {
        return !get("server").isEmpty() && !get("username").isEmpty() && !get("password").isEmpty();
    }

    private SecretKey getOrCreateKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) {
            return ((KeyStore.SecretKeyEntry) store.getEntry(ALIAS, null)).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
