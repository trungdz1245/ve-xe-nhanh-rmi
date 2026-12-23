package com.bus.common.dto;

import java.math.BigDecimal;

public class BookingDetailDTO  implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private long detailId;
    private long bookingId;
    private long seatId;
    private String seatNumber;
    private BigDecimal price;
    private String status;
    private String boardingStatus; // NOT_BOARDED, BOARDED

    public BookingDetailDTO() {}

    public long getDetailId() { return detailId; }
    public void setDetailId(long detailId) { this.detailId = detailId; }

    public long getBookingId() { return bookingId; }
    public void setBookingId(long bookingId) { this.bookingId = bookingId; }

    public long getSeatId() { return seatId; }
    public void setSeatId(long seatId) { this.seatId = seatId; }

    public String getSeatNumber() { return seatNumber; }
    public void setSeatNumber(String seatNumber) { this.seatNumber = seatNumber; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getBoardingStatus() { return boardingStatus; }
    public void setBoardingStatus(String boardingStatus) { this.boardingStatus = boardingStatus; }

    private String updatedAt;
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
