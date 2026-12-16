# 5. Tổ chức mã nguồn

Để tìm nơi xử lý một yêu cầu, bắt đầu từ phương thức HTTP và URL trong [danh sách API](04-api-design.md). Mở controller tương ứng, đi đến phương thức của service rồi đọc truy vấn tại repository. Ví dụ, với lỗi hết ghế, mở `BookingService.create`. Để biết truy vấn khóa chuyến nào, mở `TripRepository.findByIdForUpdate`.

## 5.1. Bản đồ package

Mã Java bắt đầu tại [com.example.busbooking](../src/main/java/com/example/busbooking/). [BusBookingApplication](../src/main/java/com/example/busbooking/BusBookingApplication.java) khởi động Spring Boot.

```text
com.example.busbooking
├── controller/        HTTP, gồm cả controller quản trị và xử lý lỗi
│   └── docs/          Khai báo OpenAPI cho xác thực, hồ sơ và vai trò
├── service/           Quy tắc nghiệp vụ, giao dịch và điều phối gửi OTP
├── repository/        Spring Data JPA và truy vấn SQL dùng JdbcTemplate
├── entity/            Các lớp ánh xạ bảng bằng JPA
├── dto/               Dữ liệu nhận và trả theo nhóm nghiệp vụ
│   ├── booking/       request/ và response/ cho đặt vé
│   ├── common/        PageResponse và ErrorResponse
│   └── ...            auth, user, location, operator, route, vehicle, trip
├── enums/             Vai trò và trạng thái
├── annotation/        AuthField và validator/
├── cache/             Cache tìm chuyến và danh sách địa điểm
├── config/            Cấu hình Spring và các thuộc tính ứng dụng
├── filter/            Bộ lọc HTTP và giới hạn đồng thời khi ghi vé
├── security/          JWT, tài khoản hiện tại, mật khẩu, OTP và ratelimit/
├── notification/      Worker và SMTP
├── exception/         Lỗi nghiệp vụ và handler/
└── util/              Nhận diện vi phạm ràng buộc database
```

### Đọc các lớp dùng Lombok

Khi thấy `@RequiredArgsConstructor`, đọc các trường `final` chưa khởi tạo để biết Spring truyền những gì vào constructor. Ví dụ, [BookingController](../src/main/java/com/example/busbooking/controller/BookingController.java) nhận `BookingService` qua constructor do Lombok tạo lúc biên dịch.

Các entity dùng `@Getter` và chỉ mở `@Setter` trên những trường cho phép sửa riêng lẻ. Những thao tác như `reserveSeats`, `restoreSeats` và `cancel` vẫn nằm trong entity. Constructor có xử lý riêng, chẳng hạn tính tổng tiền vé hoặc chuẩn hóa email, được viết tường minh.

## 5.2. Tra cứu theo nghiệp vụ

Các tên lớp trong bảng nằm ngay dưới [controller/](../src/main/java/com/example/busbooking/controller/), [service/](../src/main/java/com/example/busbooking/service/) và [repository/](../src/main/java/com/example/busbooking/repository/).

| Chức năng | Controller | Service | Repository |
| --- | --- | --- | --- |
| Địa điểm | `LocationController`, `AdminLocationController` | `LocationService` | `LocationRepository` |
| Nhà xe | `AdminOperatorController` | `OperatorService` | `OperatorRepository` |
| Xe | `AdminVehicleController` | `VehicleService` | `VehicleRepository`, `OperatorRepository` |
| Tuyến | `AdminRouteController` | `RouteService` | `RouteRepository`, `LocationRepository` |
| Chuyến | `TripController`, `AdminTripController` | `TripService` | `TripRepository`, `RouteRepository`, `VehicleRepository`, `BookingRepository` |
| Vé, lịch sử và tra cứu quản trị | `BookingController`, `AdminBookingController` | `BookingService` | `BookingRepository`, `TripRepository` |
| Đăng ký, đăng nhập, tài khoản hiện tại | `AuthController` | `AuthService` | `UserRepository`, `RoleRepository` |
| Ghi tài khoản chờ xác minh, kiểm tra và gửi lại OTP | `AuthController` | `EmailVerificationService` | `UserRepository`, `EmailVerificationRepository`, `EmailOutboxRepository` |
| Hồ sơ | `UserController` | `UserService` | `UserRepository` |
| Đổi vai trò | `RoleManagementController` | `RoleManagementService` | `RoleManagementRepository`, `UserRepository` |

