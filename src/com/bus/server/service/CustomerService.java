package com.bus.server.service;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.PaymentDTO;
import com.bus.common.dto.SeatDTO;
import com.bus.common.dto.TripDTO;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.database.DatabaseConnection;
import com.bus.server.network.ClientManager;
import com.bus.server.payment.MockVNPayService;
import com.bus.server.payment.PaymentGateway;
import com.bus.server.repository.BookingRepository;
import com.bus.server.repository.PaymentRepository;
import com.bus.server.repository.SeatRepository;
import com.bus.server.repository.TripRepository;
import com.bus.server.repository.UserRepository;
import com.bus.spring.email.EmailService;

import java.sql.Connection;
import java.util.List;

public class CustomerService {
    private final TripRepository tripRepository = new TripRepository();
    private final SeatRepository seatRepository = new SeatRepository();
    private final BookingRepository bookingRepository = new BookingRepository();
    private final PaymentGateway paymentGateway = new MockVNPayService();
    private final PaymentRepository paymentRepository = new PaymentRepository();
    private final UserRepository userRepository = new UserRepository();

    // Inject bởi Spring qua ServiceConfig — null-safe (không ném NPE khi chạy độc lập)
    private EmailService emailService;

    public void setEmailService(EmailService emailService) {
        this.emailService = emailService;
    }

    public List<TripDTO> searchTrips(String departure, String destination, String date) {
        return tripRepository.findTrips(departure, destination, date);
    }

    public TripDTO getTripDetail(long tripId) {
        return tripRepository.findById(tripId);
    }

    public List<SeatDTO> getSeatMap(long tripId) {
        return seatRepository.getTripSeatStatus(tripId);
    }

