# Bus Booking System

Backend REST đặt vé xe khách dùng Java 21, Spring Boot, PostgreSQL và Redis. Người dùng có thể tìm chuyến, đặt vé, xem lịch sử và hủy vé. Quản trị viên quản lý danh mục và lịch chạy.

[Chạy thử](#chạy-thử-với-docker-compose) · [Kiến trúc](docs/03-system-architecture.md) · [Đọc mã nguồn](docs/05-source-code-design.md) · [API](docs/04-api-design.md) · [Kết quả đo tải](load-tests/results/mvc/REPORT.md)

## Chạy thử với Docker Compose

1. Tạo `.env` từ [`.env.example`](.env.example) nếu chưa có. Điền `JWT_SECRET` và `EMAIL_OTP_SECRET` bằng hai giá trị Base64 độc lập. Có thể chạy `openssl rand -base64 32` hai lần. Giữ các giá trị này trên máy.
2. Từ thư mục gốc, chạy hai lệnh sau.

```bash
docker compose -f compose.yaml -f compose.app.yaml up -d --build
docker compose -f compose.yaml -f compose.app.yaml ps -a
```

[`compose.yaml`](compose.yaml) khởi động hạ tầng. [`compose.app.yaml`](compose.app.yaml) bổ sung Flyway, hai backend và nginx. Sau khi `migrate` thoát với mã 0 và cả hai backend báo `healthy`, có thể thử tìm chuyến.

```bash
curl -fsS 'http://localhost:8086/api/trips?page=0&limit=20'
```

Database mới có thể trả về `content: []`. Mở [Swagger UI](http://localhost:8086/swagger-ui/index.html) để đăng ký, lấy OTP trong [Mailpit](http://localhost:8025), xác minh email rồi đăng nhập. Khi chạy Java trực tiếp, backend dùng cổng `8085`. Xem [hướng dẫn chạy](docs/06-running-guide.md) để cấu hình môi trường và khởi tạo super admin.

## Quyền truy cập

| Người gọi | Chức năng |
| --- | --- |
| Khách | Xem địa điểm, tìm và xem chuyến, đăng ký, xác minh email và đăng nhập |
| `USER` | Quản lý hồ sơ, đặt vé, xem lịch sử, xem và hủy vé của mình |
| `ADMIN` | Quản lý hồ sơ, nhà xe, xe, địa điểm, tuyến, chuyến và tra cứu hoặc hủy vé |
| `SUPER_ADMIN` | Các chức năng quản trị và quyền đổi vai trò giữa `USER` và `ADMIN` |

## Đọc mã theo luồng yêu cầu

Mỗi endpoint nghiệp vụ đi qua ba tầng **Controller → Service → Repository**. Controller nhận HTTP và trả DTO. Service xử lý quy tắc nghiệp vụ, giao dịch và cache. Repository dùng Spring Data JPA hoặc `JdbcTemplate` để truy cập PostgreSQL.

```mermaid
flowchart LR
    HTTP["POST /api/bookings"] --> C[BookingController]
    C --> S[BookingService]
    S -->|Khóa chuyến và ghi số ghế| T[TripRepository]
    S -->|Lưu vé| B[BookingRepository]
    T --> DB[(PostgreSQL)]
    B --> DB
```

- **Đặt vé** — [BookingController](src/main/java/com/example/busbooking/controller/BookingController.java) gọi [BookingService](src/main/java/com/example/busbooking/service/BookingService.java). Service khóa dòng chuyến bằng [TripRepository](src/main/java/com/example/busbooking/repository/TripRepository.java), trừ ghế và lưu vé qua [BookingRepository](src/main/java/com/example/busbooking/repository/BookingRepository.java) trong cùng giao dịch.
- **Tìm chuyến** — [TripService](src/main/java/com/example/busbooking/service/TripService.java) dùng Redis theo bộ lọc và trang trong tối đa 45 giây. Khi đặt vé, PostgreSQL quyết định số ghế còn trống.
- **Xác thực JWT** — [CurrentUserLoader](src/main/java/com/example/busbooking/security/CurrentUserLoader.java) dùng `@Cacheable` để lưu principal theo ID người dùng trong Redis. [RoleManagementService](src/main/java/com/example/busbooking/service/RoleManagementService.java) dùng `@CacheEvict` để vô hiệu hóa cache sau khi giao dịch đổi quyền thành công. Thời hạn mặc định là 60 giây. Đặt `AUTH_PRINCIPAL_CACHE_TTL=0` để luôn đọc PostgreSQL.
- **Xác minh email** — [EmailVerificationService](src/main/java/com/example/busbooking/service/EmailVerificationService.java) ghi tài khoản, yêu cầu xác minh và hàng đợi email cùng lúc. [EmailOutboxDispatcher](src/main/java/com/example/busbooking/service/EmailOutboxDispatcher.java) phát mã và gửi thư qua SMTP sau đó.

Xem [bảng tra cứu theo nghiệp vụ](docs/05-source-code-design.md) để tìm các lớp liên quan và test tương ứng. [Tài liệu API](docs/04-api-design.md) mô tả 33 thao tác nghiệp vụ và các giới hạn của [bản OpenAPI](docs/openapi.json).

## Kiểm thử và đóng gói

Dùng JDK 21 và Maven Wrapper. [Profile test](src/main/resources/application-test.properties) mặc định kết nối PostgreSQL riêng tại `localhost:55433/busbooking_test` và Redis tại `localhost:6379`, database `1`. Xem [cấu hình CI](.github/workflows/ci.yml) để tạo môi trường tương ứng. Các test tích hợp tạo và xóa dữ liệu.

```bash
./mvnw -B -ntp test
./mvnw -DskipTests clean package
```

Trên Windows, thay `./mvnw` bằng `.\mvnw.cmd`. Ba lớp `*SmokeIT` chạy riêng với Mailpit. Các lệnh và kết quả nghiệm thu nằm trong [PLAN.md](PLAN.md).

## Tài liệu hai pha

| Chủ đề | Tài liệu |
| --- | --- |
| Bàn giao | [Phạm vi và yêu cầu](docs/01-overview-and-requirements.md) · [Thiết kế database](docs/02-database-design.md) · [Kết quả tải pha 1](load-tests/README.md) |
| Cải thiện kiến trúc | [Kế hoạch pha 2](docs/07-phase-2-architecture-improvement.md) · [Đối chiếu tại `079c111`](README-phase2.md) · [Các migration Flyway](src/main/resources/db/migration/) |
| Kiểm thử tải | [Baseline pha 2 trên Kaggle](load-tests/results/phase2_baseline/REPORT.md) · [Notebook](load-tests/notebook/busbooking-kaggle-cpu-test-phase2.ipynb) · [So sánh trước và sau refactor](load-tests/results/mvc/REPORT.md) |

Hai pha dùng dữ liệu và kịch bản tải khác nhau. Để đánh giá lần refactor này, dùng hai bản JAR được đo trong cùng môi trường ở báo cáo so sánh.
