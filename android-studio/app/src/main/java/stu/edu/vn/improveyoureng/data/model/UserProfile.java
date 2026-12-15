package stu.edu.vn.improveyoureng.data.model;
public final class UserProfile {
    public final long id;
    public final String email, displayName, avatarUrl, role;
    public UserProfile(long id,String email,String displayName,String avatarUrl,String role) {
        if(id<=0 || email==null || displayName==null || !("USER".equals(role)||"ADMIN".equals(role))) throw new IllegalArgumentException("Hồ sơ không hợp lệ");
        this.id=id;this.email=email;this.displayName=displayName;this.avatarUrl=avatarUrl;this.role=role;
    }
}
