# Kế hoạch đơn giản hóa cấu trúc Bus Booking System

## Mục tiêu

Đơn giản hóa cấu trúc hiện tại để người đọc có thể đi từ endpoint đến câu truy vấn qua đúng ba tầng **Controller → Service → Repository**. Bỏ các port và adapter hiện có. Không tạo thêm port, adapter hoặc lớp trung gian chỉ để chuyển tiếp lời gọi, kể cả dưới tên khác.

| Tầng | Trách nhiệm |
| --- | --- |
| Controller | Nhận HTTP, kiểm tra đầu vào, gọi service và trả DTO cùng mã HTTP. |
| Service | Xử lý quy tắc nghiệp vụ, điều phối cache và quản lý giao dịch của từng thao tác. |
| Repository | Truy cập PostgreSQL qua Spring Data JPA hoặc trực tiếp qua `EntityManager` hay `JdbcTemplate` khi cần truy vấn riêng. |

Ví dụ sau refactor, từ `AdminLocationController.create()` có thể đi thẳng đến `LocationService.create()` rồi `LocationRepository.saveAndFlush()`. Chính `LocationRepository` là interface Spring Data mà service sử dụng.

Giữ hợp đồng REST, phân quyền, quy tắc nghiệp vụ và schema hiện hành. DTO, entity, mapper, cấu hình, bảo mật, cache và worker gửi email là các thành phần hỗ trợ. Giữ chúng ở nơi có trách nhiệm cụ thể.

## Tiến độ và cách tiếp tục

- **Mốc khảo sát** — Nhánh `dev` tại `079c111`.
- **Trạng thái** — Hoàn thành đợt 3 ngày 13/12/2026 trên nhánh `refactor/simplify-mvc-architecture`, bắt đầu từ `3d5b647`. Cả 290 test đều đạt.
- **Việc tiếp theo** — Đợt 4. Kiểm tra nhánh và workspace, khởi động môi trường test theo đợt 0 rồi rà soát các luồng dùng chung repository người dùng và vai trò trước khi chuyển xác thực, phân quyền và email.

Đầu mỗi phiên, đọc mục này, kiểm tra `git status` và đối chiếu mã nguồn với ô chưa hoàn thành đầu tiên. Khi hoàn tất từng việc, đổi `[ ]` thành `[x]`. Ghi kết quả kiểm thử ngay dưới đợt tương ứng, gồm lệnh đã chạy, số test đạt, lỗi và phần còn thiếu. Cuối phiên, cập nhật **Trạng thái** và **Việc tiếp theo** để lần sau tiếp tục đúng chỗ. Giữ ô kiểm chứng ở trạng thái mở nếu chưa chạy được hoặc còn lỗi.

## Đợt 0 — Ghi nhận hiện trạng

- [x] Khảo sát luồng từ controller qua service, port, adapter đến Spring Data hoặc JDBC trên `dev` tại `079c111`. Xác định các xử lý cần giữ khi gỡ lớp trung gian, gồm khóa dòng, ánh xạ lỗi, cache và giao dịch outbox.
- [x] Ghi lại nhánh và commit ngay trước khi sửa mã. Đối chiếu thay đổi phát sinh từ mốc khảo sát, nhất là các nơi dùng chung repository.
- [x] Chuẩn bị Java 21, PostgreSQL test và Redis theo [cấu hình test](src/main/resources/application-test.properties) và [CI](.github/workflows/ci.yml).
- [x] Chạy `./mvnw -B -ntp test` trước khi sửa. Ghi kết quả và các lỗi có sẵn để so sánh sau refactor.

### Kết quả trước refactor ngày 12/12/2026

