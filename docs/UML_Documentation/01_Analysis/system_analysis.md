# Phân Tích Hệ Thống - Hệ Thống Quản Lý và Đặt Vé Xe Khách (BusTicketBooking)

## 1. Tổng Quan Hệ Thống

### 1.1 Mô tả
Hệ thống quản lý và đặt vé xe khách trực tuyến, hỗ trợ đa giao thức giao tiếp:
- **TCP Socket** (Port 8888): Giao tiếp real-time giữa Java Swing Client và Server
- **UDP Socket** (Port 8889): Voice Audio Relay cho cuộc gọi thoại
- **Java RMI** (Port 1099): Gọi hàm từ xa trong mạng LAN
- **Spring Boot REST API** (Port 8080): Web portal cho trình duyệt
- **MySQL Database** (Port 3306): Lưu trữ dữ liệu

### 1.2 Kiến trúc tổng thể
- **Mô hình 3-tier**: Presentation → Business Logic → Data Access
- **Frontend**: Java Swing Desktop Client + Web (HTML/CSS/JS)
- **Backend**: Spring Boot + TCP Socket Server + RMI Server
- **Database**: MySQL 8.0

### 1.3 Các giao thức mạng sử dụng
- Newline-Delimited JSON over TCP Socket
- UDP Datagram cho Audio Relay
- Java Remote Method Protocol (JRMP) qua RMI
- HTTP/REST cho Spring Boot Web

## 2. Phân Tích Lớp (Class Analysis)

### 2.1 Package Structure
- com.bus.common: DTOs (12), Enums (5), Protocol (5), RMI Interface, Security
- com.bus.client: Network (4), Session (1), UI (7), RMI (1)
- com.bus.server: Config (1), Database (2), Network (4), Payment (2), Repository (10), RMI (3), Scheduler (1), Service (5)
- com.bus.spring: Config (2), Controller (6), DTO (1)

### 2.2 Database Schema (17 tables)
users, customers, drivers, buses, seats, routes, trips, bookings, booking_details,
trip_seat_status, seat_holds, payments, notifications, messages, reviews, incidents, boarding_records

## 3. Quy Trình Nghiệp Vụ Chính

### 3.1 Đặt vé: Tìm chuyến → Chọn ghế → Giữ ghế (5 phút) → Đặt vé → Thanh toán VNPay → Xác nhận
### 3.2 Quản trị: Dashboard, CRUD người dùng/xe/tuyến/chuyến, phát thông báo
### 3.3 Tài xế: Xem chuyến → Cập nhật trạng thái → Điểm danh → Báo cáo sự cố
### 3.4 Chat & VoIP: Chat nhóm/riêng + Gọi thoại UDP