Hai luồng khởi chạy ngoài HTTP cũng dùng các repository này.

- [UserConfig](../src/main/java/com/example/busbooking/config/UserConfig.java) gọi [BootstrapSuperAdminService](../src/main/java/com/example/busbooking/service/BootstrapSuperAdminService.java) khi bật khởi tạo super admin. Service dùng chung `EmailVerificationService.register` với đăng ký thông thường.
- [EmailOutboxWorker](../src/main/java/com/example/busbooking/notification/EmailOutboxWorker.java) gọi [EmailOutboxDispatcher](../src/main/java/com/example/busbooking/service/EmailOutboxDispatcher.java) theo lịch. Dispatcher dùng `EmailOutboxRepository` để nhận từng yêu cầu gửi email.

## 5.3. Ba ví dụ đọc mã

### Đặt vé · `POST /api/bookings`

1. [BookingController.create](../src/main/java/com/example/busbooking/controller/BookingController.java) kiểm tra [BookingRequest](../src/main/java/com/example/busbooking/dto/booking/request/BookingRequest.java) bằng `@Valid` và lấy ID người dùng từ `Authentication`.
2. [BookingService.create](../src/main/java/com/example/busbooking/service/BookingService.java) mở giao dịch. [TripRepository.findByIdForUpdate](../src/main/java/com/example/busbooking/repository/TripRepository.java) lấy chuyến với khóa ghi. Service kiểm tra trạng thái và số ghế trước khi gọi [TripEntity.reserveSeats](../src/main/java/com/example/busbooking/entity/TripEntity.java).
3. Service gọi `tripRepository.flush()` rồi [BookingRepository.save](../src/main/java/com/example/busbooking/repository/BookingRepository.java). Phương thức `save` được kế thừa từ `JpaRepository`. [BookingResponse.from](../src/main/java/com/example/busbooking/dto/booking/response/BookingResponse.java) tạo DTO trả về cho controller.
4. Mở [TripBookingIntegrationTest](../src/test/java/com/example/busbooking/integration/TripBookingIntegrationTest.java) để xem kiểm thử tranh chấp ghế, hủy vé, quyền sở hữu và rollback khi lưu vé lỗi.

### Tìm chuyến · `GET /api/trips`

[TripController.searchTrips](../src/main/java/com/example/busbooking/controller/TripController.java) dùng [PageResponse.request](../src/main/java/com/example/busbooking/dto/common/PageResponse.java) để kiểm tra `page` và `limit`. [TripService.searchTrips](../src/main/java/com/example/busbooking/service/TripService.java) truyền hàm đọc dữ liệu cho [TripSearchCache](../src/main/java/com/example/busbooking/cache/TripSearchCache.java). Khi cần truy vấn, service lấy giờ Việt Nam và chuyển ngày tìm kiếm thành khoảng từ đầu ngày đến trước đầu ngày tiếp theo.

Đọc cả `value` và `countQuery` của [TripRepository.search](../src/main/java/com/example/busbooking/repository/TripRepository.java) khi thay đổi điều kiện lọc. Truy vấn lấy dữ liệu dùng `JOIN FETCH` để đọc tuyến, hai địa điểm, xe và nhà xe. Truy vấn đếm phải áp dụng cùng điều kiện để `totalElements` khớp với `content`. [TripServiceTest](../src/test/java/com/example/busbooking/service/TripServiceTest.java) kiểm tra cách truyền tham số và xử lý kết quả.

### Đăng ký · `POST /api/auth/register`