- **Mã nguồn** — `dev` tại `079c1115a8341d5b361de2bacc0b28243e058b89`. Mã nguồn, test, POM và cấu hình CI trùng mốc khảo sát. `LocationService` và `RouteService` cùng dùng `LocationRepository`. `TripService` và `BookingService` cùng dùng `TripRepository` và `BookingRepository`.
- **Môi trường** — Temurin 21.0.11, Maven Wrapper 3.9.16, profile `test`. Dùng Podman chạy hai image của CI trên localhost vì Docker chưa chạy. PostgreSQL 16.16 dùng `busbooking_test` tại cổng `55433`. Flyway áp dụng thành công 18 migration đến V19 trên database trống. Redis 8.4.10 dùng cổng `6379`, database `1`. Hai container tạm đã được dừng và tự xóa sau khi chạy.
- **Kiểm thử** — `./mvnw -B -ntp test` trả về `BUILD SUCCESS` sau 34,659 giây. Đối chiếu 38 báo cáo XML trong `target/surefire-reports/` với 38 lớp test. Tổng cộng **285/285 đạt**, 0 thất bại, 0 lỗi, 0 bỏ qua. Ba lớp `*SmokeIT` nằm ngoài phạm vi lệnh CI này.
- **Mốc so sánh cho đợt 1** — 28/28 đạt, gồm `LocationServiceTest` (6), `RouteServiceTest` (9), `LocationManagementIntegrationTest` (7) và `RouteManagementIntegrationTest` (6).

## Đợt 1 — Địa điểm

- [x] Dùng một `LocationRepository` kế thừa `JpaRepository`. Chuyển cả `LocationService` và `RouteService` sang dùng trực tiếp repository này.
- [x] Chuyển xử lý trùng địa điểm, địa điểm đang được sử dụng và bản ghi không tồn tại về service. Giữ đúng mã lỗi HTTP khi nhiều yêu cầu ghi đồng thời.
- [x] Đưa việc gọi `LocationListCache` vào service. Giữ điều kiện đọc cache cho danh sách đầy đủ và chỉ xóa cache sau khi giao dịch ghi commit thành công.
- [x] Gỡ port và adapter địa điểm, cập nhật mapper, mock và test liên quan. Kiểm tra từ controller có thể lần đến truy vấn qua ba tầng đã định.
- [x] Chạy `LocationServiceTest`, `RouteServiceTest`, `LocationManagementIntegrationTest` và `RouteManagementIntegrationTest`. Kiểm tra phân trang, tạo trùng, xóa địa điểm đã có tuyến và làm mới cache.

### Kết quả đợt 1 ngày 12/12/2026

- **Cấu trúc** — `LocationService` và `RouteService` dùng trực tiếp [LocationRepository](src/main/java/com/example/busbooking/repository/LocationRepository.java). Đã gỡ port, adapter và mapper riêng của địa điểm. Các truy vấn giữ nguyên như ở đợt 0.
- **Kiểm thử địa điểm và tuyến** — `./mvnw -B -ntp clean test -Dtest=LocationServiceTest,RouteServiceTest,LocationManagementIntegrationTest,RouteManagementIntegrationTest` đạt **29/29**. Hai yêu cầu tạo trùng đồng thời nhận một HTTP 201 và một HTTP 409. Xóa địa điểm đang được tuyến tham chiếu trả HTTP 409. Test mới xác nhận giao dịch đọc được dữ liệu vừa ghi, Redis vẫn giữ danh sách đã commit và PostgreSQL hoàn tác dữ liệu khi rollback.
- **Kiểm thử toàn dự án** — `./mvnw -B -ntp test` đạt **286/286** trên 38 lớp, 0 thất bại, 0 lỗi, 0 bỏ qua. `CoreCatalogWorkflowIntegrationTest` kiểm tra cả phân trang địa điểm. Đã dừng và xóa các container test tạm.

## Đợt 1.5 — Tổ chức lại package

