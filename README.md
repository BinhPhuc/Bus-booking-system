# Báo cáo cải tiến kiến trúc hệ thống đặt vé xe khách

## 1. Các vấn đề của pha 1

- Danh sách chuyến và lịch sử vé quá lớn, tìm chuyến chậm.
- Hệ thống truy vấn lại cùng dữ liệu khi người dùng tìm chuyến hoặc xem địa điểm.
- Mỗi yêu cầu có JWT hợp lệ vẫn phải đọc lại tài khoản từ PostgreSQL.
- Nhiều người đặt cùng một chuyến có thể làm chậm các thao tác khác.
- Đăng ký tài khoản phải chờ gửi email OTP.
- Bộ đếm yêu cầu xác thực chỉ có hiệu lực trên từng backend.
- Gửi lại yêu cầu đặt vé có thể tạo vé trùng và trừ ghế hai lần.
- Dịch vụ phụ thuộc vào một backend duy nhất.
- Nhóm chưa tự động chạy kiểm thử khi mã nguồn thay đổi.
- Nhóm khó truy vết yêu cầu và xác định nguyên nhân hệ thống phản hồi chậm.

## 2. Các cải tiến trong pha 2

### 2.1. Phân trang và tối ưu truy vấn

**Vấn đề ở pha 1:**

Hệ thống trả toàn bộ danh sách chuyến hoặc lịch sử vé trong một lần, dù người dùng chỉ xem vài kết quả đầu tiên. Khi số chuyến tăng, việc tìm theo tuyến và ngày cũng chậm hơn.

**Phương pháp:**

Hệ thống chia danh sách chuyến, lịch sử vé và các danh sách quản trị thành từng trang. Khi tìm chuyến, người dùng chỉ thấy các chuyến đã lên lịch và chưa khởi hành. Nhóm bổ sung chỉ mục trong PostgreSQL để tăng tốc tra cứu chuyến và vé.

**Kết quả thực nghiệm**

| Kịch bản | Chỉ số | Trước | Sau |
|---|---|---:|---:|
| Xem danh sách chuyến không lọc (5 người) | Dung lượng phản hồi trung bình | 46,6 MB | **9,4 kB**<br>**(giảm 99,98%)** |
| Xem danh sách chuyến không lọc (5 người) | Thời gian phản hồi p95 | 8,23 giây | **46,96 ms**<br>**(giảm 99,4%)** |
| Tìm chuyến theo tuyến và ngày (100 người) | Thời gian phản hồi p95 | 881,04 ms | **29,92 ms**<br>**(giảm 96,6%)** |
| Xem lịch sử vé (20 người) | Dung lượng phản hồi trung bình | 123 kB | **4,37 kB**<br>**(giảm 96,4%)** |

### 2.2. Lưu kết quả tìm chuyến và danh sách địa điểm trên Redis

**Vấn đề ở pha 1:**

Mỗi lần người dùng tìm lại chuyến với cùng bộ lọc hoặc mở lại danh sách địa điểm, hệ thống đều truy vấn PostgreSQL dù dữ liệu chưa thay đổi.

**Phương pháp:**

Hệ thống lưu kết quả tìm chuyến theo bộ lọc và trang trong **45 giây**. Với danh sách địa điểm không có từ khóa tìm kiếm, thời gian lưu là **24 giờ**. Khi địa điểm thay đổi, hệ thống xóa bản lưu để lần đọc tiếp theo lấy dữ liệu mới.

**Kết quả thực nghiệm**

20 người dùng đồng thời.

| Kịch bản | Chỉ số | Trước | Sau |
|---|---|---:|---:|
| Tìm lại chuyến với cùng bộ lọc | Số truy vấn đọc PostgreSQL trung bình mỗi yêu cầu | 2,02 | **0,022**<br>**(giảm 98,9%)** |
| Tìm lại chuyến với cùng bộ lọc | Thời gian phản hồi p95 | 6,63 ms | **2,98 ms**<br>**(giảm 55,1%)** |
| Mở lại danh sách địa điểm | Số truy vấn đọc PostgreSQL trung bình mỗi yêu cầu | 1,02 | **0,020**<br>**(giảm 98%)** |

### 2.3. Circuit Breaker cho luồng đọc Redis

**Vấn đề ở pha 1:**

Mọi lượt tra cứu đều phụ thuộc vào PostgreSQL. Khi nhóm bổ sung Redis ở pha 2 để giảm tải, một rủi ro mới xuất hiện. Nếu Redis bị treo, nhiều yêu cầu phải chờ đến khi hết hạn rồi cùng lúc chuyển sang PostgreSQL.

**Phương pháp:**

Khi Redis lỗi liên tiếp, Circuit Breaker tạm ngắt các lượt đọc qua Redis. Hệ thống giới hạn số truy vấn dự phòng chạy đồng thời trên PostgreSQL và định kỳ thử kết nối lại để tự động dùng Redis khi dịch vụ phục hồi.

**Kết quả thực nghiệm**

20 người dùng đồng thời.

