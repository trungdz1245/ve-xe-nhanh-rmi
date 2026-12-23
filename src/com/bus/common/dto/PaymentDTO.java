package com.bus.common.dto;

import java.math.BigDecimal;

public class PaymentDTO  implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private long paymentId;
    private long bookingId;
    private String transactionCode;
    private String provider;
    private BigDecimal amount;
    private String status;
    private String providerTransactionNo;
    private String paidAt;
    private String paymentUrl;

    public PaymentDTO() {}

    public long getPaymentId() { return paymentId; }
    public void setPaymentId(long paymentId) { this.paymentId = paymentId; }

    public long getBookingId() { return bookingId; }
    public void setBookingId(long bookingId) { this.bookingId = bookingId; }

    public String getTransactionCode() { return transactionCode; }
    public void setTransactionCode(String transactionCode) { this.transactionCode = transactionCode; }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getProviderTransactionNo() { return providerTransactionNo; }
    public void setProviderTransactionNo(String providerTransactionNo) { this.providerTransactionNo = providerTransactionNo; }

    public String getPaidAt() { return paidAt; }
    public void setPaidAt(String paidAt) { this.paidAt = paidAt; }

    public String getPaymentUrl() { return paymentUrl; }
    public void setPaymentUrl(String paymentUrl) { this.paymentUrl = paymentUrl; }

    private String updatedAt;
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