- [x] Đặt `controller/`, `service/`, `repository/`, `entity/` và `enums/` ngay dưới `com.example.busbooking`. Dùng class `@Service` trực tiếp.
- [x] Chia DTO theo `dto/<nghiệp vụ>/request` và `dto/<nghiệp vụ>/response`. Đặt phân trang và phản hồi lỗi vào `dto/common`. Gộp các command và kết quả trùng dữ liệu vào DTO tương ứng.
- [x] Đưa tài liệu OpenAPI của xác thực, hồ sơ và phân quyền vào `controller/docs`. Gom cache, bộ lọc, validation và xử lý lỗi về `cache/`, `filter/`, `annotation/validator/` và `exception/handler/`.
- [x] Cập nhật các package test, cấu hình Spring và tên enum trong JPQL. Kiểm tra đường dẫn file và khai báo package.
- [x] So sánh OpenAPI trước và sau khi di chuyển. Chạy lại bộ test từ bản build sạch.

### Kết quả đợt 1.5 ngày 13/12/2026

- **Cấu trúc** — 228 file Java có khai báo package khớp đường dẫn. Đã bỏ 9 kiểu command và 8 mapper DTO. Luồng địa điểm dùng chung `LocationResponse` cho danh sách trong Redis và phản hồi HTTP.
- **Hợp đồng API** — So sánh JSON từ `/v3/api-docs` trước và sau trên profile `test`. Cả 40 thao tác, 25 đường dẫn và 34 schema đều khớp. Phép so sánh loại trường `servers` vì hai lần chạy dùng cổng tạm khác nhau.
- **Kiểm thử** — `./mvnw -B -ntp clean test` đạt **286/286** trên 38 lớp, 0 thất bại, 0 lỗi, 0 bỏ qua.

Trong đợt 2–4, chuyển từng nhóm còn dùng `business/port`, `data/adapter`, `data/mapper` và `domain/model` sang cấu trúc mới. Gộp model vào entity hoặc DTO phù hợp cùng lúc với việc chuyển repository của nhóm đó. Dùng [LocationService](src/main/java/com/example/busbooking/service/LocationService.java) làm ví dụ.

## Đợt 2 — Nhà xe, xe và tuyến

- [x] Chuyển `OperatorService` sang dùng trực tiếp `OperatorRepository`. Giữ kiểm tra trùng và điều kiện ngừng hoạt động của nhà xe.
- [x] Chuyển `VehicleService` sang dùng trực tiếp repository xe và nhà xe. Giữ các ràng buộc về định danh xe, sức chứa và chuyến liên quan.
- [x] Chuyển `RouteService` sang dùng trực tiếp `RouteRepository`. Giữ kiểm tra hai đầu tuyến, tuyến trùng và điều kiện thay đổi tuyến đã có chuyến.
- [x] Cập nhật các nơi dùng chung repository, kể cả `TripService`, rồi gỡ port và adapter tương ứng trong từng bước.
- [x] Chạy unit test của ba service, các integration test quản lý nhà xe, xe, tuyến và `CoreCatalogWorkflowIntegrationTest`. Kiểm tra cả cập nhật đồng thời.

### Kết quả đợt 2 ngày 13/12/2026

- **Cấu trúc** — Ba service dùng trực tiếp `OperatorRepository`, `VehicleRepository` và `RouteRepository`. Đã gỡ 3 port, 3 adapter, 3 mapper lưu trữ và 4 model trùng dữ liệu. JPA quản lý quan hệ giữa xe và nhà xe, giữa tuyến và hai địa điểm qua `@ManyToOne`. Giữ nguyên schema. Cả 216 file Java có khai báo package khớp đường dẫn.
- **Kiểm thử đợt 2** — `./mvnw -B -ntp test -Dtest=OperatorServiceTest,VehicleServiceTest,RouteServiceTest,AdminTripServiceTest,OperatorManagementIntegrationTest,VehicleManagementIntegrationTest,RouteManagementIntegrationTest,CoreCatalogWorkflowIntegrationTest,AdminManagementIntegrationTest` đạt **85/85**. Với mỗi loại nhà xe, xe và tuyến, hai yêu cầu tạo trùng đồng thời nhận một HTTP 201 và một HTTP 409. Khi đổi nhà xe hoặc điểm đi, phản hồi API và khóa ngoại trong PostgreSQL đều khớp dữ liệu mới.
- **Khóa dòng** — Khi đổi xe cho chuyến, `TripService` khóa chuyến, tuyến rồi xe trước khi đếm số ghế đã đặt. Test tích hợp xác nhận đặt vé và đổi xe đồng thời vẫn giữ đúng giới hạn ghế. Đã sửa kỳ vọng nhầm trong unit test hủy chuyến ở lần chạy đầu. Khi hủy, service chỉ khóa chuyến rồi kiểm tra số ghế đã đặt.
- **Hợp đồng API** — So sánh `/v3/api-docs` trên profile `test` trước và sau đợt 2. Cả 25 đường dẫn, 40 thao tác và 34 schema đều khớp khi bỏ qua `servers` do cổng tạm khác nhau.
- **Kiểm thử toàn dự án** — `./mvnw -B -ntp clean test` đạt **286/286** trên 38 lớp, 0 thất bại, 0 lỗi, 0 bỏ qua. Đã dừng hai container PostgreSQL và Redis tạm.

