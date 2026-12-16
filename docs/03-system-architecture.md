# 3. Kiến trúc hệ thống

Backend Spring Boot phục vụ API đặt vé xe khách. Mỗi yêu cầu nghiệp vụ đi qua **Controller → Service → Repository**. PostgreSQL giữ dữ liệu chính. Redis giảm số truy vấn đọc lặp lại. Việc gửi OTP chạy nền để thời gian phản hồi đăng ký ít phụ thuộc vào SMTP.

## 3.1. Từ HTTP đến dữ liệu

```mermaid
flowchart LR
    H[HTTP] --> F[Spring Security] --> C[Controller]
    C --> S[Service] --> R[Repository] --> P[(PostgreSQL)]
    S --> K[Cache] --> D[(Redis)]
    W[EmailOutboxWorker] --> E[EmailOutboxDispatcher]
    E --> R
    E --> M[SMTP]
```

| Thành phần | Trách nhiệm | Ví dụ |
| --- | --- | --- |
| [Controller](../src/main/java/com/example/busbooking/controller/) | Đọc URL, tham số và DTO đầu vào, lấy danh tính người gọi, trả DTO và mã HTTP | `BookingController.create` trả `201` |
| [Service](../src/main/java/com/example/busbooking/service/) | Kiểm tra quy tắc, quyết định khi nào đọc cache và xác định phạm vi giao dịch | `BookingService.create` trừ ghế và tạo vé trong cùng giao dịch |
| [Repository](../src/main/java/com/example/busbooking/repository/) | Thực hiện truy vấn qua Spring Data JPA hoặc `JdbcTemplate` | `TripRepository.findByIdForUpdate` khóa dòng chuyến |

Controller công khai và controller quản trị có thể dùng chung service. Chẳng hạn, `TripController` và `AdminTripController` cùng gọi `TripService`. Các lớp hỗ trợ bảo mật, cache và gửi thư có nhiệm vụ riêng. Xem [hướng dẫn đọc mã](05-source-code-design.md) để tra cứu theo endpoint.

## 3.2. Đặt vé và hủy vé

Khi nhiều người đặt cùng một chuyến, **số ghế trong PostgreSQL sau khi khóa dòng chuyến** quyết định ai đặt được vé. Hai backend dùng chung cơ sở dữ liệu nên quy tắc này vẫn đúng khi nginx chuyển yêu cầu tới các tiến trình khác nhau.

```mermaid
sequenceDiagram
    participant C as BookingController
    participant S as BookingService
    participant T as TripRepository
    participant B as BookingRepository
    C->>S: create(userId, request)
    S->>T: findByIdForUpdate(tripId)
    T-->>S: Chuyến đã khóa
    alt Chuyến hợp lệ và đủ ghế
        S->>T: Trừ ghế trên entity và flush()
        S->>B: save(booking)
        B-->>S: Vé đã lưu
        S-->>C: BookingResponse sau commit
    else Không đủ ghế
        S-->>C: InsufficientSeatsException
        Note over C: Handler trả 409
    end
```

- **Tạo vé** — [BookingService](../src/main/java/com/example/busbooking/service/BookingService.java) yêu cầu số lượng dương, chuyến `SCHEDULED` và đủ ghế. Vé lưu đơn giá tại thời điểm đặt. `flush()` gửi thay đổi số ghế xuống PostgreSQL trước khi lưu vé. Nếu ghi vé thất bại, cả giao dịch được hoàn tác.
- **Hủy vé** — Service khóa vé trước, kiểm tra chủ vé hoặc quyền quản trị rồi khóa chuyến. Số ghế sau khi hoàn phải nằm trong sức chứa của xe. Chuyển vé sang `CANCELLED` và hoàn ghế diễn ra trong cùng giao dịch. Hủy lại trả `400`.
- **Quản lý chuyến** — Khi đổi xe, `TripService` tính số ghế còn lại từ sức chứa xe mới và tổng số ghế đã xác nhận. Chuyến còn vé `CONFIRMED` không thể bị hủy.
- **Giới hạn tranh chấp** — [BookingConcurrencyLimiter](../src/main/java/com/example/busbooking/filter/BookingConcurrencyLimiter.java) giới hạn mặc định 6 thao tác tạo hoặc hủy vé đồng thời trên mỗi backend, trước khi mở giao dịch. Chờ quá 500 ms trả `503` kèm `Retry-After: 1`. Cạn ghế trả `409 INSUFFICIENT_SEATS`.

Với mỗi chuyến, tổng `available_seats` và số ghế của các vé `CONFIRMED` phải bằng sức chứa của xe. [Kiểm thử tích hợp](../src/test/java/com/example/busbooking/integration/TripBookingIntegrationTest.java) và [báo cáo tải](../load-tests/results/mvc/REPORT.md) kiểm tra tính nhất quán khi nhiều người cùng đặt.

## 3.3. Dữ liệu đọc và cache

| Yêu cầu | Cách đọc | Khi dữ liệu thay đổi |
| --- | --- | --- |
| `GET /api/trips` | [TripSearchCache](../src/main/java/com/example/busbooking/cache/TripSearchCache.java) dùng khóa theo bộ lọc, trang và kích thước trang. Thời hạn tối đa 45 giây. | Bỏ qua việc lưu trang có chuyến sắp khởi hành trong khoảng này. Đặt hoặc hủy vé có thể khiến số ghế hiển thị trên trang cũ chậm cập nhật. |
| `GET /api/trips/{tripId}` | Đọc chi tiết trực tiếp từ PostgreSQL. | Truy vấn lại khi có yêu cầu mới. |
| `GET /api/locations` | [LocationListCache](../src/main/java/com/example/busbooking/cache/LocationListCache.java) lưu danh sách công khai không lọc trong 24 giờ. | Sau khi giao dịch thay đổi địa điểm thành công, service đánh dấu cache hết hiệu lực. Redis kiểm tra dấu này trước khi ghi để tránh đưa dữ liệu cũ vào lại. |