| Trạng thái Redis | Chỉ số | Trước | Sau |
|---|---|---:|---:|
| Bị treo | Thời gian phản hồi p95 của yêu cầu thành công | 4,01 giây | **7,82 ms**<br>**(giảm 99,8%)** |
| Bị treo | Số yêu cầu thành công mỗi giây | 6,3 | **53,1**<br>**(tăng 742,9%)** |
| Mất kết nối | Thời gian phản hồi p95 của yêu cầu thành công | 4,01 giây | **7,69 ms**<br>**(giảm 99,8%)** |
| Phục hồi | Số lượt đọc dự phòng | Chưa có số đo | **0**  |

### 2.4. Lưu tạm thông tin người dùng đã xác thực trên Redis

**Vấn đề ở pha 1:**

Sau khi xác thực JWT, hệ thống vẫn đọc lại tài khoản và quyền từ PostgreSQL cho từng yêu cầu. Khi một người dùng thao tác liên tiếp, cơ sở dữ liệu phải lặp lại cùng một truy vấn.

**Phương pháp:**

Sau khi kiểm tra JWT, hệ thống dùng lại thông tin tài khoản và quyền đã lưu trên Redis trong tối đa **60 giây**. Khi quyền thay đổi, hệ thống xóa bản lưu cũ. Nếu Redis không có dữ liệu hoặc gặp sự cố, hệ thống đọc từ PostgreSQL.

**Kết quả thực nghiệm**

| Kịch bản | Chỉ số | Trước | Sau |
|---|---|---:|---:|
| Xem chi tiết chuyến (100 người luân phiên dùng 480 tài khoản) | Số lần tra cứu tài khoản trong PostgreSQL trên 1.000 yêu cầu | 1.000 | **32**<br>**(giảm 96,8%)** |
| Xem lịch sử đặt vé (20 người, Redis hoạt động bình thường) | Số lần tra cứu tài khoản trong PostgreSQL trên 1.000 yêu cầu | 1.000 | **7**<br>**(giảm 99,3%)** |
| Tải hỗn hợp (100 người) | Số truy vấn đọc PostgreSQL trung bình mỗi yêu cầu | 1,455 | **1,018**<br>**(giảm 30,0%)** |
| Tải hỗn hợp (100 người) | Thời gian phản hồi p95 | 103,42 ms | **89,87 ms**<br>**(giảm 13,1%)** |

### 2.5. Giới hạn số lượt đặt và hủy vé đồng thời bằng Semaphore

**Vấn đề ở pha 1:**

Khi nhiều người đặt cùng một chuyến, các yêu cầu vẫn giữ kết nối PostgreSQL trong lúc chờ đến lượt cập nhật số ghế. Nếu hết kết nối, ngay cả người chỉ xem chuyến khác cũng phải chờ.

**Phương pháp:**

Mỗi backend có tối đa **n kết nối PostgreSQL** và dùng Semaphore để xử lý đồng thời tối đa **m yêu cầu đặt hoặc hủy vé**. Hệ thống chọn **m < n** để dành một phần kết nối cho các thao tác khác như tra cứu chuyến. Các yêu cầu vượt giới hạn này chờ đến lượt trong thời gian cấu hình sẵn mà không giữ kết nối.

**Kết quả thực nghiệm**

400 người dùng đồng thời, trong đó 80% đặt vé cùng một chuyến và 20% xem chuyến khác. Bảng ghi trung vị của 3 lần đo sau khi bỏ lượt làm nóng.

| Kịch bản | Chỉ số | Trước | Sau |
|---|---|---:|---:|
| Xem chuyến khác | Thời gian phản hồi p95 | 1.393,05 ms | **8,12 ms**<br>**(giảm 99,4%)** |
| Xem chuyến khác | Số lượt xem thành công mỗi giây | 58,90 | **194,41**<br>**(tăng 230,1%)** |
| Đặt vé và xem chuyến | Số luồng cùng chờ kết nối PostgreSQL (cao nhất mỗi lần đo) | 190 | **0** |

### 2.6. Gửi email OTP bất đồng bộ bằng Email Outbox

**Vấn đề ở pha 1:**

Sau khi tạo tài khoản, hệ thống chờ gửi email OTP xong mới phản hồi. Nếu máy chủ email bị treo, người dùng có thể nhận thông báo đăng ký thất bại dù tài khoản đã tồn tại.

**Phương pháp:**

Hệ thống lưu tài khoản và yêu cầu gửi OTP trong cùng một giao dịch, sau đó trả kết quả đăng ký ngay. Tiến trình nền gửi email và tự động thử lại khi gặp lỗi.

**Kết quả thực nghiệm**

20 người đăng ký đồng thời.

| Kịch bản | Chỉ số | Trước | Sau |
|---|---|---:|---:|
| Đăng ký khi máy chủ email bị treo | Tỷ lệ lỗi đăng ký | 100% | **0%**<br>**(giảm 100%)** |
| Đăng ký khi máy chủ email bị treo | Số lượt đăng ký thành công mỗi giây | 0 | **29,34** |
| Đăng ký khi máy chủ email bị treo | Thời gian phản hồi p95 | 5.720 ms | **462 ms**<br>**(giảm 91,9%)** |