    public boolean holdSeats(long tripId, List<Long> seatIds, long customerId) throws Exception {
        if (seatIds == null || seatIds.isEmpty()) return false;
        // Deduplicate & sort ascending để chống deadlock khi 2 client giữ ghế ngược thứ tự
        List<Long> sortedSeatIds = new java.util.ArrayList<>(new java.util.TreeSet<>(seatIds));
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                for (Long seatId : sortedSeatIds) {
                    boolean ok = seatRepository.lockAndHoldSeat(conn, tripId, seatId, customerId, ProtocolConstants.HOLD_TIMEOUT_SECONDS);
                    if (!ok) {
                        conn.rollback();
                        return false;
                    }
                }
                conn.commit();
                // Chỉ thông báo sang các Client và Server đối ứng SAU KHI transaction đã commit thành công!
                ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
                com.bus.server.rmi.sync.RmiSyncClient.notifySeatChanged(tripId, "SEAT_HOLD");
                return true;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public void releaseSeats(long tripId, List<Long> seatIds, long customerId) {
        if (seatIds == null || seatIds.isEmpty()) return;
        List<Long> sortedSeatIds = new java.util.ArrayList<>(new java.util.TreeSet<>(seatIds));
        boolean anyChanged = false;
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            conn.setAutoCommit(false);
            try {
                for (Long seatId : sortedSeatIds) {
                    if (seatRepository.releaseSeat(conn, tripId, seatId, customerId)) {
                        anyChanged = true;
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
            if (anyChanged) {
                ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
                com.bus.server.rmi.sync.RmiSyncClient.notifySeatChanged(tripId, "SEAT_RELEASE");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds) throws Exception {
        return createBooking(customerId, tripId, seatIds, null);
    }

    public BookingDTO createBooking(long customerId, long tripId, List<Long> seatIds, String idempotencyKey) throws Exception {
        BookingDTO booking = bookingRepository.createBooking(customerId, tripId, seatIds, idempotencyKey);
        ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, tripId);
        return booking;
    }

    public BookingDTO findBookingByCode(String code) {
        return bookingRepository.findByBookingCode(code);
    }

    public BookingDTO findBookingById(long bookingId) {
        return bookingRepository.findById(bookingId);
    }

    public BookingDTO findBookingByIdempotencyKey(String key) {
        return bookingRepository.findByIdempotencyKey(key);
    }

    public PaymentDTO createPayment(long bookingId, long customerId) {
        try {
            return createPayment(bookingId, customerId, "QR_DIRECT");
        } catch (RuntimeException re) {
            throw re;
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    public PaymentDTO createPayment(long bookingId, long customerId, String method) throws Exception {
        return createPayment(bookingId, customerId, method, null);
    }

    public void saveNotifyEmail(long bookingId, String notifyEmail) {
        if (notifyEmail == null || notifyEmail.isBlank()) return;
        String trimmed = notifyEmail.trim();
        if (!trimmed.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) return;
        try (Connection conn = DatabaseConnection.getConnection();
             java.sql.PreparedStatement ps = conn.prepareStatement(
                     "UPDATE bookings SET notify_email = ? WHERE booking_id = ?")) {
            ps.setString(1, trimmed);
            ps.setLong(2, bookingId);
            ps.executeUpdate();
        } catch (Exception ignored) {}
    }

    public String resolveNotifyEmail(long customerId, String notifyEmail) {
        if (notifyEmail != null && !notifyEmail.isBlank()) {
            String trimmed = notifyEmail.trim();
            if (trimmed.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                return trimmed;
            }
        }
        return userRepository.getEmailByCustomerId(customerId);
    }

    public PaymentDTO createPayment(long bookingId, long customerId, String method, String notifyEmail) throws Exception {
        BookingDTO booking = bookingRepository.findById(bookingId);
        if (booking == null) throw new IllegalArgumentException("Đơn đặt vé không tồn tại");
        if (booking.getCustomerId() != customerId) throw new SecurityException("Không có quyền thanh toán đơn vé này");
        if (booking.getStatus() == com.bus.common.enums.BookingStatus.CANCELLED
                || booking.getStatus() == com.bus.common.enums.BookingStatus.EXPIRED) {
            throw new IllegalStateException("Không thể thanh toán đơn vé đã ở trạng thái " + booking.getStatus() + "!");
        }

        // Lưu email nhận thông báo trên đơn vé (cho nhắc thanh toán QR 20p/5p & nhắc lịch đi 2h!)
        saveNotifyEmail(bookingId, notifyEmail);

        String normalized = normalizePaymentMethod(method);
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyyMMddHHmmss");

        // Trường hợp 2: Thanh toán khi đi / khi lên xe (PAY_ON_BOARD)
        if ("PAY_ON_BOARD".equals(normalized)) {
            String txnCode = "POB-" + sdf.format(new java.util.Date()) + "-" + bookingId;
            PaymentDTO pob = paymentRepository.confirmPayOnBoard(bookingId, txnCode);
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, booking.getTripId());
            if (emailService != null) {
                String email = resolveNotifyEmail(booking.getCustomerId(), notifyEmail);
                if (email != null && !email.isBlank()) {
                    BookingDTO refreshed = bookingRepository.findById(bookingId);
                    if (refreshed != null) emailService.sendBookingConfirmation(refreshed, email);
                }
            }
            return pob;
        }

        // Trường hợp 1: Thanh toán trực tiếp QR (QR_DIRECT)
        PaymentDTO existing = paymentRepository.findLatestByBookingId(bookingId);
        if (existing != null && "SUCCESS".equalsIgnoreCase(existing.getStatus())) {
            return existing; // Idempotent: đã thanh toán thành công
        }

        String txnCode = "QR-" + sdf.format(new java.util.Date()) + "-" + bookingId;
        PaymentDTO pay = paymentRepository.findOrCreatePendingPayment(
                bookingId, txnCode, "QR_DIRECT", booking.getTotalAmount());

        // Chuỗi dữ liệu QR chuẩn để render ảnh mã QR thực tế (scannable & kiểm chứng được)
        String qrPayload = "VXN|PAY|" + booking.getBookingCode() + "|" + booking.getTotalAmount().toPlainString() + "|" + pay.getTransactionCode();
        pay.setPaymentUrl(qrPayload);

        // Nếu đơn vừa tạo ở trạng thái PENDING -> gửi ngay email thông báo giữ ghế QR 30 phút!
        if (booking.getStatus() == com.bus.common.enums.BookingStatus.PENDING && emailService != null) {
            String email = resolveNotifyEmail(booking.getCustomerId(), notifyEmail);
            if (email != null && !email.isBlank()) {
                BookingDTO refreshed = bookingRepository.findById(bookingId);
                if (refreshed != null) emailService.sendQrPaymentCreated(refreshed, email);
            }
        }
        return pay;
    }

    private String normalizePaymentMethod(String method) {
        if (method == null || method.isBlank()) return "QR_DIRECT";
        String m = method.trim().toUpperCase();
        if (m.equals("PAY_ON_BOARD") || m.equals("CASH_ON_BOARD") || m.equals("ON_BOARD") || m.equals("COD")) {
            return "PAY_ON_BOARD";
        }
        return "QR_DIRECT";
    }

    public boolean confirmPayment(long bookingId, String providerTxnNo) throws Exception {
        return confirmPayment(bookingId, providerTxnNo, null);
    }

    public boolean confirmPayment(long bookingId, String providerTxnNo, String providerOverride) throws Exception {
        return confirmPayment(bookingId, providerTxnNo, providerOverride, null);
    }

    public boolean confirmPayment(long bookingId, String providerTxnNo, String providerOverride, String notifyEmail) throws Exception {
        saveNotifyEmail(bookingId, notifyEmail);
        boolean ok = paymentRepository.updatePaymentSuccess(bookingId, providerTxnNo, providerOverride);
        if (ok) {
            BookingDTO b = bookingRepository.findById(bookingId);
            if (b != null) {
                ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, b.getTripId());
                // Gửi email xác nhận vé — async, không block luồng thanh toán
                if (emailService != null) {
                    String email = resolveNotifyEmail(b.getCustomerId(), notifyEmail);
                    if (email != null && !email.isBlank()) {
                        emailService.sendBookingConfirmation(b, email);
                    }
                }
            }
        }
        return ok;
    }

    public boolean confirmPaymentForCustomer(long bookingId, long customerId, String providerTxnNo, String providerOverride) throws Exception {
        return confirmPaymentForCustomer(bookingId, customerId, providerTxnNo, providerOverride, null);
    }

    public boolean confirmPaymentForCustomer(long bookingId, long customerId, String providerTxnNo, String providerOverride, String notifyEmail) throws Exception {
        BookingDTO booking = bookingRepository.findById(bookingId);
        if (booking == null) throw new IllegalArgumentException("Đơn đặt vé không tồn tại");
        if (booking.getCustomerId() != customerId) throw new SecurityException("Không có quyền thanh toán đơn vé này");
        return confirmPayment(bookingId, providerTxnNo, providerOverride, notifyEmail);
    }

    public List<BookingDTO> getBookingHistory(long customerId) {
        return bookingRepository.findBookingsByCustomerId(customerId);
    }

    public boolean cancelBooking(long bookingId, long customerId) throws Exception {
        BookingDTO b = bookingRepository.findById(bookingId);
        boolean ok = bookingRepository.cancelBooking(bookingId, customerId, false);
        if (ok && b != null) {
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, b.getTripId());
            // Gửi email thông báo hủy vé — async
            if (emailService != null) {
                String email = userRepository.getEmailByCustomerId(b.getCustomerId());
                if (email != null && !email.isBlank()) {
                    emailService.sendBookingCancellation(b, email);
                }
            }
        }
        return ok;
    }
}
