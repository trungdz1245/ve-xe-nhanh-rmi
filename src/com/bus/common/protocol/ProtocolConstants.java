package com.bus.common.protocol;

public class ProtocolConstants {
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 8888;
    public static final int AUDIO_PORT = 8889;
    public static final int RMI_REGISTRY_PORT = 1099;
    public static final String RMI_SERVICE_NAME = "BusBookingRmiService";
    public static final int HOLD_TIMEOUT_SECONDS = 1800; // 30 phút giữ ghế chờ thanh toán QR

    // Trạng thái phản hồi
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_ERROR = "ERROR";

    // AUTH
    public static final String ACTION_AUTH_REGISTER = "AUTH_REGISTER";
    public static final String ACTION_AUTH_LOGIN = "AUTH_LOGIN";
    public static final String ACTION_AUTH_LOGOUT = "AUTH_LOGOUT";
    public static final String ACTION_AUTH_CHANGE_PASSWORD = "AUTH_CHANGE_PASSWORD";

    // ADMIN
    public static final String ACTION_ADMIN_DASHBOARD = "ADMIN_DASHBOARD";
    public static final String ACTION_ADMIN_USER_LIST = "ADMIN_USER_LIST";
    public static final String ACTION_ADMIN_USER_UPDATE = "ADMIN_USER_UPDATE";
    public static final String ACTION_ADMIN_USER_LOCK = "ADMIN_USER_LOCK";
    public static final String ACTION_ADMIN_BUS_LIST = "ADMIN_BUS_LIST";
    public static final String ACTION_ADMIN_BUS_CREATE = "ADMIN_BUS_CREATE";
    public static final String ACTION_ADMIN_BUS_UPDATE = "ADMIN_BUS_UPDATE";
    public static final String ACTION_ADMIN_BUS_DELETE = "ADMIN_BUS_DELETE";
    public static final String ACTION_ADMIN_ROUTE_LIST = "ADMIN_ROUTE_LIST";
    public static final String ACTION_ADMIN_ROUTE_CREATE = "ADMIN_ROUTE_CREATE";
    public static final String ACTION_ADMIN_ROUTE_UPDATE = "ADMIN_ROUTE_UPDATE";
    public static final String ACTION_ADMIN_TRIP_LIST = "ADMIN_TRIP_LIST";
    public static final String ACTION_ADMIN_TRIP_CREATE = "ADMIN_TRIP_CREATE";
    public static final String ACTION_ADMIN_TRIP_UPDATE = "ADMIN_TRIP_UPDATE";
    public static final String ACTION_ADMIN_TRIP_CANCEL = "ADMIN_TRIP_CANCEL";
    public static final String ACTION_ADMIN_TRIP_ASSIGN = "ADMIN_TRIP_ASSIGN";
    public static final String ACTION_ADMIN_BOOKING_LIST = "ADMIN_BOOKING_LIST";
    public static final String ACTION_ADMIN_PAYMENT_LIST = "ADMIN_PAYMENT_LIST";
    public static final String ACTION_ADMIN_REVENUE = "ADMIN_REVENUE";
    public static final String ACTION_ADMIN_NOTIFICATION_SEND = "ADMIN_NOTIFICATION_SEND";

    // CUSTOMER
    public static final String ACTION_CUSTOMER_PROFILE_GET = "CUSTOMER_PROFILE_GET";
    public static final String ACTION_CUSTOMER_PROFILE_UPDATE = "CUSTOMER_PROFILE_UPDATE";
    public static final String ACTION_TRIP_SEARCH = "TRIP_SEARCH";
    public static final String ACTION_TRIP_DETAIL = "TRIP_DETAIL";
    public static final String ACTION_SEAT_MAP = "SEAT_MAP";
    public static final String ACTION_SEAT_HOLD = "SEAT_HOLD";
    public static final String ACTION_SEAT_RELEASE = "SEAT_RELEASE";
    public static final String ACTION_BOOKING_CREATE = "BOOKING_CREATE";
    public static final String ACTION_BOOKING_CANCEL = "BOOKING_CANCEL";
    public static final String ACTION_BOOKING_HISTORY = "BOOKING_HISTORY";
    public static final String ACTION_BOOKING_DETAIL = "BOOKING_DETAIL";
    public static final String ACTION_PAYMENT_CREATE = "PAYMENT_CREATE";
    public static final String ACTION_REVIEW_CREATE = "REVIEW_CREATE";

    // DRIVER
    public static final String ACTION_DRIVER_TRIP_LIST = "DRIVER_TRIP_LIST";
    public static final String ACTION_DRIVER_TRIP_DETAIL = "DRIVER_TRIP_DETAIL";
    public static final String ACTION_DRIVER_PASSENGERS = "DRIVER_PASSENGERS";
    public static final String ACTION_DRIVER_BOARDING = "DRIVER_BOARDING";
    public static final String ACTION_DRIVER_TRIP_STATUS = "DRIVER_TRIP_STATUS";
    public static final String ACTION_DRIVER_INCIDENT_CREATE = "DRIVER_INCIDENT_CREATE";
    public static final String ACTION_DRIVER_HISTORY = "DRIVER_HISTORY";

    // CHAT & NOTIFICATION
    public static final String ACTION_CHAT_SEND = "CHAT_SEND";
    public static final String ACTION_CHAT_HISTORY = "CHAT_HISTORY";
    public static final String ACTION_NOTIFICATION_LIST = "NOTIFICATION_LIST";
    public static final String ACTION_NOTIFICATION_READ = "NOTIFICATION_READ";

    // COMMON & EXTENSIONS
    public static final String ACTION_HEARTBEAT = "HEARTBEAT";
    public static final String ACTION_PING = "PING";
    public static final String ACTION_PONG = "PONG";
    public static final String ACTION_GET_ONLINE_USERS = "GET_ONLINE_USERS";

    // VOICE CALL
    public static final String ACTION_VOICE_CALL_INITIATE = "VOICE_CALL_INITIATE";
    public static final String ACTION_VOICE_CALL_RESPONSE = "VOICE_CALL_RESPONSE";
    public static final String ACTION_VOICE_CALL_END = "VOICE_CALL_END";

    // EVENTS
    public static final String EVENT_NEW_MESSAGE = "NEW_MESSAGE";
    public static final String EVENT_CHAT_MESSAGE = EVENT_NEW_MESSAGE;
    public static final String EVENT_NEW_NOTIFICATION = "NEW_NOTIFICATION";
    public static final String EVENT_TRIP_UPDATED = "TRIP_UPDATED";
    public static final String EVENT_TRIP_CANCELLED = "TRIP_CANCELLED";
    public static final String EVENT_SEAT_STATUS_CHANGED = "SEAT_STATUS_CHANGED";
    public static final String EVENT_SEAT_UPDATED = EVENT_SEAT_STATUS_CHANGED;
    public static final String EVENT_PAYMENT_SUCCESS = "PAYMENT_SUCCESS";
    public static final String EVENT_PAYMENT_FAILED = "PAYMENT_FAILED";
    public static final String EVENT_DRIVER_TRIP_STATUS_CHANGED = "DRIVER_TRIP_STATUS_CHANGED";
    public static final String EVENT_USER_STATUS = "USER_STATUS";

    public static final String EVENT_VOICE_CALL_INCOMING = "VOICE_CALL_INCOMING";
    public static final String EVENT_VOICE_CALL_ACCEPTED = "VOICE_CALL_ACCEPTED";
    public static final String EVENT_VOICE_CALL_REJECTED = "VOICE_CALL_REJECTED";
    public static final String EVENT_VOICE_CALL_ENDED = "VOICE_CALL_ENDED";
}