## Đợt 3 — Chuyến xe, đặt vé và hủy vé

- [x] Chuyển `TripService` và `BookingService` sang dùng trực tiếp `TripRepository` và `BookingRepository`. Gỡ các port và adapter tương ứng, chuyển các kiểm tra trong `TripRepositoryAdapterTest` sang nơi chứa logic mới.
- [x] Giữ bộ lọc ngày theo múi giờ Việt Nam, phân trang, truy vấn đếm và việc tải lại quan hệ khi đổi tuyến hoặc xe. Kiểm tra cache tìm chuyến theo từng trang, TTL 45 giây và trường hợp sắp khởi hành.
- [x] Giữ PostgreSQL làm nguồn xác thực số ghế khi ghi. Bảo toàn thứ tự khóa dòng, cập nhật ghế và ghi booking trong cùng giao dịch cho cả đặt và hủy vé.
- [x] Kiểm tra giới hạn đặt vé đồng thời và metric thời gian chờ khóa. Chạy test service, controller, quản trị chuyến và `TripBookingIntegrationTest`.
- [x] Xác minh đặt đồng thời không bán vượt ghế, hủy chỉ hoàn ghế một lần, lưu vé thất bại sẽ rollback số ghế và dữ liệu cache cũ không quyết định kết quả đặt vé.

### Kết quả đợt 3 ngày 13/12/2026

