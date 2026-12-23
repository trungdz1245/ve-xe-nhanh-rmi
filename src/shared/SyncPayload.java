package shared;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Payload linh hoạt dùng để truyền tham số đồng bộ cho các thao tác đặc thù
 * (đổi trạng thái, gán tài xế, giữ/nhả ghế, đổi mật khẩu, thanh toán...).
 */
public class SyncPayload implements Serializable {
    private static final long serialVersionUID = 1L;

    private final Map<String, Object> fields = new HashMap<>();
    private String updatedAt;

    public SyncPayload() {
    }

    public SyncPayload put(String key, Object value) {
        fields.put(key, value);
        return this;
    }

    public Object get(String key) {
        return fields.get(key);
    }

    public String getString(String key) {
        Object val = fields.get(key);
        return val != null ? String.valueOf(val) : null;
    }

    public Long getLong(String key) {
        Object val = fields.get(key);
        if (val instanceof Number) return ((Number) val).longValue();
        if (val instanceof String) return Long.parseLong((String) val);
        return null;
    }

    public Integer getInt(String key) {
        Object val = fields.get(key);
        if (val instanceof Number) return ((Number) val).intValue();
        if (val instanceof String) return Integer.parseInt((String) val);
        return null;
    }

    public Double getDouble(String key) {
        Object val = fields.get(key);
        if (val instanceof Number) return ((Number) val).doubleValue();
        if (val instanceof String) return Double.parseDouble((String) val);
        return null;
    }

    public Boolean getBoolean(String key) {
        Object val = fields.get(key);
        if (val instanceof Boolean) return (Boolean) val;
        if (val instanceof String) return Boolean.parseBoolean((String) val);
        return null;
    }

    public Map<String, Object> getFields() {
        return fields;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
