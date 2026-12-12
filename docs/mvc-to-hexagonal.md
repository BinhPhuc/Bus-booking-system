# Đối chiếu cấu trúc trước và sau refactor

Tài liệu này giúp tra cứu tên cũ khi đọc lịch sử Git tại `079c111`. Mã hiện tại đi theo **Controller → Service → Repository**. Xem [hướng dẫn đọc mã](05-source-code-design.md) để tra cứu các tính năng và test tương ứng.

Các đường dẫn dưới đây tính từ [com.example.busbooking](../src/main/java/com/example/busbooking/).

| Tại `079c111` | Hiện tại |
| --- | --- |
| `api/controller/` | [controller/](../src/main/java/com/example/busbooking/controller/) |
| `api/dto/`, `api/mapper/`, `business/command/`, `business/result/` | [dto/](../src/main/java/com/example/busbooking/dto/) theo tính năng. Các DTO phản hồi có thể tạo trực tiếp từ entity. |
| `api/validation/` | [annotation/](../src/main/java/com/example/busbooking/annotation/) và quy tắc kiểm tra trong service |
| `business/service/` | [service/](../src/main/java/com/example/busbooking/service/) |
| `business/port/repository/`, `data/adapter/`, `data/repository/` | [repository/](../src/main/java/com/example/busbooking/repository/) chứa truy vấn JPA hoặc SQL |
| `domain/model/`, `data/entity/`, `data/mapper/` | [entity/](../src/main/java/com/example/busbooking/entity/) |
| `domain/enums/`, `domain/exception/` | [enums/](../src/main/java/com/example/busbooking/enums/) và [exception/](../src/main/java/com/example/busbooking/exception/) |

Ví dụ, trước đây `BookingService` gọi `BookingRepository` qua `BookingRepositoryAdapter` để đến `SpringDataBookingRepository`. Hiện [BookingService](../src/main/java/com/example/busbooking/service/BookingService.java) gọi thẳng [BookingRepository](../src/main/java/com/example/busbooking/repository/BookingRepository.java), một interface Spring Data. Đọc [TripRepository](../src/main/java/com/example/busbooking/repository/TripRepository.java) để xem truy vấn khóa dòng chuyến trong cùng giao dịch.
