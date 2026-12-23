package shared;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ảnh chụp toàn bộ dữ liệu các bảng trên một Server để đối soát & đồng bộ bù khi khởi động.
 */
public class SyncSnapshot implements Serializable {
    private static final long serialVersionUID = 1L;

    private String sourceNodeId;
    private long generatedAtMillis;
    private String dbFingerprint;
    private final Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();

    public String getDbFingerprint() {
        return dbFingerprint;
    }

    public void setDbFingerprint(String dbFingerprint) {
        this.dbFingerprint = dbFingerprint;
    }

    public String getSourceNodeId() {
        return sourceNodeId;
    }

    public void setSourceNodeId(String sourceNodeId) {
        this.sourceNodeId = sourceNodeId;
    }

    public long getGeneratedAtMillis() {
        return generatedAtMillis;
    }

    public void setGeneratedAtMillis(long generatedAtMillis) {
        this.generatedAtMillis = generatedAtMillis;
    }

    public Map<String, List<Map<String, Object>>> getTables() {
        return tables;
    }

    public void putTable(String tableName, List<Map<String, Object>> rows) {
        tables.put(tableName, rows);
    }
}
