# Semaphore chung và giới hạn theo chuyến

Commit 6996e2583978ea2ed52e0ec6b6d62eb8bb818548 · JAR SHA-256 c4cc1ec185d0cb46a047f2e936e6eb15eb3250f65619a444855602b341b18ea4
Máy Intel(R) Xeon(R) CPU @ 2.20GHz · 4 CPU logic · 31.35 GB RAM · một backend
Dữ liệu ban đầu gồm 100005 chuyến và 284940 vé.
Mỗi mức tải Locust lấy trung vị 3 lượt 60 giây, bỏ lượt làm nóng 15 giây.
Giới hạn chung 6, ngân sách chờ 500 ms. Thứ tự chạy như sau.
- global chỉ dùng Semaphore chung.
- per_trip dùng 2 lượt tạo vé mỗi chuyến và 64 chỗ chờ chung.

## Tải liên tục

| Kịch bản | Người | Yêu cầu | Cấu hình | RPS | RPS thành công | p95 (ms) | Lỗi (%) | 503 (%) |
|---|---:|---|---|---:|---:|---:|---:|---:|
| hot_trip | 20 | ALL | global | 47.59 | 47.59 | 15 | 0.00 | - |
| hot_trip | 20 | ALL | per_trip | 47.62 | 47.62 | 14 | 0.00 | - |
| hot_trip | 20 | GET /api/trips/{id} (during hot trip) | global | 9.72 | 9.72 | 6 | 0.00 | - |
| hot_trip | 20 | GET /api/trips/{id} (during hot trip) | per_trip | 9.68 | 9.68 | 6 | 0.00 | - |
| hot_trip | 20 | POST /api/bookings (hot trip) | global | 37.71 | 37.71 | 15 | 0.00 | 0.00 |
| hot_trip | 20 | POST /api/bookings (hot trip) | per_trip | 37.94 | 37.94 | 15 | 0.00 | 0.00 |
| hot_trip | 100 | ALL | global | 223.29 | 223.29 | 40 | 0.00 | - |
| hot_trip | 100 | ALL | per_trip | 223.29 | 223.29 | 33 | 0.00 | - |
| hot_trip | 100 | GET /api/trips/{id} (during hot trip) | global | 45.86 | 45.86 | 7 | 0.00 | - |
| hot_trip | 100 | GET /api/trips/{id} (during hot trip) | per_trip | 45.75 | 45.75 | 7 | 0.00 | - |
| hot_trip | 100 | POST /api/bookings (hot trip) | global | 177.40 | 177.40 | 43 | 0.00 | 0.00 |
| hot_trip | 100 | POST /api/bookings (hot trip) | per_trip | 177.66 | 177.66 | 36 | 0.00 | 0.00 |
| hot_trip | 400 | ALL | global | 481.23 | 375.35 | 590 | 22.00 | - |
| hot_trip | 400 | ALL | per_trip | 524.71 | 344.37 | 520 | 34.12 | - |
| hot_trip | 400 | GET /api/trips/{id} (during hot trip) | global | 166.91 | 166.91 | 81 | 0.00 | - |
| hot_trip | 400 | GET /api/trips/{id} (during hot trip) | per_trip | 132.36 | 132.36 | 190 | 0.00 | - |
| hot_trip | 400 | POST /api/bookings (hot trip) | global | 314.32 | 208.45 | 600 | 33.68 | 33.68 |
| hot_trip | 400 | POST /api/bookings (hot trip) | per_trip | 392.35 | 213.42 | 530 | 45.56 | 45.56 |
| trip_isolation | 4 | ALL | global | 19.25 | 19.25 | 11 | 0.00 | 0.00 |
| trip_isolation | 4 | ALL | per_trip | 18.99 | 18.99 | 11 | 0.00 | 0.00 |
| trip_isolation | 4 | DELETE booking B | global | 9.62 | 9.62 | 10 | 0.00 | 0.00 |
| trip_isolation | 4 | DELETE booking B | per_trip | 9.50 | 9.50 | 10 | 0.00 | 0.00 |
| trip_isolation | 4 | POST booking B | global | 9.62 | 9.62 | 11 | 0.00 | 0.00 |
| trip_isolation | 4 | POST booking B | per_trip | 9.50 | 9.50 | 11 | 0.00 | 0.00 |
| trip_isolation | 404 | ALL | global | 367.05 | 219.87 | 690 | 40.15 | 40.15 |
| trip_isolation | 404 | ALL | per_trip | 494.69 | 226.89 | 1400 | 54.02 | 54.02 |
| trip_isolation | 404 | DELETE booking B | global | 2.50 | 1.76 | 670 | 29.80 | 29.80 |
| trip_isolation | 404 | DELETE booking B | per_trip | 6.22 | 6.22 | 140 | 0.00 | 0.00 |
| trip_isolation | 404 | POST booking A | global | 361.92 | 216.33 | 690 | 40.28 | 40.28 |
| trip_isolation | 404 | POST booking A | per_trip | 482.24 | 214.28 | 1500 | 55.42 | 55.42 |
| trip_isolation | 404 | POST booking B | global | 2.64 | 1.79 | 670 | 31.88 | 31.88 |
| trip_isolation | 404 | POST booking B | per_trip | 6.24 | 6.24 | 170 | 0.00 | 0.00 |

