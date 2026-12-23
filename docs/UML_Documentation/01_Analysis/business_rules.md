# Quy Tắc Nghiệp Vụ

## 1. Xác thực: BCrypt, Session Token UUID, tài khoản bị khóa không đăng nhập được
## 2. Ghế: AVAILABLE → HELD (5 phút) → BOOKED. Hết hạn tự động trả về AVAILABLE
## 3. Booking: PENDING → CONFIRMED/CANCELLED/EXPIRED
## 4. Payment: PENDING → SUCCESS/FAILED/REFUNDED (VNPay Sandbox)
## 5. Trip: SCHEDULED → PREPARING → DEPARTED → IN_TRANSIT → ARRIVED → COMPLETED/CANCELLED
## 6. Boarding: NOT_BOARDED → BOARDED (chỉ tài xế)
## 7. Incident: OPEN → PROCESSING → RESOLVED (chỉ tài xế báo cáo)
## 8. Phân quyền: Chỉ ADMIN truy cập ADMIN_*, Server kiểm tra role trước khi thực thi
