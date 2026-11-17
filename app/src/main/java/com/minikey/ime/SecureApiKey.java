package com.minikey.ime;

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

/** Encrypt API credential with an Android Keystore non-exportable device key. */
public final class SecureApiKey {
    private SecureApiKey() {}
    private static final String ALIAS="MiniKeyOpenAIKeyV1";
    private static SharedPreferences pref(Context ctx) {
        return ctx.getSharedPreferences("protected_ai",Context.MODE_PRIVATE);
    }
    private static SecretKey getKey() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS)) return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build());
        return gen.generateKey();
    }
    public static void save(Context ctx,String raw) throws Exception {
        if(raw==null||raw.isBlank()) {pref(ctx).edit().remove("cipher").remove("iv").apply();return;}
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,getKey());
        byte[] output=cipher.doFinal(raw.trim().getBytes(StandardCharsets.UTF_8));
        pref(ctx).edit().putString("cipher",Base64.encodeToString(output,Base64.NO_WRAP))
            .putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)).apply();
    }
    public static boolean configured(Context ctx) {return pref(ctx).contains("cipher");}
    public static String read(Context ctx) throws Exception {
        String b=pref(ctx).getString("cipher",null),v=pref(ctx).getString("iv",null);
        if(b==null||v==null) return null;
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,getKey(),new GCMParameterSpec(128,Base64.decode(v,Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(b,Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
}
