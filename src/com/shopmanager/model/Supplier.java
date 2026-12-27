package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.LinkedHashMap;
import java.util.Map;

public class Supplier {
    public String id;
    public String name;
    public String phone;
    /** BUILDING, SANITARY, ELECTRICAL, ALL */
    public String specialty;
    public String address;
    public double balance;
    public String notes;

    public Supplier() {}

    public Supplier(String id, String name, String phone, String specialty,
                    String address, double balance, String notes) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.specialty = specialty;
        this.address = address;
        this.balance = balance;
        this.notes = notes;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("phone", phone == null ? "" : phone);
        m.put("specialty", specialty == null ? "ALL" : specialty);
        m.put("address", address == null ? "" : address);
        m.put("balance", JsonUtil.round3(balance));
        m.put("notes", notes == null ? "" : notes);
        return m;
    }

    public static Supplier fromMap(Map<String, Object> m) {
        return new Supplier(
            JsonUtil.asString(m, "id", ""),
            JsonUtil.asString(m, "name", ""),
            JsonUtil.asString(m, "phone", ""),
            JsonUtil.asString(m, "specialty", "ALL"),
            JsonUtil.asString(m, "address", ""),
            JsonUtil.asDouble(m, "balance", 0),
            JsonUtil.asString(m, "notes", "")
        );
    }
}