## Tranh 40 ghế với 1.000 yêu cầu mỗi lượt

Lượt 0 làm nóng được loại ra. 409 hết ghế là phản hồi dự kiến. RPS thành công chỉ đếm vé tạo mới.

| Cấu hình | Lượt | RPS | RPS thành công | p95 (ms) | Lỗi (%) | 201 | 409 hết ghế | 503 | Ghế còn |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| global | 1 | 897.56 | 35.9 | 1086.93 | 0.00 | 40 | 960 | 0 | 0 |
| global | 2 | 1028.5 | 41.14 | 944.94 | 0.00 | 40 | 960 | 0 | 0 |
| global | 3 | 845.14 | 33.81 | 1156.78 | 0.00 | 40 | 960 | 0 | 0 |
| per_trip | 1 | 1192.43 | 47.7 | 810.16 | 63.80 | 40 | 322 | 638 | 0 |
| per_trip | 2 | 1189.39 | 47.58 | 813.55 | 55.50 | 40 | 405 | 555 | 0 |
| per_trip | 3 | 1231.02 | 49.24 | 751.27 | 71.10 | 40 | 249 | 711 | 0 |

## Đối soát và thời gian chờ

- global có 0 chuyến lệch ghế. Cả ba lượt đều bán hết.
- per_trip có 0 chuyến lệch ghế. Cả ba lượt đều bán hết.

Các chỉ số bên dưới tính trên toàn backend cho từng mức tải. Thời gian chờ là trung bình mỗi lần lấy lượt, kể cả lần bị từ chối. Dấu gạch ngang chỉ số liệu thiếu hoặc không áp dụng.

| Kịch bản | Người | Cấu hình | Chờ theo chuyến (ms) | Chờ chung (ms) | Đầy hàng đợi (lần) | Từ chối (lần) | Luồng bận tối đa |
|---|---:|---|---:|---:|---:|---:|---:|
| hot_trip | 20 | global | - | 0.0 | 0.0 | 0.0 | 3.0 |
| hot_trip | 20 | per_trip | 0.11 | 0.0 | 0.0 | 0.0 | 4.0 |
| hot_trip | 100 | global | - | 1.27 | 0.0 | 0.0 | 12.0 |
| hot_trip | 100 | per_trip | 4.9 | 0.0 | 0.0 | 0.0 | 11.0 |
| hot_trip | 400 | global | - | 473.98 | 0.0 | 6360.0 | 200.0 |
| hot_trip | 400 | per_trip | 148.42 | 0.0 | 10815.0 | 10815.0 | 73.0 |
| trip_isolation | 4 | global | - | 0.0 | 0.0 | 0.0 | 2.0 |
| trip_isolation | 4 | per_trip | 0.03 | 0.0 | 0.0 | 0.0 | 2.0 |
| trip_isolation | 404 | global | - | 481.05 | 0.0 | 8900.0 | 200.0 |
| trip_isolation | 404 | per_trip | 122.03 | 0.0 | 15986.0 | 15986.0 | 74.0 |
