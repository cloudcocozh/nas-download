package com.cloudcoco.mteam;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Only encrypted session material is persisted; passwords never leave the login request. */
final class SessionStore {
  private static final Object LOCK=new Object();
  // Only for the lifetime of in-memory UI snapshots. A refreshed cookie is not a new login.
  private static volatile long loginGeneration;
  static long loginGeneration(){return loginGeneration;}
  private final Context context;

  SessionStore(Context context) {
    this.context = context;
  }

  private SecretKey key() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (!store.containsAlias("mteam_session")) {
      KeyGenerator gen =
          KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
      gen.init(
          new KeyGenParameterSpec.Builder(
                  "mteam_session", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .build());
      gen.generateKey();
    }
    return (SecretKey) store.getKey("mteam_session", null);
  }

  void save(String value)throws Exception {synchronized(LOCK){saveUnlocked(value);loginGeneration++;}}
  String load(){synchronized(LOCK){return loadUnlocked();}}
  void clear(){synchronized(LOCK){clearUnlocked();}}
  boolean saveIfCurrent(String expected,String value)throws Exception{return saveIfCurrent(expected,value,false);}
  boolean saveIfCurrent(String expected,String value,boolean login)throws Exception{
    synchronized(LOCK){
      if(!loadUnlocked().equals(expected))return false;
      saveUnlocked(value);
      if(login||expected.isEmpty())loginGeneration++;
      return true;
    }
  }
  boolean clearIfCurrent(String expected){synchronized(LOCK){if(!loadUnlocked().equals(expected))return false;clearUnlocked();return true;}}
  private void saveUnlocked(String value) throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, key());
    String data =
        Base64.encodeToString(c.getIV(), Base64.NO_WRAP)
            + ":"
            + Base64.encodeToString(
                c.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    if (!context.getSharedPreferences("secure", 0).edit().putString("session", data).commit())
      throw new Exception("无法安全保存会话");
  }

  private String loadUnlocked() {
    try {
      String data = context.getSharedPreferences("secure", 0).getString("session", "");
      if (data.isEmpty()) return "";
      String[] parts = data.split(":", 2);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(
          Cipher.DECRYPT_MODE,
          key(),
          new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
      return new String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    } catch (Exception e) {
      // A temporarily locked keystore must not erase the saved login.
      return "";
    }
  }

  private void clearUnlocked() {
    loginGeneration++;
    context.getSharedPreferences("secure", 0).edit().clear().commit();
  }
}
