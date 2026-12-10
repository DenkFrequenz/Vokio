package de.sascha.voice;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** AES key lives in Keystore. Bearer token must still be decrypted in app memory. */
final class Vault {
    private final Context context;
    private volatile ProviderConfig cachedProviders;
    ProviderConfig cachedProviders(){return cachedProviders;}
    Vault(Context c){context=c.getApplicationContext();}
    private javax.crypto.SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias("diktierpunkt-v1"))return (javax.crypto.SecretKey)ks.getKey("diktierpunkt-v1",null);
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("diktierpunkt-v1",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    private android.content.SharedPreferences prefs(){return context.getSharedPreferences("vault",0);}
    synchronized void put(String name,String value) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        String data=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!prefs().edit().putString(name,data).commit())throw new IOException("Speichern fehlgeschlagen");
        if("providers".equals(name)){cachedProviders=null;try{cachedProviders=ProviderConfig.parse(value);}catch(Exception invalid){/* Validation remains explicit at use. */}}
    }
    synchronized String get(String name) throws Exception {
        String data=prefs().getString(name,null);if(data==null)return "";
        String[] parts=data.split(":",-1);if(parts.length!=2)throw new IOException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
        return new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    // History uses the same existing Keystore alias, with separate authenticated domains.
    synchronized byte[] seal(String domain,byte[] clear) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());c.updateAAD(domain.getBytes(StandardCharsets.UTF_8));
        byte[] iv=c.getIV(),encrypted=c.doFinal(clear);if(iv.length!=12)throw new IOException();ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(1);out.write(iv.length);out.write(iv);out.write(encrypted);return out.toByteArray();
    }
    synchronized byte[] open(String domain,byte[] sealed) throws Exception {
        if(sealed.length<30||sealed[0]!=1||(sealed[1]&255)!=12)throw new IOException();
        byte[] iv=java.util.Arrays.copyOfRange(sealed,2,14);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));c.updateAAD(domain.getBytes(StandardCharsets.UTF_8));
        return c.doFinal(sealed,14,sealed.length-14);
    }
    synchronized void removeKey() throws IOException {cachedProviders=null;if(!prefs().edit().remove("api").remove("providers").commit())throw new IOException("Löschen fehlgeschlagen");}
    synchronized boolean hasProviderConfig(){return prefs().contains("providers");}
    ProviderConfig providers() throws Exception {
        ProviderConfig ready=cachedProviders;if(ready!=null)return ready;
        synchronized(this){ready=cachedProviders;if(ready!=null)return ready;String config=get("providers");if(config.isEmpty())throw new IOException("Anbieter-Einrichtung fehlt");return cachedProviders=ProviderConfig.parse(config);}
    }
    synchronized void putProviders(ProviderConfig config) throws Exception {config.validate();put("providers",config.encode());}
    boolean hasKey(){return prefs().contains("providers")||prefs().contains("api");}
    static void validate(String value) throws IOException {
        if(value.length()<10||value.length()>512)throw new IOException();
        for(char c:value.toCharArray())if(c<=32||c>=127)throw new IOException();
    }
}
