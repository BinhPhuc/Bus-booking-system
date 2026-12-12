# Đọc mã nguồn Bus Booking System khi đã quen MVC

Nếu bạn đã quen với `Controller → Service → Repository` trong Spring Boot, hãy bắt đầu từ `api/controller/` và `business/service/`. Điểm khác biệt rõ nhất nằm ở phần truy cập dữ liệu. Service gọi một **port**, tức interface mô tả thao tác nó cần. Một **adapter** triển khai interface đó bằng công nghệ lưu trữ cụ thể, chẳng hạn Spring Data JPA.

## Đối chiếu thư mục

Các đường dẫn Java trong bảng tính từ `src/main/java/com/example/busbooking/`.

| Thành phần bạn đã quen | Thư mục trong dự án | Khi nào cần mở |
| --- | --- | --- |
| Controller | `api/controller/` | Tìm endpoint, dữ liệu được nhận và phương thức Service được gọi. |
| Request/Response DTO | `api/dto/`, `api/mapper/`, `api/validation/` | Xem các trường mà API nhận và trả về, cách chuyển đổi DTO và các ràng buộc đầu vào. |
| Service | `business/service/` | Đọc quy tắc của từng ca sử dụng, chẳng hạn đặt vé, hủy vé hoặc tìm chuyến. Một số ca sử dụng có kiểu đầu vào và kết quả riêng tại `business/command/` và `business/result/`. |
| Interface Repository mà Service gọi | `business/port/repository/` | Xem Service cần thao tác dữ liệu nào. Ví dụ `BookingRepository` khai báo `save(Booking)`. |
| Lớp triển khai Repository | `data/adapter/` | Xem thao tác trong port được triển khai ra sao. Ví dụ `BookingRepositoryAdapter` chuyển đổi dữ liệu rồi gọi Spring Data JPA. |
| Spring Data Repository | `data/repository/` | Tìm các interface `JpaRepository` và truy vấn JPA, chẳng hạn `SpringDataBookingRepository`. |
| Model nghiệp vụ | `domain/model/`, `domain/enums/`, `domain/exception/` | Xem các khái niệm như `Booking`, `Trip`, trạng thái `BookingStatus` và lỗi `InsufficientSeatsException`. |
| Entity JPA | `data/entity/`, `data/mapper/` | Xem cách ánh xạ bảng và chuyển đổi giữa model nghiệp vụ với entity. Ví dụ `BookingEntity` ánh xạ bảng `bookings`. |

Các thư mục hỗ trợ thường gặp khi đọc mã nguồn gồm `security/` cho JWT và phân quyền, `notification/` cho gửi email, `config/` cho cấu hình Spring và `exception/` cho phản hồi lỗi HTTP. Schema được quản lý bằng Flyway trong `src/main/resources/db/migration/`. Mã kiểm thử nằm ở `src/test/`.

## Lần theo một yêu cầu đặt vé

1. **Controller.** `BookingController.create()` nhận `POST /api/bookings`, kiểm tra `BookingRequest` và truyền thông tin đặt vé vào `BookingService.create()`. [Mã nguồn BookingController](../src/main/java/com/example/busbooking/api/controller/BookingController.java#L27)
2. **Service.** Trong một giao dịch, `BookingService.create()` khóa dòng của chuyến xe, kiểm tra trạng thái và số ghế, trừ ghế rồi tạo đối tượng `Booking`. Để lưu vé, Service gọi `bookingRepository.save(booking)` qua interface `BookingRepository`. [Mã nguồn BookingService](../src/main/java/com/example/busbooking/business/service/BookingService.java#L44)
3. **Adapter và JPA.** Spring cung cấp `BookingRepositoryAdapter` làm triển khai của `BookingRepository`. Adapter dùng `BookingPersistenceMapper` để chuyển `Booking` thành `BookingEntity`, gọi `SpringDataBookingRepository` để lưu vào PostgreSQL, rồi chuyển kết quả về `Booking`. [Mã nguồn BookingRepositoryAdapter](../src/main/java/com/example/busbooking/data/adapter/BookingRepositoryAdapter.java#L15) · [Mã nguồn SpringDataBookingRepository](../src/main/java/com/example/busbooking/data/repository/SpringDataBookingRepository.java#L13)
4. **Phản hồi HTTP.** Khi Service trả kết quả, Controller dùng `BookingDtoMapper` để chuyển `Booking` thành `BookingResponse` và trả HTTP `201`. [Mã nguồn BookingDtoMapper](../src/main/java/com/example/busbooking/api/mapper/BookingDtoMapper.java#L8)

## Dữ liệu đặt vé qua từng tầng

| Kiểu dữ liệu | Ai sử dụng? | Mục đích |
| --- | --- | --- |
| `BookingRequest` và `BookingResponse` | API | Định nghĩa dữ liệu client gửi và nhận. |
| `Booking` | Service và repository port | Biểu diễn một lượt đặt vé trong nghiệp vụ. |
| `BookingEntity` | Adapter và Spring Data JPA | Ánh xạ dữ liệu của lượt đặt vé vào bảng PostgreSQL. |

Khi mở một tính năng mới, hãy tìm endpoint trong **Controller**, đọc quy tắc trong **Service**, rồi theo **port → adapter → Spring Data repository** nếu cần xem cách đọc hoặc ghi dữ liệu. Ví dụ, câu hỏi “khi nào hệ thống báo hết ghế?” dẫn bạn đến `BookingService`, còn câu hỏi “truy vấn nào khóa dòng chuyến xe?” dẫn bạn qua `TripRepository` đến `TripRepositoryAdapter` và `SpringDataTripRepository`.

Đọc thêm về các package và quy tắc phụ thuộc trong dự án. [Tổ chức mã nguồn](05-source-code-design.md)
