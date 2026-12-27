package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.LinkedHashMap;
import java.util.Map;

public class User {
    public String id;
    public String username;
    public String fullName;
    /** ADMIN, CASHIER, STOREKEEPER, ACCOUNTANT */
    public String role;
    public String phone;
    public boolean active = true;
    public String createdAt;
    public String lastLogin;

    public User() {}

    public User(String id, String username, String fullName, String role,
                String phone, boolean active, String createdAt, String lastLogin) {
        this.id = id;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
        this.phone = phone;
        this.active = active;
        this.createdAt = createdAt;
        this.lastLogin = lastLogin;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("username", username);
        m.put("fullName", fullName);
        m.put("role", role == null ? "CASHIER" : role);
        m.put("phone", phone == null ? "" : phone);
        m.put("active", active);
        m.put("createdAt", createdAt == null ? "" : createdAt);
        m.put("lastLogin", lastLogin == null ? "" : lastLogin);
        return m;
    }

    public static User fromMap(Map<String, Object> m) {
        return new User(
            JsonUtil.asString(m, "id", ""),
            JsonUtil.asString(m, "username", "").trim(),
            JsonUtil.asString(m, "fullName", "").trim(),
            JsonUtil.asString(m, "role", "CASHIER"),
            JsonUtil.asString(m, "phone", ""),
            JsonUtil.asBoolean(m, "active", true),
            JsonUtil.asString(m, "createdAt", ""),
            JsonUtil.asString(m, "lastLogin", "")
        );
    }
}
