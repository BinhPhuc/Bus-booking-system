# 6. Hướng dẫn chạy

## 6.1. Chọn cách chạy

| Cách chạy | Dịch vụ cần có | Địa chỉ API |
| --- | --- | --- |
| Toàn bộ bằng Docker Compose | PostgreSQL, Redis, Mailpit, Flyway, hai backend, nginx và bộ công cụ giám sát | http://localhost:8086/api |
| Java trực tiếp | PostgreSQL, Redis và Mailpit trong Compose. Maven Wrapper khởi động một backend với Flyway. | http://localhost:8085/api |

## 6.2. Yêu cầu môi trường

Cài Docker và Docker Compose để khởi động các dịch vụ. Cài thêm JDK 21 nếu chạy Java trực tiếp hoặc kiểm thử bằng Maven Wrapper. Các lệnh dưới đây dùng PowerShell ở thư mục gốc dự án. Trên Linux hoặc macOS, dùng `./mvnw` thay cho `.\mvnw.cmd`.

## 6.3. Chuẩn bị cấu hình

Sao chép [mẫu cấu hình](../.env.example) nếu chưa có `.env`.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Điền `JWT_SECRET` và `EMAIL_OTP_SECRET` bằng hai giá trị Base64 độc lập, mỗi giá trị giải mã ra ít nhất 32 byte ngẫu nhiên. Giữ `.env` ngoài Git.

Compose chỉ truyền các biến được khai báo trong [compose.app.yaml](../compose.app.yaml) vào backend. Trong mạng Compose, backend dùng `postgres:5432`, `redis:6379` và `mailpit:1025`. Khi chạy Java trực tiếp, Maven không tự đọc `.env`. URL và tài khoản PostgreSQL mẫu trong `.env.example` khác với [compose.yaml](../compose.yaml). Dùng cấu hình ở mục 6.5 để kết nối từ máy chủ.

## 6.4. Chạy toàn bộ bằng Docker Compose

```powershell
docker compose -f compose.yaml -f compose.app.yaml config --quiet
docker compose -f compose.yaml -f compose.app.yaml up -d --build
docker compose -f compose.yaml -f compose.app.yaml ps -a
docker compose -f compose.yaml -f compose.app.yaml logs --tail=100 migrate backend-1 backend-2 nginx
```

