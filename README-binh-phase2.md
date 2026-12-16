# Báo cáo cải tiến kiến trúc pha 2

## Gửi email OTP bất đồng bộ bằng Email Outbox

**Vấn đề ở pha 1**  
Sau khi tạo tài khoản, hệ thống phải chờ gửi email OTP xong mới phản hồi. Nếu máy chủ email bị treo, người dùng nhận thông báo đăng ký thất bại dù tài khoản đã tồn tại.

**Phương pháp**  
Hệ thống lưu tài khoản và yêu cầu gửi OTP trong cùng một giao dịch, sau đó trả kết quả đăng ký ngay. Một tiến trình nền gửi email và tự động thử lại khi gặp lỗi.

**[Kết quả khi máy chủ email bị treo](load-tests/results/bench/B1_20261215T174230Z/REPORT.md)** · 20 người đăng ký đồng thời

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

**[Kết quả thử nghiệm](load-tests/results/bench/B2_20261215T170913Z/REPORT.md)**

- **Xem chi tiết chuyến** — Với 100 người dùng đồng thời luân phiên dùng 480 tài khoản, số lần tra cứu tài khoản tại PostgreSQL **giảm 96,8%**, từ 1.000 xuống khoảng 32 lần trên mỗi 1.000 yêu cầu.
- **Tải hỗn hợp** — Với 100 người dùng đồng thời, thời gian phản hồi p95 **giảm 13,1%**, từ 103,42 ms xuống 89,87 ms. Hệ thống xử lý 262,26 yêu cầu/giây với **0% lỗi**.
- **Khi Redis ngừng hoạt động** — Với 20 người dùng đồng thời, **1.521/1.521 yêu cầu** xem lịch sử đặt vé đều thành công.

*Ví dụ, p95 bằng 462 ms nghĩa là 95% yêu cầu nhận được phản hồi trong vòng 462 ms.*
