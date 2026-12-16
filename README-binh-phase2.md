# Báo cáo cải tiến kiến trúc pha 2

## Gửi email OTP bất đồng bộ bằng Email Outbox

**Vấn đề ở pha 1**  
Sau khi tạo tài khoản, hệ thống phải chờ gửi email OTP xong mới phản hồi. Nếu máy chủ email bị treo, người dùng nhận thông báo đăng ký thất bại dù tài khoản đã tồn tại.

**Phương pháp**  
Hệ thống lưu tài khoản và yêu cầu gửi OTP trong cùng một giao dịch, sau đó trả kết quả đăng ký ngay. Một tiến trình nền gửi email và tự động thử lại khi gặp lỗi.

**[Kết quả khi máy chủ email bị treo](load-tests/results/improvement/B1_20261215T174230Z/REPORT.md)** · 20 người đăng ký đồng thời

| Chỉ số | Trước | Sau |
|---|---:|---:|
| Tỷ lệ lỗi đăng ký | 100% | **0%** |
| Số lượt đăng ký thành công mỗi giây | 0 | **29,34** |
| Thời gian phản hồi đăng ký (p95) | 5.720 ms | **462 ms** |

Sau khi phục hồi, máy chủ email nhận đủ **5.568/5.568 thư OTP** trong khoảng 3 phút 25 giây, không có thư trùng.

## Lưu tạm thông tin người dùng đã xác thực trên Redis

**Vấn đề ở pha 1**  
Mỗi yêu cầu có JWT hợp lệ đều khiến hệ thống đọc lại thông tin tài khoản từ PostgreSQL. Khi một người dùng thực hiện nhiều thao tác liên tiếp, cơ sở dữ liệu phải lặp lại cùng một truy vấn.

**Phương pháp**  
Sau khi kiểm tra JWT, hệ thống dùng lại thông tin tài khoản và quyền đã lưu trên Redis trong tối đa 60 giây. Khi quyền thay đổi, hệ thống xóa bản lưu cũ. Nếu Redis không có dữ liệu hoặc gặp sự cố, hệ thống đọc từ PostgreSQL.

**[Kết quả thử nghiệm](load-tests/results/improvement/B2_20261215T170913Z/REPORT.md)**

- **Xem chi tiết chuyến** — Với 100 người dùng đồng thời luân phiên dùng 480 tài khoản, số lần tra cứu tài khoản tại PostgreSQL **giảm 96,8%**, từ 1.000 xuống khoảng 32 lần trên mỗi 1.000 yêu cầu.
- **Tải hỗn hợp** — Với 100 người dùng đồng thời, thời gian phản hồi p95 **giảm 13,1%**, từ 103,42 ms xuống 89,87 ms. Hệ thống xử lý 262,26 yêu cầu/giây với **0% lỗi**.
- **Khi Redis ngừng hoạt động** — Với 20 người dùng đồng thời, **1.521/1.521 yêu cầu** xem lịch sử đặt vé đều thành công.

## Giới hạn số lượt đặt và hủy vé đồng thời bằng Semaphore

**Vấn đề ở pha 1**\
Khi nhiều người cùng đặt một chuyến, các yêu cầu vẫn giữ kết nối PostgreSQL trong lúc chờ đến lượt cập nhật số ghế. Khi hết kết nối, ngay cả người chỉ xem thông tin chuyến khác cũng phải chờ.

**Phương pháp**\
Mỗi máy chủ ứng dụng có 10 kết nối PostgreSQL và dùng Semaphore để xử lý tối đa 6 lượt đặt hoặc hủy vé cùng lúc. Các yêu cầu còn lại chờ lượt tối đa 500 ms mà không giữ kết nối, để các thao tác khác vẫn có thể truy cập dữ liệu.

**[Kết quả với 400 người dùng đồng thời](load-tests/results/improvement/A3_20261215T133410Z/REPORT.md)** · 80% đặt vé cùng một chuyến, 20% xem chuyến khác

| Chỉ số khi xem chuyến khác | Trước | Sau |
|---|---:|---:|
| Thời gian phản hồi (p95) | 1.393,05 ms | **8,12 ms** |
| Số lượt xem thành công mỗi giây | 58,90 | **194,41** |
| Tỷ lệ lỗi | 0% | **0%** |

Trong **3 đợt thử nghiệm** riêng, mỗi đợt có 1.000 yêu cầu đặt 40 ghế. Hệ thống luôn bán đúng **40 vé**, không bán vượt số ghế.

*Ví dụ, p95 bằng 462 ms nghĩa là 95% yêu cầu nhận được phản hồi trong vòng 462 ms.*

## Cân bằng tải giữa hai backend và tự động hóa kiểm thử

**Vấn đề ở pha 1**\
Hệ thống chỉ có một backend nên khi backend này dừng, người dùng không thể tra cứu chuyến hay đặt vé. Nhóm cũng chưa có quy trình tự động chạy kiểm thử khi mã nguồn thay đổi.

**Phương pháp**

- **Kiểm thử tự động** — GitHub Actions chạy kiểm thử cho mỗi pull request và mỗi lần cập nhật nhánh chính. Chỉ khi kiểm thử thành công, quy trình mới tạo Docker image.
- **Cân bằng tải** — nginx phân phối yêu cầu giữa hai backend. Nếu không kết nối được với một backend, nginx tạm ngừng gửi yêu cầu đến đó và chuyển lưu lượng sang backend còn lại.
