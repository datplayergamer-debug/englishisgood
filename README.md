# English Is Good

Đồ án ứng dụng học tiếng Anh, gồm ứng dụng Android, API backend và website quản trị.

| Thư mục | Nội dung |
| --- | --- |
| `android-studio/` | Ứng dụng Android viết bằng Java, giao diện XML |
| `backend/` | API Spring Boot, MySQL và các migration Flyway |
| `admin-web/` | Website quản trị React, TypeScript và Vite |

## Chạy project

1. Thiết lập MySQL, JDK 21 và cấu hình backend theo [hướng dẫn backend](backend/README.md). Các tệp trong `backend/config/` là mẫu, cần thay giá trị và lưu cấu hình riêng trong `backend/.local/`.
2. Chạy backend bằng Maven Wrapper theo hướng dẫn trên.
3. Chạy trang quản trị theo [hướng dẫn admin web](admin-web/README.md).
4. Mở thư mục `android-studio/` bằng Android Studio, đồng bộ Gradle và chạy ứng dụng. Bản debug mặc định gọi `http://127.0.0.1:8080/api/v1`; dùng `adb reverse tcp:8080 tcp:8080` để thiết bị truy cập backend trên máy phát triển.

Chức năng AI cần biến môi trường `GEMINI_API_KEY` ở backend. Bản local có thể gửi mã đặt lại mật khẩu bằng SMTP. Bản online dùng Google Apps Script qua HTTPS.

Xem [hướng dẫn triển khai Render và build APK online](deploy/online/README.md) để cấu hình Docker, MySQL, Gemini và Gmail.

Repository chứa mã nguồn, tài nguyên ứng dụng, cấu hình mẫu và công cụ build. Mã kiểm thử, báo cáo, ảnh kiểm thử, prototype, thư mục build, thư viện tải về và thông tin đăng nhập cục bộ được loại khỏi bản mã nguồn này.
