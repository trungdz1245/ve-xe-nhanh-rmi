package com.bus.common.dto;

import com.bus.common.enums.Role;

public class UserDTO  implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    private long userId;
    private String username;
    private String email;
    private String phone;
    private Role role;
    private String status;
    private String fullName;
    private String token;

    public UserDTO() {}

    public UserDTO(long userId, String username, String email, String phone, Role role, String status, String fullName) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.phone = phone;
        this.role = role;
        this.status = status;
        this.fullName = fullName;
    }

    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    @Override
    public String toString() {
        return (fullName != null ? fullName : username) + " (" + role + ")";
    }

    private String updatedAt;
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