- **Cấu trúc** — `TripService` và `BookingService` dùng trực tiếp [TripRepository](src/main/java/com/example/busbooking/repository/TripRepository.java) và [BookingRepository](src/main/java/com/example/busbooking/repository/BookingRepository.java). Đã gỡ 2 port, 2 adapter, 2 mapper và 4 model trùng dữ liệu. Chuyển các kiểm tra khoảng ngày từ `TripRepositoryAdapterTest` sang `TripServiceTest`. Giữ nguyên schema.
- **Tìm chuyến** — `TripService` đọc cache theo bộ lọc và trang. Đã kiểm tra giờ Việt Nam, khoảng từ đầu ngày đến trước đầu ngày tiếp theo, phân trang và tổng kết quả. Redis giữ TTL 45 giây và bỏ qua trang có chuyến sắp khởi hành. Khi đổi tuyến hoặc xe, phản hồi và khóa ngoại trong PostgreSQL đều phản ánh quan hệ mới.
- **Giao dịch** — Test mới tái hiện lỗi JPA trả về 10 ghế sau khi đã đặt 3 trong 10 ghế trong cùng giao dịch. Đã thay câu lệnh cập nhật hàng loạt bằng thay đổi trên `TripEntity` đang khóa rồi gọi `flush()` trước khi ghi vé. SQL cập nhật ghế kiểm tra cả ID và số ghế trước đó. Đặt rồi hủy trong cùng giao dịch cho kết quả 10 → 7 → 10.
- **Tranh chấp** — Khi đặt, khóa dòng chuyến. Khi hủy, khóa vé rồi khóa chuyến. Các test xác nhận chỉ một người đặt được ghế cuối, hai giao dịch hủy cùng vé chỉ hoàn ghế một lần, lỗi lưu vé hoàn tác số ghế và cache cũ không quyết định kết quả đặt vé. Đã kiểm tra timer `booking.trip.lock.wait` cho cả hai thao tác. Khi hết lượt ghi, POST và DELETE trả HTTP 503 với `BOOKING_BUSY`, GET vẫn đọc được vé.
- **Kiểm thử đợt 3** — `./mvnw -B -ntp test -Dtest=TripServiceTest,AdminTripServiceTest,BookingServiceTest,AdminBookingServiceTest,BookingControllerTest,AdminManagementIntegrationTest,TripBookingIntegrationTest -Dlogging.level.org.hibernate.SQL=DEBUG` đạt **85/85**. Đã đối chiếu SQL khóa dòng và điều kiện ghi số ghế.
- **Kiểm thử toàn dự án** — `./mvnw -B -ntp clean test` đạt **290/290** trên 37 lớp, 0 thất bại, 0 lỗi, 0 bỏ qua. OpenAPI trước và sau khớp cả 25 đường dẫn, 40 thao tác và 34 schema khi bỏ qua `servers` do cổng tạm khác nhau. Đã dừng hai container test tạm.
- **Còn lại ở đợt 5** — Đo lại RPS, p95 và tỷ lệ lỗi theo baseline pha 2 vì truy vấn tìm chuyến và cách ghi ghế đã thay đổi.

## Đợt 4 — Tài khoản, phân quyền và email

- [ ] Chuyển các luồng đăng ký, đăng nhập, hồ sơ, khởi tạo super admin và phân quyền sang dùng trực tiếp repository người dùng và vai trò. Giữ ánh xạ lỗi ràng buộc duy nhất từ PostgreSQL.
- [ ] Đưa truy vấn JDBC quản lý vai trò, xác thực email và outbox vào các lớp `@Repository` tương ứng. Giữ ranh giới giao dịch, `FOR UPDATE SKIP LOCKED` và cơ chế thử lại khi gửi email lỗi.
- [ ] Dùng trực tiếp các thành phần JWT, BCrypt, HMAC và SMTP hiện có. Cập nhật cấu hình Spring, mock, spy và dữ liệu kiểm thử rồi gỡ các port và adapter còn lại.
- [ ] Chạy các bộ test xác thực, phân quyền, hồ sơ, bootstrap và lưu trữ. Kiểm tra đăng ký đồng thời, hết hạn OTP, gửi lại mã và xử lý outbox khi SMTP lỗi.

## Đợt 5 — Nghiệm thu

- [ ] Rà soát `src/main` và `src/test` bằng `rg 'business\.port|data\.adapter|RepositoryAdapter' src/main src/test`. Xóa tham chiếu cũ và kiểm tra thủ công từng service gọi trực tiếp repository chứa truy vấn.
- [ ] Cập nhật sơ đồ và hướng dẫn đọc mã tại `README.md`, `docs/03-system-architecture.md` và `docs/05-source-code-design.md` theo cấu trúc đã triển khai.
- [ ] Chạy lại `./mvnw -B -ntp test` và đối chiếu kết quả với đợt 0. Xác minh URL, JSON, mã HTTP, quyền truy cập, tính nhất quán dữ liệu và schema.
- [ ] Build JAR bằng `./mvnw -DskipTests clean package`.
- [ ] Nếu thay đổi truy vấn hoặc cách xử lý trên luồng tải chính, đo trước và sau bằng cùng dữ liệu, kịch bản, cấu hình tải và môi trường theo [baseline pha 2](load-tests/results/phase2_baseline/REPORT.md). Ghi RPS, p95, tỷ lệ lỗi, kết quả kiểm tra tính đúng và phép đo còn thiếu. Nếu không cần đo lại, ghi lý do khi đóng mục này.
