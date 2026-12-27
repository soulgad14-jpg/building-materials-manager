package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.LinkedHashMap;
import java.util.Map;

public class Customer {
    public String id;
    public String name;
    public String phone;
    /** INDIVIDUAL (عميل فردي), CONTRACTOR (مقاول), COMPANY (شركة) */
    public String type;
    public String address;
    public double balance;
    public double totalPurchases;
    public String notes;

    public Customer() {}

    public Customer(String id, String name, String phone, String type, String address,
                    double balance, double totalPurchases, String notes) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.type = type;
        this.address = address;
        this.balance = balance;
        this.totalPurchases = totalPurchases;
        this.notes = notes;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("phone", phone == null ? "" : phone);
        m.put("type", type == null ? "INDIVIDUAL" : type);
        m.put("address", address == null ? "" : address);
        m.put("balance", JsonUtil.round3(balance));
        m.put("totalPurchases", JsonUtil.round3(totalPurchases));
        m.put("notes", notes == null ? "" : notes);
        return m;
    }

    public static Customer fromMap(Map<String, Object> m) {
        return new Customer(
            JsonUtil.asString(m, "id", ""),
            JsonUtil.asString(m, "name", ""),
            JsonUtil.asString(m, "phone", ""),
            JsonUtil.asString(m, "type", "INDIVIDUAL"),
            JsonUtil.asString(m, "address", ""),
            JsonUtil.asDouble(m, "balance", 0),
            JsonUtil.asDouble(m, "totalPurchases", 0),
            JsonUtil.asString(m, "notes", "")
        );
    }
}