Service `migrate` phải thoát với mã 0. Khi cả hai backend báo `healthy`, mở [Swagger UI qua nginx](http://localhost:8086/swagger-ui/index.html) và [Mailpit](http://localhost:8025). Có thể xem số liệu qua [Prometheus](http://localhost:9090) và [Grafana](http://localhost:3000).

Dừng hệ thống và giữ lại các volume dữ liệu bằng lệnh sau.

```powershell
docker compose -f compose.yaml -f compose.app.yaml down
```

## 6.5. Chạy Spring Boot trực tiếp trên Windows

Chỉ khởi động các dịch vụ phụ trợ cần thiết. Nếu vừa chạy mục 6.4, dừng bộ Compose đó trước để tránh nhiều worker cùng xử lý thư khi thử nghiệm.

```powershell
docker compose up -d postgres redis mailpit
docker compose ps
```

Khai báo các biến trong cùng phiên PowerShell. Nhập mật khẩu tương ứng với `POSTGRES_PASSWORD` của database phát triển.

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/busbooking"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = Read-Host "Mật khẩu PostgreSQL dev"
$env:REDIS_HOST = "127.0.0.1"
$env:REDIS_PORT = "6379"

# Tạo hai secret độc lập dùng trong phiên demo.
# Giữ giá trị ổn định nếu muốn JWT/OTP còn hiệu lực sau restart.
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$jwtBytes = New-Object byte[] 32
$otpBytes = New-Object byte[] 32
$rng.GetBytes($jwtBytes)
$rng.GetBytes($otpBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
$env:EMAIL_OTP_SECRET = [Convert]::ToBase64String($otpBytes)
$rng.Dispose()
$env:JWT_ISSUER = "busbooking"
$env:JWT_EXPIRATION_MS = "86400000"

$env:SMTP_HOST = "127.0.0.1"
$env:SMTP_PORT = "1025"
$env:SMTP_AUTH = "false"
$env:SMTP_STARTTLS = "false"
$env:SMTP_FROM = "noreply@example.com"
$env:API_DOCS_ENABLED = "true"
$env:BOOTSTRAP_SUPER_ADMIN_ENABLED = "false"
```

Để tạo super admin đầu tiên, bật `BOOTSTRAP_SUPER_ADMIN_ENABLED=true` và đặt bốn biến `BOOTSTRAP_SUPER_ADMIN_EMAIL`, `BOOTSTRAP_SUPER_ADMIN_PASSWORD`, `BOOTSTRAP_SUPER_ADMIN_FULL_NAME` và `BOOTSTRAP_SUPER_ADMIN_PHONE` trước khi chạy. Bootstrap tạo tài khoản mới chưa xác minh và giữ nguyên quyền của các tài khoản hiện có. Xác minh OTP qua Mailpit trước khi đăng nhập, rồi đặt lại cờ thành `false` cho lần khởi động tiếp theo. Hai backend trong Compose tắt bootstrap.

```powershell
.\mvnw.cmd spring-boot:run
```

Khi chạy từ IDE, khai báo cùng các biến trong cấu hình chạy.

## 6.6. Kiểm tra sau khi khởi chạy

```powershell
$base = "http://localhost:8085"  # Dùng 8086 nếu chạy qua nginx
Invoke-RestMethod "$base/actuator/health/readiness"
Invoke-RestMethod "$base/api/trips?page=0&limit=20"
```

Swagger UI nằm tại `/swagger-ui/index.html`, đặc tả tại `/v3/api-docs`. Compose ứng dụng đã bật cả hai. Khi chạy riêng, đặt `API_DOCS_ENABLED=true` để bật.

### Thử luồng đặt vé

1. `POST /api/auth/register` — đăng ký một email thử nghiệm; chưa nhận JWT.
2. Mở Mailpit hoặc hộp thư đã cấu hình để lấy OTP; gọi `POST /api/auth/verify-email`.
3. `POST /api/auth/login` — nhận JWT, dùng Swagger **Authorize** với Bearer token.
4. `GET /api/auth/me`, `GET /api/locations`, `GET /api/trips` — kiểm tra xác thực và dữ liệu công khai.
5. `POST /api/bookings` — tạo booking cho chuyến còn ghế; kiểm tra xem/hủy booking theo quyền.
6. Dùng tài khoản có quyền phù hợp để thử API quản trị; `USER` không được truy cập endpoint chỉ dành cho `ADMIN`/`SUPER_ADMIN`.

[Tài liệu API](04-api-design.md) liệt kê 33 thao tác nghiệp vụ, quyền truy cập và những điểm cần lưu ý khi đọc [OpenAPI](openapi.json).

## 6.7. Kiểm thử và đo tải

Chuẩn bị PostgreSQL **riêng cho kiểm thử** theo [cấu hình CI](../.github/workflows/ci.yml). [Profile test](../src/main/resources/application-test.properties) dùng `localhost:55433/busbooking_test` và Redis database 1 ở cổng 6379 theo mặc định. Các test có thể xóa dữ liệu. Kiểm tra `TEST_DB_URL`, `TEST_DB_USERNAME` và `TEST_DB_PASSWORD` trước khi chạy.

```powershell
.\mvnw.cmd -B -ntp test
# Ba smoke test cần thêm Mailpit ở cổng 1025 và 8025
.\mvnw.cmd "-Dtest=AuthLiveHttpSmokeIT,SuperAdminLiveHttpSmokeIT,SmtpMailpitSmokeIT" test
.\mvnw.cmd -DskipTests clean package
```

Xem [baseline pha 2](../load-tests/results/phase2_baseline/REPORT.md) và [kết quả trước và sau refactor](../load-tests/results/mvc/REPORT.md) để chọn dữ liệu và kịch bản tương ứng.

## 6.8. Xử lý lỗi thường gặp

| Hiện tượng | Cần kiểm tra |
| --- | --- |
| Không kết nối được database | Kiểm tra cổng host, tên database, tài khoản và mật khẩu. Backend trong Compose dùng tên service `postgres`. |
| Flyway báo sai checksum hoặc thiếu bảng | Đối chiếu [các migration](../src/main/resources/db/migration/) với `flyway_schema_history` và log của `migrate`. Giữ nguyên migration đã áp dụng. |
| Lỗi xác thực khi khởi động | Kiểm tra hai khóa JWT và OTP có khác nhau, đúng Base64 và đủ dài. |
| Không nhận OTP | Kiểm tra kết nối SMTP từ backend, worker và bảng `email_outbox`. Với Mailpit, tắt SMTP auth và STARTTLS. |
| HTTP `401` hoặc `403` | Kiểm tra JWT, trạng thái tài khoản, email đã xác minh, vai trò và quyền sở hữu vé. |
| HTTP `429` khi thử xác thực | Chờ hết cửa sổ giới hạn tần suất. |
| HTTP `503` khi đặt vé | Kiểm tra `Retry-After`, thời gian chờ khóa, số thao tác ghi đồng thời và kết nối PostgreSQL. |
