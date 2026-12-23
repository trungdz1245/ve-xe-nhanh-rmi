package com.bus.server.config;

import java.io.InputStream;
import java.util.Properties;

/**
 * Cấu hình kết nối XAMPP MySQL / MariaDB Database.
 * Ưu tiên: System Property (-D) > Biến môi trường (OS/.env) > application.properties > Mặc định XAMPP.
 */
public class DatabaseConfig {
    private static String host = "localhost";
    private static int port = 3306;
    private static String dbName = "bus_booking";
    private static String username = "root";
    private static String password = "";

    static {
        loadConfig();
    }

    private static void loadConfig() {
        try (InputStream is = DatabaseConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (is != null) {
                Properties props = new Properties();
                props.load(is);
                host = resolveValue(props.getProperty("db.host"), host);
                String portStr = resolveValue(props.getProperty("db.port"), String.valueOf(port));
                try { port = Integer.parseInt(portStr); } catch (NumberFormatException ignored) {}
                dbName = resolveValue(props.getProperty("db.name"), dbName);
                username = resolveValue(props.getProperty("db.user"), username);
                password = resolveValue(props.getProperty("db.password"), password);
            }
        } catch (Exception ignored) {}

        // Ưu tiên System Property / biến môi trường (.env được nạp vào System Property bởi BusApplication)
        host = getOverride("DB_HOST", host);
        String portOverride = getOverride("DB_PORT", String.valueOf(port));
        try { port = Integer.parseInt(portOverride); } catch (NumberFormatException ignored) {}
        dbName = getOverride("DB_NAME", dbName);
        username = getOverride("DB_USER", username);
        String pwOverride = System.getProperty("DB_PASSWORD");
        if (pwOverride == null) pwOverride = System.getenv("DB_PASSWORD");
        if (pwOverride != null) password = pwOverride;
    }

    private static String getOverride(String key, String current) {
        String prop = System.getProperty(key);
        if (prop != null && !prop.isBlank()) return prop.trim();
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) return env.trim();
        return current;
    }

    private static String resolveValue(String val, String defaultVal) {
        if (val == null || val.isBlank()) return defaultVal;
        val = val.trim();
        if (val.startsWith("${") && val.endsWith("}")) {
            String inner = val.substring(2, val.length() - 1);
            int colonIdx = inner.indexOf(':');
            if (colonIdx >= 0) {
                String envKey = inner.substring(0, colonIdx);
                String fallback = inner.substring(colonIdx + 1);
                String propVal = System.getProperty(envKey);
                if (propVal != null && !propVal.isBlank()) return propVal.trim();
                String envVal = System.getenv(envKey);
                return (envVal != null && !envVal.isBlank()) ? envVal.trim() : fallback;
            } else {
                String propVal = System.getProperty(inner);
                if (propVal != null && !propVal.isBlank()) return propVal.trim();
                String envVal = System.getenv(inner);
                return (envVal != null && !envVal.isBlank()) ? envVal.trim() : defaultVal;
            }
        }
        return val;
    }

    public static String getServerJdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port
                + "/?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false";
    }

    public static String getJdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + dbName
                + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false";
    }

    public static String getHost() { return host; }
    public static int getPort() { return port; }
    public static String getUsername() { return username; }
    public static String getPassword() { return password; }
    public static String getDbName() { return dbName; }
    public static String getDbPath() { return host + ":" + port + "/" + dbName; }

    public static void setDbName(String name) {
        if (name != null && !name.isBlank()) dbName = name.trim();
    }

    public static void setDbPath(String name) {
        setDbName(name);
    }
}
