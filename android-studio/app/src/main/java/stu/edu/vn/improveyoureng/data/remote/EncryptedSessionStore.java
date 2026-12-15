package stu.edu.vn.improveyoureng.data.remote;

import android.content.Context;
import android.security.keystore.*;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;
import stu.edu.vn.improveyoureng.data.model.AuthSession;

public final class EncryptedSessionStore implements SessionStore {
    private final String alias;
    private final AtomicFile file;
    public EncryptedSessionStore(Context context) {
        this(context, "auth_session");
    }
    EncryptedSessionStore(Context context, String name) {
        alias = "english_" + name + "_v1";
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), name));
    }
    @Override public synchronized AuthSession read() {
        if(!file.getBaseFile().exists()) return null;
        try {
            byte[] data=file.readFully();
            if(data.length<28 || data.length>65536) throw new IllegalStateException("Session size");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Arrays.copyOfRange(data,0,12)));
            return AuthJson.session(new JSONObject(new String(cipher.doFinal(data,12,data.length-12),StandardCharsets.UTF_8)));
        } catch(Exception ex) { clear();return null; }
    }
    @Override public synchronized void write(AuthSession session) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        byte[] encrypted=cipher.doFinal(AuthJson.json(session).toString().getBytes(StandardCharsets.UTF_8));
        FileOutputStream output=null;
        try {
            output=file.startWrite();output.write(cipher.getIV());output.write(encrypted);file.finishWrite(output);
        } catch(Exception ex) { if(output!=null) file.failWrite(output);throw ex; }
    }
    @Override public synchronized void clear() { file.delete(); }
    private SecretKey key() throws Exception {
        KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);
        if(keys.containsAlias(alias)) return (SecretKey)keys.getKey(alias,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
}
