package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.LinkedHashMap;
import java.util.Map;

public class InvoiceItem {
    public String productId;
    public String sku;
    public String productName;
    public String category;
    public String unit;
    public double quantity;
    public double unitPrice;
    public double costPrice;
    public double lineTotal;

    public InvoiceItem() {}

    public InvoiceItem(String productId, String sku, String productName, String category,
                       String unit, double quantity, double unitPrice, double costPrice) {
        this.productId = productId;
        this.sku = sku;
        this.productName = productName;
        this.category = category;
        this.unit = unit;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.costPrice = costPrice;
        this.lineTotal = JsonUtil.round3(quantity * unitPrice);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("productId", productId);
        m.put("sku", sku == null ? "" : sku);
        m.put("productName", productName);
        m.put("category", category == null ? "BUILDING" : category);
        m.put("unit", unit == null ? "قطعة" : unit);
        m.put("quantity", JsonUtil.round3(quantity));
        m.put("unitPrice", JsonUtil.round3(unitPrice));
        m.put("costPrice", JsonUtil.round3(costPrice));
        m.put("lineTotal", JsonUtil.round3(lineTotal));
        return m;
    }

    public static InvoiceItem fromMap(Map<String, Object> m) {
        InvoiceItem item = new InvoiceItem(
            JsonUtil.asString(m, "productId", ""),
            JsonUtil.asString(m, "sku", ""),
            JsonUtil.asString(m, "productName", ""),
            JsonUtil.asString(m, "category", "BUILDING"),
            JsonUtil.asString(m, "unit", "قطعة"),
            JsonUtil.asDouble(m, "quantity", 1),
            JsonUtil.asDouble(m, "unitPrice", 0),
            JsonUtil.asDouble(m, "costPrice", 0)
        );
        if (m.containsKey("lineTotal")) {
            item.lineTotal = JsonUtil.asDouble(m, "lineTotal", item.lineTotal);
        }
        return item;
    }
}