Khi Redis gặp lỗi đọc, service vẫn có thể lấy dữ liệu từ PostgreSQL. Tìm chuyến chỉ trả các chuyến `SCHEDULED` chưa khởi hành, sắp theo giờ khởi hành rồi theo ID. Trang đầu là `page=0`, mặc định `limit=20` và tối đa 100 phần tử.

## 3.4. Đăng ký và xác minh email

1. [AuthService](../src/main/java/com/example/busbooking/service/AuthService.java) chuẩn hóa dữ liệu và băm mật khẩu bằng BCrypt. [EmailVerificationService](../src/main/java/com/example/busbooking/service/EmailVerificationService.java) lưu tài khoản, yêu cầu xác minh và một dòng `email_outbox` trong cùng giao dịch. Đăng ký thành công trả `201`. Yêu cầu gửi lại mã trả `202`.
2. [EmailOutboxWorker](../src/main/java/com/example/busbooking/notification/EmailOutboxWorker.java) trên mỗi backend gọi [EmailOutboxDispatcher](../src/main/java/com/example/busbooking/service/EmailOutboxDispatcher.java). [EmailOutboxRepository](../src/main/java/com/example/busbooking/repository/EmailOutboxRepository.java) dùng `FOR UPDATE SKIP LOCKED` để nhận công việc đến hạn và cập nhật lần thử kế tiếp.
3. Dispatcher phát mã, lưu HMAC vào `email_verifications` và gửi thư qua SMTP bên ngoài giao dịch. OTP có hiệu lực 10 phút từ khi phát mã. Khi gửi thành công, worker xóa yêu cầu tương ứng.
4. Nếu SMTP lỗi, lượt xử lý hiện tại dừng. Mặc định hệ thống thử tối đa 5 lần, với các khoảng chờ 30, 60, 120 và 240 giây trước các lần thử lại. Vì vậy khi điều tra thư đến chậm, cần xem cả hàng đợi và kết quả gửi thư.
5. Khi OTP đúng, service đánh dấu email đã xác minh và xóa yêu cầu xác minh trong một giao dịch. Sau đó người dùng có thể đăng nhập.

## 3.5. Xác thực, phân quyền và lỗi

[SecurityConfig](../src/main/java/com/example/busbooking/config/SecurityConfig.java) khai báo các URL công khai và vai trò cần thiết cho từng phương thức HTTP. [JwtAuthenticationFilter](../src/main/java/com/example/busbooking/filter/JwtAuthenticationFilter.java) kiểm tra Bearer token. [CurrentUserLoader](../src/main/java/com/example/busbooking/security/CurrentUserLoader.java) đọc tài khoản và vai trò hiện tại bằng `UserRepository`. Service kiểm tra thêm các điều kiện gắn với dữ liệu, chẳng hạn chủ sở hữu vé và điều kiện nâng quyền.

Giới hạn tần suất đăng ký, đăng nhập và OTP được đếm trong Redis theo IP và endpoint, nên các backend dùng chung một bộ đếm. Khi Redis lỗi, các API bị giới hạn tạm trả `503` kèm `Retry-After: 5`, vì không kiểm tra được quota. Circuit breaker (Resilience4j) mở khi Redis lỗi hoặc chậm liên tục, để trả `503` ngay mà không giữ thread chờ timeout; sau 5 giây nó thử lại. Khi chạy sau nginx, IP client lấy từ `X-Forwarded-For` (`server.forward-headers-strategy=native`, chỉ bật trong `compose.app.yaml`). Vượt giới hạn trả `429`. Lỗi từ bộ lọc bảo mật, controller và đường dẫn xử lý lỗi của Spring đều dùng định dạng [ErrorResponse](../src/main/java/com/example/busbooking/dto/common/ErrorResponse.java). Xem [hợp đồng API](04-api-design.md) để phân biệt `401`, `403` và lỗi nghiệp vụ.

## 3.6. Triển khai và theo dõi

```mermaid
flowchart TB
    Client --> N["nginx · 8086"]
    N --> A["backend-1 · 8085"]
    N --> B["backend-2 · 8085"]
    A & B --> PG[(PostgreSQL)]
    A & B --> Redis[(Redis)]
    A & B --> Mailpit
    Flyway --> PG
    Grafana --> Prometheus
    Prometheus -->|Actuator| A & B
```

[Compose hạ tầng](../compose.yaml) cung cấp PostgreSQL, Redis, Mailpit và các dịch vụ giám sát. [Compose ứng dụng](../compose.app.yaml) chạy `migrate` một lần trước hai backend. Các backend kiểm tra schema khi khởi động. [nginx](../nginx/nginx.conf) đợi hai backend sẵn sàng rồi phân phối yêu cầu lần lượt giữa chúng. Khi chạy Java trực tiếp, Flyway mặc định chạy trong ứng dụng.

[Prometheus](../monitoring/prometheus.yml) thu thập `/actuator/prometheus` của từng backend. Khi đặt vé chậm, đối chiếu thời gian chờ khóa `booking.trip.lock.wait` với `booking.concurrency.active` và `booking.concurrency.rejected`. Với OTP, theo dõi `email.outbox.deliveries` cùng số dòng chờ trong `email_outbox`. Xem [hướng dẫn chạy](06-running-guide.md) và [thiết kế cơ sở dữ liệu](02-database-design.md).