### 2.7. Cân bằng tải giữa hai backend và tự động hóa kiểm thử

**Vấn đề ở pha 1:**

Hệ thống chỉ có một backend. Khi backend dừng, người dùng không thể tra cứu chuyến hay đặt vé. Nhóm cũng chưa có quy trình tự động chạy kiểm thử khi mã nguồn thay đổi.

**Phương pháp:**

- **Cân bằng tải** — nginx phân phối yêu cầu giữa hai backend. Nếu không kết nối được với một backend, nginx tạm ngừng gửi yêu cầu đến đó và chuyển lưu lượng sang backend còn lại.
- **Kiểm thử tự động** — GitHub Actions chạy kiểm thử cho mỗi pull request và mỗi lần cập nhật nhánh chính. Chỉ khi kiểm thử thành công, quy trình mới tạo Docker image.

[Demo](https://drive.google.com/drive/folders/1G_bjEpcm-tZ3RLfkDidG5amPt0frwsYC?usp=drive_link)

### 2.8. Giới hạn yêu cầu xác thực trên cả hai backend

**Vấn đề ở pha 1:**

Backend lưu bộ đếm yêu cầu xác thực trong bộ nhớ riêng. Nếu giữ cách đếm này khi triển khai hai backend, cùng một IP có thể gửi gần gấp đôi số yêu cầu cho phép.

**Phương pháp:**

nginx chuyển tiếp IP của người dùng để hai backend phân biệt được các địa chỉ truy cập. Hai backend dùng chung bộ đếm trên Redis theo từng IP và từng thao tác đăng ký, đăng nhập, xác minh hoặc gửi lại OTP.

Redis dùng Lua để tăng bộ đếm và đặt thời hạn trong cùng một thao tác. Khi Redis liên tục phản hồi chậm hoặc gặp lỗi, Circuit Breaker tạm ngắt các lần gọi đến Redis.

[Demo](https://drive.google.com/drive/folders/1G_bjEpcm-tZ3RLfkDidG5amPt0frwsYC?usp=drive_link)

- **Giới hạn đăng nhập** — Gửi liên tiếp các yêu cầu đăng nhập từ cùng một IP qua nginx. Với hạn mức chung **10 yêu cầu trong 60 giây**, kiểm tra yêu cầu thứ 11 nhận lỗi 429 dù các yêu cầu được chia giữa hai backend.
- **Khi Redis gặp lỗi hoặc Circuit Breaker mở** — Kiểm tra các API chịu giới hạn trả lỗi 503 kèm hướng dẫn thử lại sau 5 giây.

![Luồng kiểm tra hạn mức yêu cầu xác thực qua nginx và Redis](docs/images/phase2-rate-limit-sequence.svg)

### 2.9. Chống đặt vé trùng khi gửi lại yêu cầu

**Vấn đề ở pha 1:**

Nếu người dùng mất kết nối sau khi hệ thống tạo vé nhưng trước khi nhận phản hồi, việc gửi lại yêu cầu có thể tạo thêm vé và trừ ghế lần thứ hai.

**Phương pháp:**

Ứng dụng có thể gửi một mã duy nhất (Idempotency-Key) cho mỗi lần đặt vé và dùng lại mã đó nếu mất phản hồi. Nếu cùng người dùng gửi lại cùng mã và nội dung, hệ thống trả về vé đã tạo. Nếu nội dung thay đổi, hệ thống từ chối yêu cầu.

[Demo](https://drive.google.com/drive/folders/1G_bjEpcm-tZ3RLfkDidG5amPt0frwsYC?usp=drive_link)

### 2.10. Truy vết yêu cầu và giám sát hệ thống

**Vấn đề ở pha 1:**

Nhóm khó tìm các dòng nhật ký thuộc cùng một yêu cầu. Khi hệ thống phản hồi chậm, nhóm cũng khó xác định API nào bị ảnh hưởng và có bao nhiêu yêu cầu đang chờ kết nối cơ sở dữ liệu.

**Phương pháp:**

Mỗi yêu cầu có một mã theo dõi (X-Correlation-ID) trong phản hồi. Cả hai backend ghi mã này vào nhật ký JSON và che các thông tin nhạy cảm như mật khẩu, token và OTP. Prometheus thu thập số liệu từ hai backend để hiển thị trên Grafana.

[Demo](https://drive.google.com/drive/folders/1G_bjEpcm-tZ3RLfkDidG5amPt0frwsYC?usp=drive_link)

- **Truy vết yêu cầu**: Lấy mã theo dõi từ phản hồi và tìm theo trường correlationId trong nhật ký để xem các dòng liên quan đến yêu cầu đó.
- **Theo dõi API**: Xem số yêu cầu mỗi giây theo từng API, thời gian phản hồi p95 và tỷ lệ lỗi 5xx.
- **Theo dõi kết nối PostgreSQL**: Kiểm tra số kết nối đang dùng, số kết nối còn trống, giới hạn kết nối và số yêu cầu đang chờ.

## 3. Demo

https://drive.google.com/drive/folders/1G_bjEpcm-tZ3RLfkDidG5amPt0frwsYC?usp=drive_link
