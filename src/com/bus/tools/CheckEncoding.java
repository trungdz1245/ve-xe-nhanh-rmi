package com.bus.tools;

import com.bus.server.database.DatabaseConnection;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

public class CheckEncoding {
    public static void main(String[] args) {
        try {
            System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
            try (Connection conn = DatabaseConnection.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT route_id, departure, destination FROM routes")) {
                while (rs.next()) {
                    System.out.println("Route #" + rs.getInt("route_id") + ": " + rs.getString("departure") + " -> " + rs.getString("destination"));
                }
            }

            try (Connection conn = DatabaseConnection.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT bus_id, plate_number, bus_type FROM buses")) {
                while (rs.next()) {
                    System.out.println("Bus #" + rs.getInt("bus_id") + ": " + rs.getString("plate_number") + " (" + rs.getString("bus_type") + ")");
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
