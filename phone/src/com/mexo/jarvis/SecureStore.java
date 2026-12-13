package com.mexo.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Stores API keys encrypted with an Android KeyStore key.
 *  Keys never leave the phone except to their own provider and are
 *  never written in plain text. */
public class SecureStore {
    private static final String PREFS = "jarvis_secure";
    private static final String ALIAS = "jarvis_api_key";
    private static final String KEY_DATA = "gemini_key_enc";
    private static final String KEY_IV = "gemini_key_iv";

    private final SharedPreferences prefs;

    public SecureStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) {
            return (SecretKey) ks.getKey(ALIAS, null);
        }
        KeyGenerator gen = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    public void saveSecret(String name, String plain) {
        String safe = name.replaceAll("[^A-Za-z0-9_]", "_");
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
            byte[] enc = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            prefs.edit()
                    .putString(safe + "_enc", Base64.encodeToString(enc, Base64.NO_WRAP))
                    .putString(safe + "_iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                    .apply();
        } catch (Exception e) {
            clearSecret(name);
        }
    }

    public String getSecret(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9_]", "_");
        String data = prefs.getString(safe + "_enc", null);
        String iv = prefs.getString(safe + "_iv", null);
        // Backwards compatibility: Gemini key saved by v1-v3.
        if (data == null && "gemini".equals(name)) {
            data = prefs.getString(KEY_DATA, null);
            iv = prefs.getString(KEY_IV, null);
        }
        if (data == null || iv == null) return "";
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                    new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
            byte[] dec = cipher.doFinal(Base64.decode(data, Base64.NO_WRAP));
            return new String(dec, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public boolean hasSecret(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9_]", "_");
        return prefs.contains(safe + "_enc")
                || ("gemini".equals(name) && prefs.contains(KEY_DATA));
    }

    public void clearSecret(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9_]", "_");
        SharedPreferences.Editor e = prefs.edit()
                .remove(safe + "_enc").remove(safe + "_iv");
        if ("gemini".equals(name)) e.remove(KEY_DATA).remove(KEY_IV);
        e.apply();
    }

    public void saveApiKey(String plain) { saveSecret("gemini", plain); }
    public String getApiKey() { return getSecret("gemini"); }
    public boolean hasApiKey() { return hasSecret("gemini"); }
    public void clearApiKey() { clearSecret("gemini"); }
}