[AuthController](../src/main/java/com/example/busbooking/controller/AuthController.java) nhận DTO. [AuthService](../src/main/java/com/example/busbooking/service/AuthService.java) chuẩn hóa đầu vào, lấy vai trò `USER` và băm mật khẩu. [EmailVerificationService.register](../src/main/java/com/example/busbooking/service/EmailVerificationService.java) ghi người dùng qua `UserRepository` rồi dùng [EmailVerificationRepository](../src/main/java/com/example/busbooking/repository/EmailVerificationRepository.java) và [EmailOutboxRepository](../src/main/java/com/example/busbooking/repository/EmailOutboxRepository.java) để xếp yêu cầu gửi OTP.

Để kiểm tra số lần nhập sai OTP, đọc `EmailVerificationService.verify`. `noRollbackFor` giữ lại số lần sai khi phương thức ném `InvalidVerificationCodeException`. [AuthPersistenceIntegrationTest](../src/test/java/com/example/busbooking/repository/AuthPersistenceIntegrationTest.java) và [AuthServiceIntegrationTest](../src/test/java/com/example/busbooking/integration/AuthServiceIntegrationTest.java) kiểm tra dữ liệu thực trong PostgreSQL.

## 5.4. Khi sửa hoặc thêm chức năng

- **HTTP** — Đặt request và response theo tính năng trong [dto/](../src/main/java/com/example/busbooking/dto/). Dùng các trường DTO để quy định JSON. Đối chiếu quyền tại [SecurityConfig](../src/main/java/com/example/busbooking/config/SecurityConfig.java) và cách trả lỗi tại [GlobalExceptionHandler](../src/main/java/com/example/busbooking/exception/handler/GlobalExceptionHandler.java).
- **Nghiệp vụ** — Đặt kiểm tra quyền trên dữ liệu và phạm vi giao dịch trong service. Khi sửa thao tác ghi, xem lại thứ tự khóa, điều kiện rollback và thời điểm cập nhật cache trong [tài liệu kiến trúc](03-system-architecture.md).
- **Truy vấn** — Service dùng trực tiếp repository chứa truy vấn. Tám repository kế thừa `JpaRepository`. Ba lớp dùng `JdbcTemplate` là `EmailVerificationRepository`, `EmailOutboxRepository` và `RoleManagementRepository`. Không tạo thêm port, adapter hoặc lớp chỉ chuyển tiếp lời gọi.
- **Schema** — Thêm file mới vào [db/migration/](../src/main/resources/db/migration/) khi cần thay đổi schema. Giữ nguyên các migration đã áp dụng và kiểm tra ánh xạ entity trên PostgreSQL.

## 5.5. Chọn test để chạy

Mã kiểm thử tại [src/test/java/com/example/busbooking](../src/test/java/com/example/busbooking/). Chuẩn bị PostgreSQL test riêng và Redis theo [hướng dẫn chạy](06-running-guide.md).

| Phần thay đổi | Test nên đọc trước |
| --- | --- |
| Danh mục và quan hệ giữa các bảng | [CoreCatalogWorkflowIntegrationTest](../src/test/java/com/example/busbooking/integration/CoreCatalogWorkflowIntegrationTest.java) và các lớp `*ManagementIntegrationTest` |
| Cập nhật, hủy chuyến và tra cứu vé | [AdminManagementIntegrationTest](../src/test/java/com/example/busbooking/integration/AdminManagementIntegrationTest.java) |
| Tìm chuyến, đặt và hủy vé | [TripBookingIntegrationTest](../src/test/java/com/example/busbooking/integration/TripBookingIntegrationTest.java) |
| JWT, đăng nhập và OTP | [JwtAuthIntegrationTest](../src/test/java/com/example/busbooking/integration/JwtAuthIntegrationTest.java) và [AuthHttpIntegrationTest](../src/test/java/com/example/busbooking/controller/AuthHttpIntegrationTest.java) |
| Hồ sơ và quyền quản trị | [ProfileAndRolesIntegrationTest](../src/test/java/com/example/busbooking/controller/ProfileAndRolesIntegrationTest.java) |

```bash
./mvnw -B -ntp -Dtest=BookingServiceTest,TripBookingIntegrationTest test
./mvnw -B -ntp test
```

Lệnh đầu tập trung vào đặt vé và tìm chuyến. Lệnh sau chạy bộ test mặc định của CI. Các lớp `*SmokeIT` cần chạy riêng khi đã có Mailpit.
