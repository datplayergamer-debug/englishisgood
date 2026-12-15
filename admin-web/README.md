# Website Admin

Website quản lý chủ đề, từ vựng và Quiz bằng tài khoản ADMIN. React, TypeScript và Vite chạy riêng với Spring Boot. MySQL do MAMP chạy.

## Chạy trong VS Code

1. Mở MAMP và chọn **Start Servers**.
2. Mở terminal tại thư mục gốc dự án. Nếu cổng 8080 đang chạy bản Backend cũ, dừng bản đó bằng Ctrl+C trong terminal đã khởi động nó. Chạy Backend từ mã nguồn.

   ```sh
   cd backend
   export JAVA_HOME=$(/usr/libexec/java_home -v 21)
   SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
   ```

3. Mở terminal thứ hai tại thư mục gốc dự án và chạy.

   ```sh
   cd admin-web
   npm ci
   npm run dev
   ```

4. Mở [Website Admin](http://127.0.0.1:5173) và đăng nhập bằng tài khoản ADMIN đã tạo ở 2.1. Xem hướng dẫn bootstrap nếu máy chưa có tài khoản. [Backend README](../backend/README.md#khởi-tạo-admin-chủ-động)

Vite chỉ lắng nghe trên loopback và chuyển tiếp `/api` đến Backend ở `127.0.0.1:8080`. Có thể đặt `ADMIN_API_TARGET=http://127.0.0.1:18084` khi chạy một Backend kiểm thử riêng ở cổng khác. `npm run build` kiểm tra TypeScript và xuất bản build vào `dist/`.

## Thử luồng quản trị

1. Trong **Chủ đề**, chọn **Tạo chủ đề** và lưu bản nháp. Thử xuất bản ngay để xem thông báo cần có ít nhất một từ đã xuất bản.
2. Tại dòng chủ đề, chọn **Từ vựng**, rồi dùng **Nhập từ JSON** để nhập và xuất bản từ cho chủ đề đó.
3. Quay lại **Chủ đề** và xuất bản chủ đề. Có thể đối chiếu bằng tài khoản USER trên [Swagger](http://127.0.0.1:8080/swagger-ui/index.html) qua `GET /api/v1/topics` và `GET /api/v1/topics/{id}/vocabulary`.
4. Sửa nghĩa rồi gọi lại API từ vựng để thấy dữ liệu mới. Thử **Ẩn** từ cuối cùng để thấy chủ đề biến mất khỏi danh mục người học. Khi ẩn chủ đề, các từ bên trong cũng biến mất khỏi API học. Bản ghi sổ tay được giữ lại và có thể hiện lại khi nội dung được xuất bản.
5. Thử tải lại trang để thấy màn đăng nhập. Khi đang mở tab, web tự gia hạn JWT bằng refresh token. Nút **Đăng xuất** thu hồi mọi phiên của tài khoản theo quy tắc 2.2.

Dùng chủ đề tự tạo khi thử. Có thể chọn **Ẩn** khi thử xong. API quản trị và bằng chứng chạy thật nằm trong [mốc 2.4](../evidence/step-2.4/README.md).

## Nhập từ vựng theo nhóm từ Word Atlas

1. Mở **Từ vựng → Nhập từ JSON** và chọn tệp `word-atlas-vi.json` đã có trường `meaningVi`. Chọn nhóm nguồn như `travel` và chủ đề đích như **Du lịch và khám phá**.
2. Lọc theo trình độ hoặc tìm từ tiếng Anh. Tích từng dòng hoặc dùng **Số từ chọn nhanh** để chọn số mục đầu tiên theo bộ lọc. Danh sách giữ các từ đã tích khi chuyển trang hoặc đổi bộ lọc trong cùng nhóm.
3. Bấm **Xem trước khi nhập** để kiểm tra các mục đã chọn. Sau đó bấm **Nhập và xuất bản** để công khai các từ hợp lệ. Một từ Word Atlas đã xoá có thể nhập lại với cùng ID nguồn và giữ nguyên ID trong ứng dụng. Hệ thống bỏ qua các mục đang trùng hoặc có lỗi. Có thể chọn tiếp nhóm khác trong cùng tệp.
4. Người học thấy từ mới khi chủ đề đích đã được xuất bản. Nếu chủ đề còn ở trạng thái nháp hoặc đang ẩn, hãy xuất bản chủ đề để hiển thị trên Android.

Mỗi lượt chọn tối đa 2.000 mục. Dữ liệu do Word Atlas contributors cung cấp theo CC BY 4.0 và đã được bổ sung bản dịch tiếng Việt. [Nguồn và giấy phép](https://github.com/designfuchen/word-atlas/blob/main/CONTENT_LICENSE.md)

## Soạn và xuất bản Quiz

1. Mở **Quiz** và chọn **Sinh đề bằng AI** để tạo bản nháp theo chủ đề. Bạn có thể chỉnh tiêu đề, câu hỏi, phương án và đáp án trong bản nháp.
2. Lưu bản nháp rồi chọn **Xuất bản** ở dòng đề. Người học chỉ thấy đề khi chủ đề cũng đã xuất bản. Có thể kiểm tra bằng hai GET Quiz trên Swagger.
3. Chọn **Sửa qua bản nháp** để cập nhật đề đã công khai. Sau khi xuất bản bản sửa, danh sách gắn nhãn **Đã thay thế** cho đề gốc. Dùng **Xem** để mở lại nội dung gốc hoặc **Ẩn** để gỡ phiên bản hiện tại khỏi API người học.

[Kết quả kiểm tra 3.2](../evidence/step-3.2/README.md).

### Sinh đề bằng AI

Trong mục **Quiz**, bấm **Sinh đề bằng AI**, chọn chủ đề và **Số lượng câu hỏi**, rồi bấm **Sinh bản nháp**. Bạn có thể chọn từ 4 đến 20 câu tùy số từ vựng đã xuất bản. Mỗi câu dùng một từ và nghĩa khác nhau trong chủ đề. Backend tạo câu chọn nghĩa từ kho từ và gọi Gemini viết câu điền từ. Bản nháp tự lưu và mở trong trình sửa.

Đọc lại câu và đáp án, đặc biệt những câu điền từ có thể chấp nhận nhiều cách trả lời. Bấm **Xuất bản** ngay trong màn sửa để lưu chỉnh sửa và công khai đề, hoặc bấm **Lưu bản nháp** để xuất bản sau. Android chọn đề công khai khi người học bấm **Quiz** trong chủ đề. Cấu hình `GEMINI_API_KEY` ở Backend để dùng nút sinh đề. [Cấu hình Gemini](../backend/README.md#ai-tra-từ-và-luyện-câu)
