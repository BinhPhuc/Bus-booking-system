| Mục | Vấn đề | Trạng thái | Cách xử lý |
| --- | --- | --- | --- |
| A1 | API trả toàn bộ danh sách trong một lần gọi. Các truy vấn tìm chuyến và tra cứu vé thiếu index. | Đã triển khai | Đã thêm index cho bảng `trips` và `bookings`. Tìm chuyến, lịch sử đặt vé cá nhân và sáu danh sách quản trị đều hỗ trợ `page` và `limit`. [Lịch sử đặt vé](requests/booking.http) mặc định dùng `GET /api/users/me/bookings?page=0&limit=20`, tối đa 100 vé mỗi trang. |
| A2 | Mỗi lần xem địa điểm hoặc tìm lại cùng một chuyến, hệ thống đều truy vấn PostgreSQL. | Đã triển khai | Dùng Spring Cache và Redis để lưu danh sách địa điểm không có từ khóa trong 24 giờ và kết quả tìm chuyến theo bộ lọc và trang trong 45 giây. Xóa cache địa điểm sau khi thêm, sửa hoặc xóa thành công. |
| A3 | Khi nhiều người đặt cùng một chuyến, các yêu cầu chờ khóa có thể chiếm hết kết nối PostgreSQL và làm chậm các API khác. | Đã triển khai | Mỗi backend mặc định cho phép 6 lượt đặt hoặc hủy vé đồng thời. Yêu cầu chờ quá 500 ms để đến lượt hoặc quá 2 giây để lấy khóa sẽ nhận `503`. Hệ thống vẫn khóa dòng chuyến và cập nhật ghế cùng với vé trong một giao dịch tại PostgreSQL. |
| A4 | Gửi lại yêu cầu đặt vé sau khi mất kết nối có thể tạo vé trùng và trừ ghế hai lần. | Đã triển khai | `POST /api/bookings` nhận header tùy chọn `Idempotency-Key`. Nếu cùng người dùng gửi lại cùng khóa và nội dung, hệ thống trả vé đã tạo. Nếu nội dung thay đổi, hệ thống trả `409`. |
| A5 | Thiếu số liệu để xác định nguyên nhân gây chậm và khó lần theo các dòng log của cùng một yêu cầu. | Đã triển khai | Prometheus thu thập số liệu Actuator và Micrometer từ hai backend. [Dashboard Grafana](monitoring/README.md) hiển thị lưu lượng, độ trễ p95, tỷ lệ lỗi 5xx và số kết nối HikariCP. Dùng `X-Correlation-ID` trong phản hồi để tra trường `correlationId` trong log JSON đã che dữ liệu nhạy cảm. |
| A6 | Mỗi backend đếm yêu cầu xác thực riêng và nhận IP của nginx, khiến giới hạn theo IP người dùng thiếu chính xác. | Đã triển khai | Hai backend dùng chung bộ đếm Redis theo từng API xác thực và IP do nginx chuyển qua `X-Forwarded-For`. [API trả `429` khi vượt hạn mức](requests/rate-limit.http). Nếu Redis gặp lỗi hoặc circuit breaker đang mở, API trả `503` kèm `Retry-After: 5`. |
| A7 | Hệ thống phụ thuộc vào một backend, thiếu kiểm tra sức khỏe và quy trình kiểm thử tự động. | Đã triển khai | Docker Compose chạy Flyway riêng, kiểm tra trạng thái sẵn sàng của hai backend rồi khởi động nginx để phân tải. GitHub Actions chạy test và build Docker image. |
| A8 | Cấu hình SMTP phụ thuộc vào profile `dev`, gây lỗi khi chạy bằng Docker Compose. | Đã triển khai | Bỏ profile `dev`, chuyển cấu hình SMTP sang biến môi trường và dùng Mailpit để thử gửi thư trong Docker Compose. |
| B1 | Đăng ký phải chờ gửi OTP. Khi SMTP gặp lỗi, người dùng có thể nhận thông báo thất bại dù tài khoản đã được tạo. | Đã triển khai | Khi đăng ký hoặc yêu cầu gửi lại mã, hệ thống ghi yêu cầu gửi thư vào `email_outbox` trong cùng giao dịch với dữ liệu xác minh. Tiến trình nền gửi OTP và tự động thử lại nếu gửi lỗi. |
| B2 | Mỗi yêu cầu có JWT hợp lệ đều phải đọc lại thông tin người dùng từ PostgreSQL. | Đã triển khai | Lưu email và vai trò theo ID người dùng trong Redis, mặc định 60 giây. Xóa cache sau khi đổi quyền thành công. Nếu thiếu dữ liệu hoặc đọc Redis gặp lỗi, hệ thống truy vấn PostgreSQL. |

## So sánh bốn hướng đặt vé trên Kaggle

Sau khi push, mở [notebook pha 2](load-tests/notebook/busbooking-kaggle-cpu-test-phase2.ipynb) của nhánh cần đo trong phiên CPU mới, bật Internet, để trống **Add Input** và chọn **Run All**. Bước 4 in commit dùng để build JAR và lấy script. Nếu dùng lại cùng một notebook, chỉ cần đổi `REPO_REF` ở bước 0 sang nhánh tương ứng.

| Nhánh | ZIP mặc định ở bước 14 |
| --- | --- |
| `refactor/simplify-mvc-architecture` | `busbooking_phase2_00_semaphore.zip` |
| `experiment/booking-redis-lua` | `busbooking_phase2_01_redis_lua.zip` |
| `experiment/booking-redis-lock` | `busbooking_phase2_02_redis_lock.zip` |
| `experiment/booking-postgres-conditional-update` | `busbooking_phase2_03_postgres_conditional_update.zip` |

Giữ mặc định để đo cả bốn hướng trên một backend, cùng dữ liệu và mức tải. Kiểm tra CPU, RAM và cấu hình trong `manifest.json` trước khi đối chiếu. Trong `REPORT.md`, so sánh RPS thành công, p95 và tỷ lệ lỗi khi đặt cùng chuyến, tranh 40 ghế và đặt hoặc hủy trên chuyến B khi chuyến A quá tải. Tách lỗi 503 khỏi phản hồi 409 hết ghế và kiểm tra số chuyến lệch ghế. Nếu tắt cờ thử nghiệm để đo thêm trên cùng nhánh, ZIP có hậu tố `_off`.
