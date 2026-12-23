# HƯỚNG DẪN CẤU TRÚC & KIỂM THỬ TOÀN DIỆN — VÉ XE NHANH

## 1. Cấu trúc thư mục gọn gàng

```text
d:\LAP_TRINH_MANG\DA\
├── TRƯỜNG ĐẠI HỌC CÔNG NGHỆ THÔNG TIN VÀ.docx   (Báo cáo — giữ nguyên)
└── DA\                                          (Thư mục mã nguồn chính)
    ├── build.bat                                (Biên dịch Maven)
    ├── run_may_A_server_and_client.bat          (Máy A: bật Server + Desktop Client)
    ├── run_may_B_server.bat                     (Máy B: bật Server đối ứng)
    ├── run_client.bat                           (Mở riêng Desktop Swing Client)
    ├── run_test.bat                             (Menu chạy 3 bộ test tự động)
    ├── HUONG_DAN_TEST.md                        (File hướng dẫn này)
    ├── .env / .env.example                      (Cấu hình XAMPP MySQL & Gmail SMTP)
    ├── pom.xml                                  (Cấu hình Maven & Spring Boot)
    ├── database\                                (Các script tạo bảng & dữ liệu mẫu MySQL)
    ├── lib\                                     (Thư viện JAR cho Swing Client & test)
    ├── src\                                     (Toàn bộ code Java: server, client, spring, test)
    ├── web\                                     (Giao diện Web HTML/CSS/JS + logo + QR offline)
    └── docs\                                    (Tài liệu UML & hình vẽ báo cáo)
```

---

## 2. Tài khoản đăng nhập demo

| Vai trò | Tên đăng nhập | Mật khẩu | Trang đích |
|---|---|---|---|
| **Khách hàng** | `khachhang` | `123456` | `customer.html` |
| **Tài xế** | `taixe1` | `123456` | `driver.html` |
| **Quản trị** | `admin` | `admin123` | `admin.html` |

*(Hoặc đăng ký tài khoản mới trực tiếp bằng email thật của bạn để test nhận email vé.)*

---

## 3. Chuẩn bị trước khi test (trên CẢ Máy A và Máy B)

1. Bật **XAMPP Control Panel → Start MySQL** (cổng `3306`). Hệ thống tự tạo DB `bus_booking` và 19 bảng nếu chưa có.
2. Mở **PowerShell (Run as Administrator)** và kiểm tra IP LAN:
   ```powershell
   ipconfig
   ```
   Ghi lại **IPv4 Address** cùng dải mạng (cùng Wi-Fi hoặc cùng phòng Radmin VPN).
3. Mở Firewall cho phép kết nối LAN trên cả 2 máy:
   ```powershell
   netsh advfirewall firewall add rule name="VeXeNhanh" dir=in action=allow protocol=TCP localport=8080,8888,1099
   netsh advfirewall firewall add rule name="VeXeNhanhUDP" dir=in action=allow protocol=UDP localport=8889
   ```

---

## 4. Hướng dẫn test kết nối 2 máy qua IP LAN

### Cách A — Dùng Desktop Swing Client + 2 Server
1. **Trên Máy B**: Nháy đúp `run_may_B_server.bat` → nhập **IP LAN của Máy A** → Enter.
2. **Trên Máy A**: Nháy đúp `run_may_A_server_and_client.bat` → nhập **IP LAN của Máy B** → Enter.
3. Trên cửa sổ **Desktop Client (`Vé xe nhanh`)** vừa mở ở Máy A:
   - Cột trái chọn **`🖥 Máy A (IP này)`** hoặc **`🖧 Máy B (IP nhập)`** (hoặc tự gõ IP bất kỳ).
   - Nhấn **`⚡ Kiểm tra kết nối (TCP + RMI + HTTP)`** → cả 3 dòng phải hiện **`ONLINE`** kèm độ trễ `ms`.
   - Đăng nhập bằng `khachhang / 123456` (hoặc `admin / admin123`, `taixe1 / 123456`).
   - Thử **đặt vé trên Máy A**, sau đó đăng xuất → chuyển sang **IP Máy B** → kiểm tra vé đồng bộ sang Máy B.

### Cách B — Dùng Giao diện Web Client 2 máy
1. Mở trình duyệt trên Máy A truy cập: **`http://localhost:8080/client.html`**
2. Nhập **IP Máy B** vào ô bên phải → nhấn **`⚡ Kiểm tra Máy B`** (xác minh TCP `PING/PONG`, Java RMI `lookup+ping`, HTTP `200`).
3. Nhấn **`🔗 Kết nối & Đồng bộ ngay (A ↔ B)`** để kích hoạt đồng bộ Java RMI hai chiều mà không cần khởi động lại Server A.
4. Nhấn **`🎫 Mở Đặt vé (A)`** và **`🎫 Mở Đặt vé (B)`** để kiểm tra 2 máy song song.

---

## 5. Hướng dẫn test các chức năng chính

1. **Tìm chuyến & gợi ý từ MySQL**: Mở `http://localhost:8080` → đăng nhập `khachhang / 123456` → bấm ô *Điểm đi / Điểm đến* (hiện dropdown trắng từ MySQL), dùng bộ lọc khung giờ / giá / tuyến bên trái.
2. **Đặt vé QR giữ ghế 30 phút**:
   - Bấm **`Chọn ghế & Đặt vé →`** → mở trang riêng `booking.html?tripId=...`.
   - Chọn ghế → Bước 2 nhập **Email nhận vé** → chọn **`Thanh toán trực tiếp bằng mã QR`**.
   - Bước 3 kiểm tra **mã QR thật** + **đồng hồ đếm ngược `30:00`** + kiểm tra **email giữ ghế QR 30p** gửi về hộp thư.
   - Mở trình duyệt thứ 2 (hoặc Máy B) → ghế đó phải hiện màu vàng **`Đang giữ (chờ TT 30p)`** và **không bấm chọn được**.
   - Thử bấm **`✕ Hủy đặt vé & Trả ghế ngay`** → ghế lập tức trở về **`Trống`** cho người khác đặt.
3. **Thanh toán khi lên xe (`PAY_ON_BOARD`)**:
   - Chọn **`Thanh toán khi lên xe`** → nhận vé điện tử QR màu vàng **`Chưa thu tiền`**, ghế khóa chắc chắn **`BOOKED`** (không bị tự hủy sau 30 phút).
   - Đăng nhập **`taixe1 / 123456`** trên `driver.html` → bấm **`💵 Thu ...`** → chuyển sang **`✓ Đã thu khi lên xe`**.
4. **Email tự động 5 mốc** *(khi đã cấu hình `MAIL_USERNAME` & `MAIL_PASSWORD` trong `.env`)*:
   - Vừa chọn thanh toán QR (`QR_CREATED`)
   - Còn ≤ 20 phút chưa trả (`QR_REMIND_20M`)
   - Còn ≤ 5 phút sắp hết hạn (`QR_REMIND_5M`)
   - Đặt vé thành công (`BOOKING_CONFIRM` / `BOOKING_POB`)
   - Trước giờ xuất bến 2 giờ (`TRIP_REMIND_2H`)
5. **Test tự động chống trùng ghế & đồng bộ RMI**:
   - Nháy đúp **`run_test.bat`** → chọn `1` (`SystemIntegrationTest`), `2` (`ConcurrencyBookingTest` — test 50 client đặt cùng 1 ghế), hoặc `3` (`RmiSyncIntegrationTest`).
