package stu.edu.vn.improveyoureng.data.remote;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;
import stu.edu.vn.improveyoureng.data.model.*;
import static org.junit.Assert.*;

public class SessionStoreTest {
    private Context context;private EncryptedSessionStore store;
    @Before public void setup() { context=InstrumentationRegistry.getInstrumentation().getTargetContext();store=new EncryptedSessionStore(context, "auth_session_test");store.clear(); }
    @After public void cleanup() { store.clear(); }
    private AuthSession session() { return new AuthSession("secret-test-access",System.currentTimeMillis()+3600000,"R".repeat(43),System.currentTimeMillis()+86400000,new UserProfile(1,"store@example.test","Tên",null,"USER")); }
    @Test public void roundtripIsEncryptedAndLivesOutsideBackup() throws Exception {
        AuthSession value=session();store.write(value);
        EncryptedSessionStore reopened=new EncryptedSessionStore(context, "auth_session_test");
        assertEquals(value.accessToken,reopened.read().accessToken);assertEquals(value.refreshToken,reopened.read().refreshToken);
        File file=new File(context.getNoBackupFilesDir(),"auth_session_test");
        byte[] bytes;try(FileInputStream in=new FileInputStream(file)) { bytes=in.readAllBytes(); }
        String raw=new String(bytes,StandardCharsets.UTF_8);
        assertFalse(raw.contains(value.accessToken));assertFalse(raw.contains(value.refreshToken));assertFalse(raw.contains(value.user.email));
        reopened.clear();assertNull(reopened.read());
    }
    @Test public void lostKeyAndCorruptedCiphertextInvalidateOnlyLocalSession() throws Exception {
        store.write(session());KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);keys.deleteEntry("english_auth_session_test_v1");
        assertNull(new EncryptedSessionStore(context, "auth_session_test").read());
        store.write(session());try(FileOutputStream out=new FileOutputStream(new File(context.getNoBackupFilesDir(),"auth_session_test"))) { out.write(new byte[]{1,2,3}); }
        assertNull(store.read());assertFalse(new File(context.getNoBackupFilesDir(),"auth_session_test").exists());
    }
}
