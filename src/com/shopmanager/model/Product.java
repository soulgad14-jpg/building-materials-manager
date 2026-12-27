package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.LinkedHashMap;
import java.util.Map;

public class Product {
    public String id;
    public String sku;
    public String name;
    /** BUILDING (مواد البناء), SANITARY (الأدوات الصحية), ELECTRICAL (الأدوات الكهربائية) */
    public String category;
    public String unit;
    public double costPrice;
    public double sellPrice;
    public double quantity;
    public double minStock;
    public String supplier;
    public String location;
    public String notes;

    public Product() {}

    public Product(String id, String sku, String name, String category, String unit,
                   double costPrice, double sellPrice, double quantity, double minStock,
                   String supplier, String location, String notes) {
        this.id = id;
        this.sku = sku;
        this.name = name;
        this.category = category;
        this.unit = unit;
        this.costPrice = costPrice;
        this.sellPrice = sellPrice;
        this.quantity = quantity;
        this.minStock = minStock;
        this.supplier = supplier;
        this.location = location;
        this.notes = notes;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("sku", sku);
        m.put("name", name);
        m.put("category", category);
        m.put("unit", unit);
        m.put("costPrice", JsonUtil.round3(costPrice));
        m.put("sellPrice", JsonUtil.round3(sellPrice));
        m.put("quantity", JsonUtil.round3(quantity));
        m.put("minStock", JsonUtil.round3(minStock));
        m.put("supplier", supplier == null ? "" : supplier);
        m.put("location", location == null ? "" : location);
        m.put("notes", notes == null ? "" : notes);
        return m;
    }

    public static Product fromMap(Map<String, Object> m) {
        return new Product(
            JsonUtil.asString(m, "id", ""),
            JsonUtil.asString(m, "sku", ""),
            JsonUtil.asString(m, "name", ""),
            JsonUtil.asString(m, "category", "BUILDING"),
            JsonUtil.asString(m, "unit", "قطعة"),
            JsonUtil.asDouble(m, "costPrice", 0),
            JsonUtil.asDouble(m, "sellPrice", 0),
            JsonUtil.asDouble(m, "quantity", 0),
            JsonUtil.asDouble(m, "minStock", 5),
            JsonUtil.asString(m, "supplier", ""),
            JsonUtil.asString(m, "location", ""),
            JsonUtil.asString(m, "notes", "")
        );
    }
}
