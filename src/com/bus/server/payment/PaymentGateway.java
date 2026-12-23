package com.bus.server.payment;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.PaymentDTO;

public interface PaymentGateway {
    PaymentDTO createPayment(BookingDTO booking);
    boolean verifyCallback(String transactionCode, String secureHash);
}
