package com.bus.test;

import com.bus.common.dto.BusDTO;
import com.bus.common.protocol.ProtocolConstants;
import com.bus.common.rmi.IBusBookingRmiService;
import shared.DataSyncService;
import shared.SyncSnapshot;

import java.io.File;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.List;

/**
 * Kiểm thử tích hợp thực tế luồng đồng bộ dữ liệu 2 chiều qua Java RMI
 * giữa Server 1 (port 1099) và Server 2 (port 1100).
 */
public class RmiSyncIntegrationTest {

    private static final String DB_1 = "bus_booking_test_1099";
    private static final String DB_2 = "bus_booking_test_1100";

    public static void main(String[] args) throws Exception {
        System.out.println("=================================================================");
        System.out.println("  KIỂM THỬ TÍCH HỢP ĐỒNG BỘ 2 CHIỀU JAVA RMI (1099 <-> 1100)");
        System.out.println("=================================================================");

        cleanupTestDbFiles();

        Process s1 = null;
        Process s2 = null;
        try {
            // Khởi động Server 1 (1099) và Server 2 (1100)
            s1 = startServerProcess(1099, DB_1);
            IBusBookingRmiService api1 = waitForRmiService(1099, 15000);

            s2 = startServerProcess(1100, DB_2);
            IBusBookingRmiService api2 = waitForRmiService(1100, 15000);

            // Chờ cả 2 server khởi tạo xong DB MySQL trước khi bắt đầu kịch bản realtime
            api1.getAllBuses();
            api2.getAllBuses();
            Thread.sleep(500);

            // =================================================================
            // KỊCH BẢN 1: S1 -> S2 (Thêm, Sửa, Xóa trên Server 1 -> kiểm tra Server 2)
            // =================================================================
            System.out.println("\n[KỊCH BẢN 1] S1 (1099) -> S2 (1100): Thêm, Sửa, Xóa...");
            String plate1 = "99A-111.11";
            long busId1 = api1.createBus(plate1, "Limousine Test S1", 20);
            assertTrue(busId1 > 0, "S1 createBus phải trả về ID > 0");

            BusDTO b2Added = waitUntilBusFound(api2, plate1, 10000);
            assertNotNull(b2Added, "S2 phải nhận được xe vừa thêm từ S1");
            assertEquals("Limousine Test S1", b2Added.getBusType(), "Loại xe trên S2 phải khớp S1");

            // Kiểm tra không lặp vô hạn (số lượng xe trùng biển số trên S1 & S2 đều đúng 1)
            Thread.sleep(600);
            assertEquals(1L, countByPlate(api1.getAllBuses(), plate1), "S1 không được trùng bản ghi");
            assertEquals(1L, countByPlate(api2.getAllBuses(), plate1), "S2 không được trùng bản ghi");

            // Sửa trên S1
            boolean upd1 = api1.updateBus(busId1, plate1, "Limousine S1 Updated", 24, "ACTIVE");
            assertTrue(upd1, "S1 updateBus phải thành công");
            waitUntilBusType(api2, plate1, "Limousine S1 Updated", 5000);

            // Xóa (INACTIVE) trên S1
            boolean del1 = api1.deleteBus(busId1);
            assertTrue(del1, "S1 deleteBus phải thành công");
            waitUntilBusStatus(api2, plate1, "INACTIVE", 5000);
            System.out.println("  [PASS] Kịch bản 1 (S1 -> S2) đạt 100%!");

            // =================================================================
            // KỊCH BẢN 2: S2 -> S1 (Thêm, Sửa, Xóa trên Server 2 -> kiểm tra Server 1)
            // =================================================================
            System.out.println("\n[KỊCH BẢN 2] S2 (1100) -> S1 (1099): Thêm, Sửa, Xóa...");
            String plate2 = "88B-222.22";
            long busId2 = api2.createBus(plate2, "Sleeper Test S2", 34);
            assertTrue(busId2 > 0, "S2 createBus phải trả về ID > 0");

            BusDTO b1Added = waitUntilBusFound(api1, plate2, 5000);
            assertNotNull(b1Added, "S1 phải nhận được xe vừa thêm từ S2");
            assertEquals("Sleeper Test S2", b1Added.getBusType(), "Loại xe trên S1 phải khớp S2");

            boolean upd2 = api2.updateBus(busId2, plate2, "Sleeper S2 Updated", 36, "ACTIVE");
            assertTrue(upd2, "S2 updateBus phải thành công");
            waitUntilBusType(api1, plate2, "Sleeper S2 Updated", 5000);

            boolean del2 = api2.deleteBus(busId2);
            assertTrue(del2, "S2 deleteBus phải thành công");
            waitUntilBusStatus(api1, plate2, "INACTIVE", 5000);
            System.out.println("  [PASS] Kịch bản 2 (S2 -> S1) đạt 100%!");

            // =================================================================
            // KỊCH BẢN 3: Chịu lỗi khi Server 2 tắt (S1 vẫn thêm/xóa bình thường)
            // =================================================================
            System.out.println("\n[KỊCH BẢN 3] Tắt Server 2 -> Thêm & Xóa trên Server 1...");
            stopProcess(s2);
            s2 = null;
            Thread.sleep(800);

            String offlinePlate1 = "77C-333.33";
            String offlinePlate2 = "77C-444.44";
            long offId1 = api1.createBus(offlinePlate1, "Offline Bus 1", 16);
            long offId2 = api1.createBus(offlinePlate2, "Offline Bus 2", 29);
            assertTrue(offId1 > 0 && offId2 > 0, "S1 phải tạo được xe khi S2 tắt mà không văng exception");
            boolean offDel = api1.deleteBus(offId2);
            assertTrue(offDel, "S1 phải xóa được xe khi S2 tắt");
            System.out.println("  [PASS] Kịch bản 3 (Chạy độc lập khi S2 offline) đạt 100%!");

            // =================================================================
            // KỊCH BẢN 4: Đồng bộ bù khi Server 2 khởi động lại
            // =================================================================
            System.out.println("\n[KỊCH BẢN 4] Khởi động lại Server 2 -> Kiểm tra đồng bộ bù...");
            s2 = startServerProcess(1100, DB_2);
            api2 = waitForRmiService(1100, 15000);

            BusDTO syncedOff1 = waitUntilBusFound(api2, offlinePlate1, 5000);
            assertNotNull(syncedOff1, "S2 phải tự kéo được xe " + offlinePlate1 + " phát sinh lúc offline");
            assertEquals("Offline Bus 1", syncedOff1.getBusType(), "Thông tin xe đồng bộ bù phải khớp");

            BusDTO syncedOff2 = waitUntilBusFound(api2, offlinePlate2, 5000);
            assertNotNull(syncedOff2, "S2 phải tự kéo được xe " + offlinePlate2 + " phát sinh lúc offline");
            assertEquals("INACTIVE", syncedOff2.getStatus(), "Trạng thái xóa lúc offline phải khớp");

            // Kiểm tra getFullData() trên cả 2 server
            DataSyncService sync1 = (DataSyncService) LocateRegistry.getRegistry("127.0.0.1", 1099).lookup(DataSyncService.SERVICE_NAME);
            DataSyncService sync2 = (DataSyncService) LocateRegistry.getRegistry("127.0.0.1", 1100).lookup(DataSyncService.SERVICE_NAME);
            SyncSnapshot snap1 = sync1.getFullData();
            SyncSnapshot snap2 = sync2.getFullData();
            assertEquals(snap1.getTables().get("buses").size(), snap2.getTables().get("buses").size(),
                    "Tổng số bản ghi bảng buses giữa S1 và S2 phải khớp 100%");
            System.out.println("  [PASS] Kịch bản 4 (Đồng bộ bù lúc khởi động) đạt 100%!");

            System.out.println("\n=================================================================");
            System.out.println("  TẤT CẢ 4 KỊCH BẢN ĐỒNG BỘ 2 CHIỀU ĐÃ PASS 100%!");
            System.out.println("=================================================================");

        } finally {
            stopProcess(s1);
            stopProcess(s2);
            cleanupTestDbFiles();
        }
    }

