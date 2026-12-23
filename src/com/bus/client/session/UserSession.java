package com.bus.client.session;

import com.bus.common.dto.UserDTO;

public class UserSession {
    private static UserDTO currentUser;
    private static String token;

    public static UserDTO getUser() { return currentUser; }
    public static void setUser(UserDTO user) { currentUser = user; }

    public static String getToken() { return token; }
    public static void setToken(String t) { token = t; }

    public static boolean isLoggedIn() { return currentUser != null && token != null; }

    public static void clear() {
        currentUser = null;
        token = null;
    }
}
