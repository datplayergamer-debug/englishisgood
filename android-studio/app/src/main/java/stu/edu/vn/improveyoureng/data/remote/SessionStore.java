package stu.edu.vn.improveyoureng.data.remote;
import stu.edu.vn.improveyoureng.data.model.AuthSession;
public interface SessionStore {
    AuthSession read();
    void write(AuthSession session) throws Exception;
    void clear();
}
