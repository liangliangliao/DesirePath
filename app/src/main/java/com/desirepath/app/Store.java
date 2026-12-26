package com.desirepath.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import org.json.JSONObject;

final class Store {
    final AtomicFile data;
    final SharedPreferences prefs;
    final String alias="desirepath_ai_key_v1";
    Store(Context c){data=new AtomicFile(new File(c.getFilesDir(),"desirepath.json"));prefs=c.getSharedPreferences("preferences",Context.MODE_PRIVATE);}
    JSONObject load() throws Exception{
        if(!data.getBaseFile().exists()&&!new File(data.getBaseFile()+".bak").exists())return Domain.initial();
        JSONObject root=new JSONObject(new String(data.readFully(),StandardCharsets.UTF_8));
        int schema=root.optInt("schema",1);
        Fusion.migrate(root);
        if(schema!=Fusion.SCHEMA)save(root);
        return root;
    }
    void save(JSONObject root) throws IOException{
        FileOutputStream stream=data.startWrite();
        try {stream.write(root.toString().getBytes(StandardCharsets.UTF_8));data.finishWrite(stream);}
        catch(IOException|RuntimeException e){data.failWrite(stream);throw e;}
    }
    private java.security.Key key() throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(alias)){
            KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            kg.generateKey();
        }
        return ks.getKey(alias,null);
    }
    void setKey(String slot,String secret) throws Exception{
        if(secret.isEmpty()){prefs.edit().remove(slot+"key").remove(slot+"iv").apply();return;}
        encrypt(prefs.edit(),slot,secret).apply();
    }
    SharedPreferences.Editor encrypt(SharedPreferences.Editor editor,String slot,String secret) throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        byte[] v=c.doFinal(secret.getBytes(StandardCharsets.UTF_8));
        return editor.putString(slot+"key",Base64.encodeToString(v,Base64.NO_WRAP)).putString(slot+"iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP));
    }
    String getKey(String slot) throws Exception{
        String v=prefs.getString(slot+"key","");if(v.isEmpty())return "";
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(prefs.getString(slot+"iv",""),Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(v,Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    String endpoint(){return prefs.getString("endpoint","https://api.openai.com/v1/chat/completions");}
    String model(){return prefs.getString("model","");}
}
