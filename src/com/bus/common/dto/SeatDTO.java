package com.bus.common.dto;

import com.bus.common.enums.SeatStatus;

public class SeatDTO  implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private long seatId;
    private long busId;
    private String seatNumber;
    private String seatType;
    private SeatStatus status;

    public SeatDTO() {}

    public SeatDTO(long seatId, long busId, String seatNumber, String seatType, SeatStatus status) {
        this.seatId = seatId;
        this.busId = busId;
        this.seatNumber = seatNumber;
        this.seatType = seatType;
        this.status = status;
    }

    public long getSeatId() { return seatId; }
    public void setSeatId(long seatId) { this.seatId = seatId; }

    public long getBusId() { return busId; }
    public void setBusId(long busId) { this.busId = busId; }

    public String getSeatNumber() { return seatNumber; }
    public void setSeatNumber(String seatNumber) { this.seatNumber = seatNumber; }

    public String getSeatType() { return seatType; }
    public void setSeatType(String seatType) { this.seatType = seatType; }

    public SeatStatus getStatus() { return status; }
    public void setStatus(SeatStatus status) { this.status = status; }

    private String updatedAt;
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