    private static Process startServerProcess(int port, String dbPath) throws Exception {
        String javaBin = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
        String cp = "target/classes;lib/*";
        ProcessBuilder pb = new ProcessBuilder(
                javaBin,
                "-Djava.rmi.server.hostname=127.0.0.1",
                "-cp", cp,
                "com.bus.server.rmi.RmiServerMain",
                String.valueOf(port),
                dbPath
        );
        pb.redirectErrorStream(true);
        pb.redirectOutput(new File("target/server_" + port + ".log"));
        return pb.start();
    }

    private static void stopProcess(Process p) {
        if (p != null && p.isAlive()) {
            p.destroy();
            try {
                if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException e) {
                p.destroyForcibly();
            }
        }
    }

    private static IBusBookingRmiService waitForRmiService(int port, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Exception lastEx = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                Registry reg = LocateRegistry.getRegistry("127.0.0.1", port);
                IBusBookingRmiService svc = (IBusBookingRmiService) reg.lookup(ProtocolConstants.RMI_SERVICE_NAME);
                svc.ping();
                return svc;
            } catch (Exception e) {
                lastEx = e;
                Thread.sleep(300);
            }
        }
        throw new IllegalStateException("Timeout chờ RMI Server cổng " + port, lastEx);
    }

    private static BusDTO waitUntilBusFound(IBusBookingRmiService api, String plate, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (BusDTO b : api.getAllBuses()) {
                if (plate.equals(b.getPlateNumber())) return b;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private static void waitUntilBusType(IBusBookingRmiService api, String plate, String expectedType, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            BusDTO b = waitUntilBusFound(api, plate, 500);
            if (b != null && expectedType.equals(b.getBusType())) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Timeout chờ cập nhật busType='" + expectedType + "' cho " + plate);
    }

    private static void waitUntilBusStatus(IBusBookingRmiService api, String plate, String expectedStatus, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            BusDTO b = waitUntilBusFound(api, plate, 500);
            if (b != null && expectedStatus.equals(b.getStatus())) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Timeout chờ cập nhật status='" + expectedStatus + "' cho " + plate);
    }

    private static long countByPlate(List<BusDTO> list, String plate) {
        return list.stream().filter(b -> plate.equals(b.getPlateNumber())).count();
    }

    private static void cleanupTestDbFiles() {
        try (java.sql.Connection conn = java.sql.DriverManager.getConnection(
                com.bus.server.config.DatabaseConfig.getServerJdbcUrl(),
                com.bus.server.config.DatabaseConfig.getUsername(),
                com.bus.server.config.DatabaseConfig.getPassword());
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("DROP DATABASE IF EXISTS `" + DB_1 + "`");
            stmt.executeUpdate("DROP DATABASE IF EXISTS `" + DB_2 + "`");
        } catch (Exception e) {
            System.err.println("[Cleanup] Không thể xóa DB test MySQL: " + e.getMessage());
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("ASSERTION FAILED: " + msg);
    }

    private static void assertNotNull(Object obj, String msg) {
        if (obj == null) throw new AssertionError("ASSERTION FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("ASSERTION FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }
}
