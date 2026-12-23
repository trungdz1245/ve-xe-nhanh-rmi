package com.bus.server.service;

import com.bus.common.dto.BookingDTO;
import com.bus.common.dto.IncidentDTO;
import com.bus.common.dto.TripDTO;
import com.bus.common.enums.TripStatus;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.server.network.ClientManager;
import com.bus.server.repository.BookingRepository;
import com.bus.server.repository.IncidentRepository;
import com.bus.server.repository.PaymentRepository;
import com.bus.server.repository.TripRepository;

import java.util.List;

public class DriverService {
    private final TripRepository tripRepository = new TripRepository();
    private final BookingRepository bookingRepository = new BookingRepository();
    private final IncidentRepository incidentRepository = new IncidentRepository();
    private final PaymentRepository paymentRepository = new PaymentRepository();

    public List<TripDTO> getDriverTrips(long driverId) {
        return tripRepository.findTripsByDriverId(driverId);
    }

    public List<BookingDTO> getTripPassengers(long tripId, long driverId) {
        TripDTO t = tripRepository.findById(tripId);
        if (t == null || t.getDriverId() == null || t.getDriverId() != driverId) {
            throw new SecurityException("Bạn không được phân công chuyến xe này!");
        }
        return bookingRepository.findBookingsByTripId(tripId);
    }

    public boolean updateTripStatus(long tripId, long driverId, TripStatus newStatus) {
        TripDTO t = tripRepository.findById(tripId);
        if (t == null || t.getDriverId() == null || t.getDriverId() != driverId) {
            throw new SecurityException("Bạn không có quyền cập nhật chuyến xe này!");
        }

        // Kiểm tra hợp lệ chuyển trạng thái: SCHEDULED -> PREPARING -> DEPARTED -> ARRIVED -> COMPLETED
        boolean ok = tripRepository.updateTripStatus(tripId, newStatus);
        if (ok) {
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_DRIVER_TRIP_STATUS_CHANGED, t);
        }
        return ok;
    }

    public boolean updateBoarding(long detailId, boolean boarded) {
        return bookingRepository.updateBoarding(detailId, boarded);
    }

    public boolean collectOnBoardPayment(long bookingId, long driverId) throws Exception {
        BookingDTO b = bookingRepository.findById(bookingId);
        if (b == null) throw new IllegalArgumentException("Đơn đặt vé không tồn tại!");
        TripDTO t = tripRepository.findById(b.getTripId());
        if (t == null || t.getDriverId() == null || t.getDriverId() != driverId) {
            throw new SecurityException("Bạn không được phân công chuyến xe của đơn vé này!");
        }
        String ref = "CASH-DRV" + driverId + "-" + System.currentTimeMillis();
        boolean ok = paymentRepository.markOnBoardPaid(bookingId, ref);
        if (ok) {
            ClientManager.broadcastEvent(ProtocolConstants.EVENT_SEAT_STATUS_CHANGED, b.getTripId());
        }
        return ok;
    }

    public long reportIncident(long tripId, long driverId, String description) {
        return incidentRepository.createIncident(tripId, driverId, description);
    }

    public List<IncidentDTO> getIncidents() {
        return incidentRepository.findAll();
    }
}
