# Tài Liệu Giải Thích & Kiểm Tra Chất Lượng 14 Biểu Đồ UML 2.x

**Dự án:** Hệ Thống Quản Lý và Đặt Vé Xe Khách (`BusTicketBooking`)  
**Phạm vi:** Toàn bộ kiến trúc Multi-Protocol (TCP Socket, UDP Audio Relay, Java RMI, Spring Boot REST, MySQL 8.0)

---

## Phần 1: Giải Thích Chi Tiết 14 Biểu Đồ UML 2.x

### A. Structure Diagrams (7 Biểu Đồ Cấu Trúc)

1. **[01. Class Diagram](../02_Source/class_diagram.puml)** (`UML-01`)
   - **Mục đích:** Mô tả cấu trúc tĩnh của các lớp trong hệ thống theo đúng package thực tế (`com.bus.common.enums`, `com.bus.common.dto`, `com.bus.common.protocol`, `com.bus.common.rmi`, `com.bus.server.service`, `com.bus.server.network`, `com.bus.server.payment`, `com.bus.server.rmi`, `com.bus.client`).
   - **Điểm nhấn UML:** Phân biệt rõ ràng các quan hệ:
     - **Composition (`*--`)**: `BookingDTO` chứa `0..*` `BookingDetailDTO`; `ServerMain` quản lý `AudioRelayServer` và `0..*` `ClientHandler`; `SocketClient` sở hữu `RequestManager`; `RmiServerManager` quản lý `BusBookingRmiServiceImpl`.
     - **Aggregation (`o--`)**: `ClientManager` theo dõi `0..*` `ClientHandler` đang online.
     - **Realization (`..|>`)**: `MockVNPayService` hiện thực `PaymentGateway`; `BusBookingRmiServiceImpl` hiện thực `IBusBookingRmiService`.
     - **Dependency (`..>`)**: Các Service phụ thuộc vào Repository tương ứng; `ClientHandler` sử dụng `ClientManager` và `SessionManager`.

2. **[02. Object Diagram](../02_Source/object_diagram.puml)** (`UML-02`)
   - **Mục đích:** Chụp ảnh trạng thái (snapshot) các instance cụ thể tại thời điểm khách hàng `nguyenvana` đã hoàn tất đặt vé `BK20261201001` cho ghế `A01` trên chuyến `trip1` (TP.HCM -> Đà Lạt) và thanh toán thành công qua `VNPAY_SANDBOX`.
   - **Cú pháp UML:** Tuân thủ `instanceName : ClassName`, thể hiện giá trị thuộc tính thực tế và các liên kết giữa đối tượng.

3. **[03. Component Diagram](../02_Source/component_diagram.puml)** (`UML-03`)
   - **Mục đích:** Mô tả kiến trúc phân tầng theo thành phần phần mềm: Client Tier (Swing Client, Web Browser, RMI Client), Server Tier (Presentation/Spring Controllers, Network Layer, Business Logic Services, Payment Layer với interface `PaymentGateway`, Data Access Repositories, Infrastructure), và Data Tier (MySQL 8.0 `bus_booking`).

4. **[04. Deployment Diagram](../02_Source/deployment_diagram.puml)** (`UML-04`)
   - **Mục đích:** Phản ánh kiến trúc triển khai thực tế từ `docker-compose.yml` và `BusApplication.java` / `ClientMain.java`:
     - `Client Machine`: chạy `BusClient.jar` trên JRE 17+ và trình duyệt Web.
     - `Application Server`: container `bus_booking_spring` chạy `BusApplication.jar` mở đồng thời 4 cổng: HTTP `8080`, TCP `8888`, UDP `8889`, RMI `1099`.
     - `Database Server`: container `bus_booking_mysql` chạy MySQL 8.0 cổng `3306`.

5. **[05. Package Diagram](../02_Source/package_diagram.puml)** (`UML-05`)
   - **Mục đích:** Thể hiện cấu trúc phân gói `com.bus` gồm `common`, `client`, `server`, `spring` cùng các gói con và quan hệ `<<import>>` giữa chúng.

6. **[06. Composite Structure Diagram](../02_Source/composite_structure_diagram.puml)** (`UML-06`)
   - **Mục đích:** Mô tả cấu trúc nội bộ của `ServerMain` với các `port` (`TCP 8888`, `UDP 8889`) và các thành phần hợp thành bên trong (`ClientHandler Thread Pool`, `AudioRelayServer`, `SeatExpirationScheduler`, `Service Layer`, `Network Infrastructure`) cùng kết nối nội bộ tới `DatabaseConnection`.

7. **[07. Profile Diagram](../02_Source/profile_diagram.puml)** (`UML-07`)
   - **Mục đích:** Định nghĩa `<<profile>> BusTicketBookingProfile` mở rộng từ `<<metaclass>> Class` bằng các stereotype đặc thù của dự án (`DTO`, `Repository`, `Service`, `Controller`, `RemoteService`, `SocketHandler`, `Scheduler`) kèm tagged values thực tế (`serialVersionUID`, `dataSource`, `registryPort`, `port`, `intervalMs`).

---

### B. Behavior Diagrams (3 Biểu Đồ Hành Vi)

8. **[08. Use Case Diagram](../02_Source/use_case_diagram.puml)** (`UML-08`)
   - **Mục đích:** Mô hình hóa các chức năng theo 3 Actor người dùng (`Customer`, `Driver`, `Admin`) và 2 Actor hệ thống (`System` / `SeatExpirationScheduler`, `VNPay Sandbox`).
   - **Quan hệ UML:** Phân biệt chính xác `<<include>>` (bắt buộc `Xác thực Token` cho các thao tác cần đăng nhập, `Đặt vé` bao gồm `Giữ ghế`) và `<<extend>>` (`Xem chi tiết chuyến` mở rộng từ `Tra cứu chuyến xe`, `Phân công tài xế` mở rộng từ `Quản lý chuyến xe`).

