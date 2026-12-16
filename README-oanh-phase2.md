# Báo cáo cải tiến Phase 2

*p95 là mốc mà 95% yêu cầu có thời gian phản hồi bằng hoặc thấp hơn.*

## Phân trang và tối ưu truy vấn

**Vấn đề trước cải tiến:** Danh sách chuyến và lịch sử vé trả toàn bộ kết quả trong một lần, làm tăng dung lượng dữ liệu gửi về cho người dùng. Khi dữ liệu tăng, việc tìm chuyến theo tuyến và ngày cũng chậm hơn.

**Phương pháp:** Chia danh sách chuyến, lịch sử vé và danh sách quản trị thành từng trang. Chỉ hiển thị chuyến đã lên lịch và chưa khởi hành. Thêm chỉ mục trong PostgreSQL để tra cứu chuyến và vé nhanh hơn.

**Kết quả đo**

| Kịch bản | Chỉ số | Trước cải tiến | Sau cải tiến |
| --- | --- | ---: | ---: |
| Xem danh sách chuyến không lọc (5 người dùng) | Dung lượng phản hồi trung bình | 46,6 MB | **9,4 kB** |
| Xem danh sách chuyến không lọc (5 người dùng) | p95 | 8,23 giây | **46,96 ms** |
| Tìm chuyến theo tuyến và ngày (100 người dùng) | p95 | 881,04 ms | **29,92 ms** |
| Xem lịch sử vé (20 người dùng) | Dung lượng phản hồi trung bình | 123 kB | **4,37 kB** |

[Kết quả đo chi tiết](load-tests/results/A1_20261215T165151Z/REPORT.md)

## Dùng Redis để lưu kết quả đọc lặp lại

**Vấn đề trước cải tiến:** Mỗi lần người dùng mở danh sách địa điểm hoặc tìm lại chuyến với cùng bộ lọc, hệ thống đều truy vấn lại PostgreSQL.

**Phương pháp:** Lưu danh sách địa điểm không có từ khóa trong Redis 24 giờ và kết quả tìm chuyến theo bộ lọc và trang trong 45 giây. Khi địa điểm thay đổi, xóa bản lưu để lần đọc tiếp theo lấy dữ liệu mới.

**Kết quả đo**

Các kịch bản được đo với 20 người dùng đồng thời.

| Kịch bản | Chỉ số | Trước cải tiến | Sau cải tiến |
| --- | --- | ---: | ---: |
| Tìm chuyến lặp lại với cùng bộ lọc | Truy vấn đọc PostgreSQL trung bình mỗi yêu cầu | 2,02 | **0,022** |
| Tìm chuyến lặp lại với cùng bộ lọc | p95 | 6,63 ms | **2,98 ms** |
| Mở lại danh sách địa điểm | Truy vấn đọc PostgreSQL trung bình mỗi yêu cầu | 1,02 | **0,020** |

[Kết quả đo chi tiết](load-tests/results/A2_20261215T153806Z/REPORT.md)

## Circuit Breaker cho luồng đọc Redis

**Vấn đề trước cải tiến:** Khi Redis bị treo hoặc mất kết nối, nhiều yêu cầu phải đợi Redis báo lỗi hoặc hết hạn chờ rồi mới đọc từ PostgreSQL. Phản hồi vì thế chậm hơn và các truy vấn dự phòng dễ dồn cùng lúc.

**Phương pháp:** Tạm ngắt luồng đọc qua Redis khi lỗi liên tiếp, giới hạn số lượt đọc dự phòng chạy đồng thời trên PostgreSQL và định kỳ thử lại để tự động dùng cache khi Redis phục hồi.

**Kết quả đo**

Các kịch bản được đo với 20 người dùng đồng thời.

| Trạng thái Redis | Chỉ số | Trước cải tiến | Sau cải tiến |
| --- | --- | ---: | ---: |
| Bị treo | p95 của các yêu cầu thành công | 4,01 giây | **7,82 ms** |
| Bị treo | Yêu cầu thành công mỗi giây | 6,3 | **53,1** |
| Mất kết nối | p95 của các yêu cầu thành công | 4,01 giây | **7,69 ms** |
| Phục hồi | Lượt đọc dự phòng | Chưa có số đo | **0** |

[Kết quả đo chi tiết](load-tests/results/B3_20261215T173131Z/REPORT.md)
