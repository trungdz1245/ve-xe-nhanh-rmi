package com.bus.server.payment;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.PaymentDTO;
import com.bus.server.repository.PaymentRepository;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Triển khai cổng thanh toán VNPay Sandbox Simulator.
 * Hiển thị nhãn rõ ràng [VNPAY_SANDBOX / MOCK] theo đúng yêu cầu đặc tả (Section 3.4 & 8).
 */
public class MockVNPayService implements PaymentGateway {
    private final PaymentRepository paymentRepository = new PaymentRepository();

    @Override
    public PaymentDTO createPayment(BookingDTO booking) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMddHHmmss");
        String txnCode = "VNP-" + sdf.format(new Date()) + "-" + booking.getBookingId();

        // Tạo URL thanh toán Sandbox mô phỏng
        String paymentUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_TxnRef=" + txnCode +
                "&vnp_Amount=" + booking.getTotalAmount().intValue() * 100 +
                "&vnp_OrderInfo=" + booking.getBookingCode() +
                "&vnp_BankCode=NCB&mock=true";

        long paymentId = paymentRepository.createPayment(
                booking.getBookingId(),
                txnCode,
                "VNPAY_SANDBOX",
                booking.getTotalAmount(),
                "PENDING"
        );

        PaymentDTO dto = new PaymentDTO();
        dto.setPaymentId(paymentId);
        dto.setBookingId(booking.getBookingId());
        dto.setTransactionCode(txnCode);
        dto.setProvider("VNPAY_SANDBOX");
        dto.setAmount(booking.getTotalAmount());
        dto.setStatus("PENDING");
        dto.setPaymentUrl(paymentUrl);
        return dto;
    }

    @Override
    public boolean verifyCallback(String transactionCode, String secureHash) {
        // Trong môi trường Sandbox, kiểm tra mã giao dịch hợp lệ
        return transactionCode != null && !transactionCode.isEmpty();
    }
}
