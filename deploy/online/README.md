# Triển khai Improve Your English

## Backend và Admin Web

Chọn Web Service trên Render, nhánh main, môi trường Docker. Để trống Root Directory, đặt Dockerfile Path là `./deploy/online/Dockerfile` và Build Context là `.`. Docker build giao diện React rồi chép kết quả vào Spring Boot. Giữ nguyên tên dịch vụ, cấu hình môi trường và cơ sở dữ liệu khi chuyển kho.

* Cấu hình DB_URL, DB_USERNAME và DB_PASSWORD trong Render. Dùng JDBC MySQL có TLS và CA tương ứng với máy chủ. Tệp mysql-demo-ca.crt là chứng chỉ công khai của cơ sở dữ liệu demo.
* Dùng AUTH_JWT_SECRET theo định dạng Base64 của backend và giữ nguyên các khóa của dịch vụ đang chạy. Chỉ đặt BOOTSTRAP_ADMIN_EMAIL và BOOTSTRAP_ADMIN_PASSWORD khi cần khởi tạo quản trị viên.
* Thiết lập GEMINI_API_KEY, GEMINI_MODEL và GEMINI_DRAFT_MODEL cho AI.
* Để gửi mã qua Gmail, triển khai ResetMail.gs dưới dạng ứng dụng web của Google Apps Script. Đặt RESET_MAIL_SECRET ngẫu nhiên dài ít nhất 32 ký tự trong Script Properties và Render. Đặt RESET_MAIL_URL trên Render bằng URL /exec của ứng dụng web. Nếu ứng dụng web đã chạy, giữ nguyên URL và khóa đang dùng.
* Không đưa tệp .local, dữ liệu người dùng, mật khẩu, API key hay khóa ký APK lên GitHub.

Profile online-demo nạp cả db/migration và db/dev để tạo dữ liệu mẫu. Không dùng profile này cho cơ sở dữ liệu thật của người dùng. Kiểm tra commit trên Render sau khi triển khai, mở /demo-admin/index.html và đăng nhập từ APK để xác nhận danh sách chủ đề.

## APK online

Từ thư mục android-studio, chạy bằng PowerShell với JDK và Android SDK đã cấu hình.

```powershell
$api = 'https://improve-your-english-dat.onrender.com/api/v1'
.\gradlew.bat :app:assembleRelease "-PreleaseApiBaseUrl=$api" "-PonlineDemo=true"
```

Ký APK release bằng khóa phát hành đã dùng trước đó và kiểm tra bằng apksigner verify. Cờ onlineDemo giữ hậu tố .online để có thể cài song song với bản debug. Tăng versionCode trước lần phát hành mới.
