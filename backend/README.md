# Backend với Spring Boot và MySQL MAMP

Backend Java 21, Spring Boot 4.1.2, Maven Wrapper 3.10.0, Flyway và springdoc 3.2.0. Backend có API xác thực, hồ sơ, chủ đề, từ vựng, sổ tay và đọc đề Quiz. API quản trị chủ đề, từ vựng và Quiz phục vụ [Website Admin](../admin-web/README.md). Android dùng các API từ vựng và sổ tay từ bước 2.5.

## Chạy trên máy hiện tại

1. Mở MAMP, Start Servers. MySQL đã xác minh ở cổng **8889**, phiên bản **8.0.44**.
2. Trong VS Code, Open Folder thư mục `backend/`. Bật Extension Pack for Java và Spring Boot Extension Pack nếu chưa bật. Mở Terminal trong thư mục này.
3. Chọn JDK 21 cho terminal, rồi chạy:

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
```

Hoặc sau khi build: `java -jar target/english-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev`.

- Kiểm tra: <http://127.0.0.1:8080/api/v1/health> → `{"status":"UP"}` khi DB hoạt động.
- Swagger UI: <http://127.0.0.1:8080/swagger-ui/index.html>.
- OpenAPI JSON: <http://127.0.0.1:8080/v3/api-docs>.
- Dừng bằng Ctrl+C trong terminal chạy Backend. Spring Boot chạy riêng với Apache/PHP, không đặt project vào MAMP htdocs.

Server chỉ bind `127.0.0.1`. Auth public gồm register/login/refresh; me/logout/đổi mật khẩu yêu cầu Bearer, thiếu/sai phiên trả 401. API quản trị yêu cầu ADMIN; USER nhận 403. Swagger chỉ mô tả endpoint đã triển khai. Android debug kết nối qua ADB reverse tới cổng 8080 trên máy phát triển.

## Cấu hình bí mật

Máy hiện tại đã có `english_learning_dev`, `english_learning_test`, cùng hai tài khoản DB riêng chỉ có quyền trong schema tương ứng. Các database cũ của MAMP được giữ nguyên.

- `.local/database.properties`: kết nối DB dev.
- `.local/test-database.properties`: kết nối DB test.
- `.local/bootstrap.properties`: email và mật khẩu Admin local, sinh ngẫu nhiên.
- `.local/auth.properties`: khóa ký JWT Base64 ngẫu nhiên tối thiểu 32 byte, giữ ổn định qua lần chạy Server.

Các file này có quyền 600, thư mục `.local` bị loại khỏi Git. Mở trong editor khi cần xem, không dán mật khẩu vào ảnh/báo cáo/chat. Không dùng tài khoản root MAMP để chạy Backend.

Trên máy khác, tạo schema/account trước qua công cụ quản trị MySQL bằng `config/create-databases.sql.example` (thay mật khẩu mẫu), rồi:

```sh
mkdir -p .local
chmod 700 .local
cp config/database.properties.example .local/database.properties
cp config/test-database.properties.example .local/test-database.properties
cp config/bootstrap.properties.example .local/bootstrap.properties
cp config/auth.properties.example .local/auth.properties
chmod 600 .local/*.properties
```

Sửa cổng/schema/username/password theo máy đó. Sinh khóa JWT bằng `openssl rand -base64 32` rồi lưu giá trị vào auth.jwt-secret trong file auth.properties cục bộ; không commit hoặc chụp giá trị này. Profile dev đọc database.properties và auth.properties, integration đọc test-database.properties, bootstrap đọc bootstrap.properties. Ứng dụng không tự đọc `.env`. Khi không dùng cấu hình cục bộ, truyền `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` qua môi trường; không bật dev ngoài môi trường phát triển.

## Khởi tạo Admin chủ động

```sh
SPRING_PROFILES_ACTIVE=dev,bootstrap ./mvnw spring-boot:run
```

Lệnh chạy không mở HTTP, tạo Admin rồi thoát. Email/mật khẩu lấy từ `.local/bootstrap.properties`; không hiện trong log. Mật khẩu cần ít nhất 12 ký tự, tối đa 72 byte UTF-8. Email được trim/chuyển chữ thường; mật khẩu chỉ lưu BCrypt với cost 12. Chạy lại không tạo trùng, không đổi mật khẩu của ADMIN và từ chối nếu email thuộc USER. Lỗi phải sửa cấu hình rồi chạy lại, không tự nâng quyền tài khoản khác. Chỉ chạy profile này khi cần bootstrap; chạy app thường với `dev`.

## Migration và dữ liệu

- `V1__foundation.sql`: users, topics, vocabulary, notebook_entries, InnoDB/utf8mb4, khóa/ràng buộc.
- `V2__demo_content.sql` trong `db/dev`: 3 chủ đề và 18 từ published theo đúng fixture Android, thêm 2 chủ đề và 2 từ draft/hidden. Không seed users.
- `V3__auth_sessions.sql`: thêm token_version và bảng refresh_tokens; không reset users/Admin.
- `V4__quiz.sql`: thêm quizzes, quiz_questions, quiz_attempts và quiz_answers. Migration chỉ tạo bảng, không seed Quiz hay sửa dữ liệu cũ. Hợp đồng API và quy tắc phiên bản nằm trong [đặc tả Quiz 3.1](../android-studio/spec.md#hợp-đồng-quiz-31-07112026).
- `V5__stories.sql` thêm stories, story_keywords, story_attempts và story_answers. Khóa ngoại ghép giữ từ khóa cùng chủ đề và câu trả lời cùng phiên bản với lượt làm.
- `V6__demo_stories.sql` trong `db/dev` nạp hai truyện đã xuất bản, mỗi truyện 10 câu.
- `V7__daily_plans.sql`: tạo phiếu ngày, nhiệm vụ, giao dịch điểm và phiên Flashcard. Để mở phiếu trên dữ liệu demo, cần xuất bản ít nhất một đề Quiz bằng Admin.
- `V8__daily_study_time.sql`: chuyển thời lượng phiếu sang mili giây và thêm phiên nhận tín hiệu học.
- Dev/integration mới nạp V2 và V6. Profile mặc định chỉ nạp schema, không nạp nội dung demo; không mặc định bật dev.
- Flyway lưu lịch sử, không lặp seed khi khởi động lại. Không sửa migration đã chạy; thay đổi tiếp theo phải tạo migration mới. Không dùng `ddl-auto=update/create` hoặc Flyway clean.
- JPA validate bảng User dùng cho bootstrap; ba bảng còn lại hiện được xác minh bằng SQL integration test. Chưa tạo entity/API rỗng cho các bước sau.
- Thời gian ghi UTC qua kết nối JDBC và JPA. FK dùng RESTRICT để tránh xóa dây chuyền, sổ tay có PK `(user_id,vocabulary_id)`.
- Database này cần MySQL 8.0.16 trở lên để CHECK được thực thi; đã kiểm tra trên 8.0.44. Không dùng MySQL 5.7 cho bước này.

## Build và test

```sh
./mvnw test
DB_INTEGRATION_ENABLED=true ./mvnw test
```

Lệnh đầu chạy test bootstrap/validation/limiter, bỏ qua integration nếu chưa cấu hình DB. Lệnh thứ hai chạy đầy đủ với MySQL thật qua `.local/test-database.properties`, dùng database **test riêng**. Test không dùng H2, không xóa database dev hoặc các database MAMP khác. Các phép ghi dữ liệu nghiệp vụ trong test được rollback; migration/seed và bộ đếm auto-increment vẫn tồn tại ở database test.

Bộ Backend hiện có 47 ca khi bật integration. Các ca tích hợp kiểm tra migration, ràng buộc MySQL, xác thực, phân quyền, xuất bản và thay phiên bản Quiz, đọc truyện và nộp bài EASY/HARD. Ca lỗi kết nối tạm thay credential trong pool của tiến trình test rồi khôi phục.

Muốn debug trong VS Code, chọn Java 21 trong Java: Configure Java Runtime; chạy main `EnglishBackendApplication` với biến môi trường `SPRING_PROFILES_ACTIVE=dev` trong cấu hình debug cục bộ. Không lưu password vào launch.json.

## Giải thích khi bảo vệ

- HTTP health đi qua SecurityFilterChain → HealthController → JdbcTemplate → MySQL; lỗi DB trả ApiError an toàn.
- Bootstrap đi qua runner → service có transaction → UserRepository → bảng users. BCrypt băm một chiều, không lưu mật khẩu gốc.
- Flyway quản lý phiên bản cấu trúc DB, JPA không tự sửa bảng. Seed là dữ liệu phát triển; dữ liệu thật và quyền truy cập của người học sẽ được làm ở 2.2–2.3.

Tham chiếu: [Spring Boot](https://docs.spring.io/spring-boot/system-requirements.html), [springdoc compatibility](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot), [VS Code Spring Boot](https://code.visualstudio.com/docs/java/java-spring-boot).


## Xác thực 2.2

| Endpoint | Dữ liệu | Kết quả |
| --- | --- | --- |
| POST /api/v1/auth/register | displayName, email, password | 201/message, không có token; Android về màn Login |
| POST /api/v1/auth/login | email, password | 200/AuthSession |
| POST /api/v1/auth/refresh | refreshToken | 200/AuthSession mới, token cũ chỉ dùng một lần |
| GET /api/v1/me | Bearer | UserProfile của chủ token |
| PATCH /api/v1/me | Bearer, displayName, avatarJpeg tùy chọn | UserProfile sau khi lưu. Ảnh JPEG vuông tối đa 256 × 256 px, 45 KiB, gửi dưới dạng Base64. Bỏ trường ảnh để giữ ảnh hiện có. |
| GET /api/v1/me/avatar | Bearer | Ảnh JPEG của chủ JWT trong trường json `jpeg` (Base64), 404 nếu chưa đặt ảnh. |
| PATCH /api/v1/me/password | Bearer, currentPassword, newPassword | 204, thu hồi mọi phiên |
| POST /api/v1/auth/logout | Bearer | 204, thu hồi mọi phiên |

AuthSession có accessToken/tokenType/expiresAt/refreshToken/refreshExpiresAt/user. UserProfile gồm id/email/displayName/avatarUrl/role; không có passwordHash. Email trim/chữ thường; mật khẩu đăng ký ít nhất 12 ký tự và tối đa 72 byte UTF-8. Register luôn tạo USER, không nhận quyền ADMIN từ Client.

JWT có hạn 1 giờ; refresh token có hạn 30 ngày từ lúc login, rotation không kéo dài hạn gốc. Server chỉ lưu SHA-256 hash của refresh token. Dùng lại token đã tiêu thụ sẽ thu hồi toàn bộ phiên; logout/đổi mật khẩu cũng vậy. Refresh rotation và thu hồi có transaction/khóa đồng thời; lỗi thu hồi phải commit trước khi trả 401. Không có OAuth provider, email reset hoặc website Admin ở bước này.

Trong Swagger, thực hiện register rồi login, copy accessToken vào **Authorize → bearerAuth** (chỉ token, không thêm chữ Bearer). Thử GET me; thử refresh bằng refreshToken để nhận cặp mới. Không đưa các token vào ảnh/báo cáo. 401 thiếu/sai phiên hoặc sai login; 403 sai quyền; 409 email trùng; 422 dữ liệu sai; 429 vượt giới hạn thử; 503 DB tạm lỗi. Mất DB không được trả 401 làm Client xóa phiên.

Limiter auth dùng bộ nhớ có giới hạn của một tiến trình local; cần kho giới hạn dùng chung khi triển khai nhiều Server. Giới hạn: register 20/phút/IP, login 10/phút/IP+email và 60/phút/IP, refresh 120/phút/IP. Không tin X-Forwarded-For khi chưa có cấu hình proxy tin cậy.

Để thử JWT hết hạn thật mà không đợi một giờ, chỉ trong dev có thể chạy thêm `--auth.access-seconds=20`; sau kiểm tra dừng tiến trình đó và chạy lại mặc định. Không đóng gói đè JAR đang chạy. Thời hạn refresh không thay đổi vì kiểm tra này.

Bằng chứng 2.2: [evidence/step-2.2](../evidence/step-2.2/README.md).


Android debug trên máy hiện tại dùng `http://127.0.0.1:8080/api/v1` qua ADB reverse. Sau khi mở máy ảo, chạy `"$HOME/Library/Android/sdk/platform-tools/adb" reverse tcp:8080 tcp:8080`, rồi Run app. Có thể chọn `-PauthBaseUrl=http://10.0.2.2:8080/api/v1` khi AVD hỗ trợ tuyến NAT chuẩn; AVD hiện tại đã được xác minh tuyến NAT lỗi, tuyến ADB reverse hoạt động. Chỉ debug cho phép HTTP tới hai host local này; Backend vẫn bind loopback, release không kế thừa cleartext.


## Thử API 2.3 trên Swagger

Khởi động Backend từ mã nguồn theo lệnh trên. Nếu đang chạy bản 2.2 ở cổng 8080, dừng bản đó trong terminal đã dùng để khởi động rồi chạy lại từ thư mục backend.

1. Đăng nhập bằng tài khoản A với `POST /api/v1/auth/login`, rồi dùng access token trong **Authorize**.
2. Gọi `GET /api/v1/topics` và `GET /api/v1/topics/{id}/vocabulary`. Với seed gốc, chủ đề 1 chứa từ ID 101.
3. Gọi `PUT /api/v1/me/notebook/101` hai lần. Cả hai trả 204. Gọi `GET /api/v1/me/notebook` để thấy một mục 101.
4. Đổi token sang tài khoản B. Đọc sổ tay riêng, gọi DELETE với cùng ID rồi lưu từ 101 cho B.
5. Đổi lại token A và bỏ lưu 101. Đọc lại bằng hai token để xác nhận chỉ mục của A bị xóa.

[Hợp đồng và bằng chứng 2.3](../evidence/step-2.3/README.md).

## API quản trị 2.4

Swagger liệt kê nhóm `/api/v1/admin/topics` và `/api/v1/admin/vocabulary`. Đăng nhập bằng tài khoản ADMIN rồi dùng access token trong **Authorize**. Hợp đồng, luồng chạy thử và kết quả kiểm tra nằm trong [mốc 2.4](../evidence/step-2.4/README.md).

## AI tra từ và luyện câu

Cấp `GEMINI_API_KEY` cho tiến trình Backend qua môi trường chạy hoặc kho bí mật. `GEMINI_MODEL` mặc định là `gemini-3.5-flash-lite`. Nếu thiếu khóa, các API AI trả `503 AI_PROVIDER_UNAVAILABLE` và Backend vẫn phục vụ các chức năng học khác. Các API AI dành cho tài khoản USER. Đặc tả request, response và mã lỗi nằm trong [hợp đồng 8.1](../android-studio/spec.md#hợp-đồng-ai-tra-từ-và-luyện-câu-81).

Tra từ và luyện câu dùng `GEMINI_FALLBACK_MODEL` (mặc định `gemini-3.6-flash`) khi model chính chưa trả kết quả sau 7 giây, ngắt kết nối, không còn khả dụng, hết hạn mức hoặc gặp lỗi máy chủ tạm thời. Nếu model chính vẫn đang xử lý, Backend dùng kết quả hợp lệ đầu tiên trong hai lượt. Hai lượt gọi dùng chung tối đa 15 giây và tính một lượt theo tài khoản. Nếu chỉ cấu hình một model, Backend thử lại một lần khi gặp lỗi kết nối hoặc lỗi máy chủ tạm thời và vẫn còn đủ thời gian. Lỗi xác thực dịch vụ trả `503 AI_PROVIDER_AUTH`. Backend ghi model và trạng thái lỗi để chẩn đoán.

Sinh truyện và quiz trong trang quản trị ưu tiên `GEMINI_DRAFT_MODEL` (mặc định `gemini-3.5-flash-lite`). Khi Gemini quá tải, hết hạn mức model, phản hồi chậm hoặc trả bản nháp không hợp lệ, Backend có thể dùng model khác rồi thử lại model ưu tiên, tối đa 30 giây. Bản nháp chỉ được lưu sau khi qua kiểm tra.

Giới hạn 15 yêu cầu trong 60 giây được giữ trong bộ nhớ của một tiến trình Backend, theo ID tài khoản. Giới hạn bắt đầu lại khi khởi động lại Backend. Nếu chạy nhiều instance, cần chuyển bộ đếm sang nơi dùng chung để áp dụng đúng hạn mức trên tất cả instance.

Kiểm thử Backend dùng máy chủ Gemini giả lập và MySQL test. Xem [kết quả và cách chạy lại](../evidence/step-8.2/README.md).

## Email đặt lại mật khẩu

Profile `dev` đọc cấu hình SMTP từ `.local/mail.properties`. Dùng [cấu hình mẫu](config/mail.properties.example) để điền máy chủ, địa chỉ gửi và thông tin SMTP do nhà cung cấp cấp. Địa chỉ gửi cần được nhà cung cấp cho phép. Lưu tệp ngoài Git với quyền 600 và khởi động lại Backend sau khi cập nhật.

Các biến môi trường tương ứng gồm `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` và `AUTH_RESET_FROM`. Các tùy chọn SMTP/TLS trong mẫu áp dụng khi nhà cung cấp dùng STARTTLS. Dùng `auth.reset-pepper` để đặt khóa HMAC riêng nếu cần. Khi chưa cấu hình gửi, API yêu cầu mã trả `503 RESET_UNAVAILABLE`.

[Bằng chứng luồng Backend, SMTP cục bộ và Android](../evidence/step-10.4/README.md).
