package com.bus.common.dto;

public class BusDTO  implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private long busId;
    private String plateNumber;
    private String busType;
    private int totalSeats;
    private String status;

    public BusDTO() {}

    public BusDTO(long busId, String plateNumber, String busType, int totalSeats, String status) {
        this.busId = busId;
        this.plateNumber = plateNumber;
        this.busType = busType;
        this.totalSeats = totalSeats;
        this.status = status;
    }

    public long getBusId() { return busId; }
    public void setBusId(long busId) { this.busId = busId; }

    public String getPlateNumber() { return plateNumber; }
    public void setPlateNumber(String plateNumber) { this.plateNumber = plateNumber; }

    public String getBusType() { return busType; }
    public void setBusType(String busType) { this.busType = busType; }

    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    @Override
    public String toString() {
        return plateNumber + " (" + busType + " - " + totalSeats + " chỗ)";
    }

    private String updatedAt;
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
