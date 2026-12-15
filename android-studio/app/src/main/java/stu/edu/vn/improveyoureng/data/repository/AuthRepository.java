package stu.edu.vn.improveyoureng.data.repository;
import stu.edu.vn.improveyoureng.data.model.*;
public interface AuthRepository {
    interface Callback<T> { void onSuccess(T value); void onError(ApiError error); }
    TopicRepository.Request register(String name,String email,String password,Callback<Void> callback);
    TopicRepository.Request login(String email,String password,Callback<UserProfile> callback);
    TopicRepository.Request restore(Callback<UserProfile> callback);
    TopicRepository.Request updateProfile(long owner, String displayName, byte[] avatarJpeg,
                                          Callback<UserProfile> callback);
    TopicRepository.Request loadAvatar(long owner, Callback<byte[]> callback);
    TopicRepository.Request changePassword(String currentPassword, String newPassword, Callback<Void> callback);
    TopicRepository.Request logout(Callback<String> callback);
    boolean hasSession();
}
