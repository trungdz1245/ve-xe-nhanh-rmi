package com.bus.common.dto;

public class RouteDTO  implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private long routeId;
    private String departure;
    private String destination;
    private double distanceKm;
    private int estimatedDuration;

    public RouteDTO() {}

    public RouteDTO(long routeId, String departure, String destination, double distanceKm, int estimatedDuration) {
        this.routeId = routeId;
        this.departure = departure;
        this.destination = destination;
        this.distanceKm = distanceKm;
        this.estimatedDuration = estimatedDuration;
    }

    public long getRouteId() { return routeId; }
    public void setRouteId(long routeId) { this.routeId = routeId; }

    public String getDeparture() { return departure; }
    public void setDeparture(String departure) { this.departure = departure; }

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double distanceKm) { this.distanceKm = distanceKm; }

    public int getEstimatedDuration() { return estimatedDuration; }
    public void setEstimatedDuration(int estimatedDuration) { this.estimatedDuration = estimatedDuration; }

    @Override
    public String toString() {
        return departure + " ➔ " + destination + " (" + (int)distanceKm + " km)";
    }

    private String updatedAt;
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