9. **[09. Activity Diagram](../02_Source/activity_diagram.puml)** (`UML-09`)
   - **Mục đích:** Mô tả luồng nghiệp vụ đặt vé xe khách với 3 Swimlane (`Khách Hàng`, `Server`, `VNPay Sandbox`), có đầy đủ Initial Node, Decision/Merge với Guard Condition `[có]/[không]`, Fork/Join kiểm tra trạng thái ghế, và Activity Final Node.

10. **[10. State Machine Diagram](../02_Source/state_machine_diagram.puml)** (`UML-10`)
    - **Mục đích:** Thể hiện vòng đời trạng thái của 3 thực thể nghiệp vụ cốt lõi khớp với enum trong `com.bus.common.enums` và SQL schema:
      - `BookingStatus`: `PENDING` -> `CONFIRMED` / `CANCELLED` / `EXPIRED`
      - `SeatStatus`: `AVAILABLE` <-> `HELD` -> `BOOKED`
      - `TripStatus`: `SCHEDULED` -> `PREPARING` -> `DEPARTED` -> `IN_TRANSIT` -> `ARRIVED` -> `COMPLETED` (hoặc `CANCELLED`)

---

### C. Interaction Diagrams (4 Biểu Đồ Tương Tác)

11. **[11. Sequence Diagram](../02_Source/sequence_diagram.puml)** (`UML-11`)
    - **Mục đích:** Trình bày chi tiết luồng thông điệp theo thời gian từ trên xuống dưới qua giao thức TCP Socket cho 6 giai đoạn: Đăng nhập -> Tra cứu chuyến xe -> Xem sơ đồ ghế -> Giữ ghế (`loop` từng ghế) -> Đặt vé -> Thanh toán VNPay Sandbox.

12. **[12. Communication Diagram](../02_Source/communication_diagram.puml)** (`UML-12`)
    - **Mục đích:** Nhấn mạnh cấu trúc liên kết giữa các đối tượng (`Customer`, `SocketClient`, `ClientHandler`, `SessionManager`, `CustomerService`, `SeatRepository`, `BookingRepository`, `PaymentGateway`, `ClientManager`, `MySQL`) với đánh số thứ tự thông điệp phân cấp (`1`, `1.1`, `1.2`, ..., `5.2.1.1`).

13. **[13. Timing Diagram](../02_Source/timing_diagram.puml)** (`UML-13`)
    - **Mục đích:** Biểu diễn sự thay đổi đồng thời theo trục thời gian của `SeatStatus`, `BookingStatus`, và `PaymentStatus` trong kịch bản đặt vé thành công (`@0` đến `@500`).

14. **[14. Interaction Overview Diagram](../02_Source/interaction_overview_diagram.puml)** (`UML-14`)
    - **Mục đích:** Kết hợp cấu trúc điều khiển (Decision, Fork/Join) với các Interaction Occurrence (`:ref: sd ...`) để mô tả toàn bộ luồng tương tác theo vai trò (`CUSTOMER`, `DRIVER`, `ADMIN`).

---

## Phần 2: Báo Cáo Kiểm Tra Chất Lượng

| Tiêu chí kiểm tra | Trạng thái | Ghi chú |
|---|---|---|
| Đủ 14 loại biểu đồ UML 2.x | Đạt | 7 Structure + 3 Behavior + 4 Interaction |
| Đối chiếu source code thực tế | Đạt | Tên lớp, enum, port (`8080`, `8888`, `8889`, `1099`, `3306`), action (`AUTH_LOGIN`, `SEAT_HOLD`, `BOOKING_CREATE`, `PAYMENT_CREATE`) khớp 100% |
| Ký hiệu quan hệ UML | Đạt | Phân biệt đúng Association, Composition, Aggregation, Realization, Dependency, `<<include>>`, `<<extend>>`, `<<import>>`, `<<extension>>` |
| Tính nhất quán giữa 14 biểu đồ | Đạt | Tên DTO, Service, Repository, Enum, Port thống nhất xuyên suốt |

---

## Phần 3: Nội Dung Được Suy Luận / Lưu Ý Kỹ Thuật

1. **RMI & Spring Boot trên Deployment Diagram:** `BusApplication.java` khởi động cả Spring Boot (`8080`), TCP Socket (`8888`), UDP Audio (`8889`) và RMI (`1099`), trong khi `docker-compose.yml` hiện chỉ expose các port `8080`, `8888`, `8889/udp`. Cổng RMI `1099` được thể hiện dựa trên `BusApplication.java` và `ProtocolConstants.RMI_REGISTRY_PORT`.
2. **Thông số thời gian trên Timing Diagram:** Các mốc `@100`, `@200`, `@300`, `@400`, `@500` là trục thời gian logic minh họa trình tự chuyển trạng thái; thời gian giữ ghế thực tế trong code là `HOLD_TIMEOUT_SECONDS = 300` (5 phút) và chu kỳ quét của `SeatExpirationScheduler` là `2000ms` (2 giây).
3. **Ký hiệu tiếng Việt:** Một số file `.puml` sử dụng tiếng Việt không dấu ở tiêu đề/nhãn để đảm bảo tương thích font khi render bằng Smetana/Java trên Windows.
