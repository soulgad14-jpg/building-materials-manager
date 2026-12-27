package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.*;

public class PurchaseOrder {
    public String id;
    public String poNumber;
    public String createdAt;
    public String supplierId;
    public String supplierName;
    public List<InvoiceItem> items = new ArrayList<>();
    public double total;
    public String status;
    public String notes;

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("poNumber", poNumber);
        m.put("createdAt", createdAt);
        m.put("supplierId", supplierId == null ? "" : supplierId);
        m.put("supplierName", supplierName == null ? "" : supplierName);
        List<Map<String, Object>> itemMaps = new ArrayList<>();
        for (InvoiceItem it : items) {
            itemMaps.add(it.toMap());
        }
        m.put("items", itemMaps);
        m.put("total", JsonUtil.round3(total));
        m.put("status", status == null ? "RECEIVED" : status);
        m.put("notes", notes == null ? "" : notes);
        return m;
    }

    public static PurchaseOrder fromMap(Map<String, Object> m) {
        PurchaseOrder po = new PurchaseOrder();
        po.id = JsonUtil.asString(m, "id", "");
        po.poNumber = JsonUtil.asString(m, "poNumber", "");
        po.createdAt = JsonUtil.asString(m, "createdAt", "");
        po.supplierId = JsonUtil.asString(m, "supplierId", "");
        po.supplierName = JsonUtil.asString(m, "supplierName", "");
        for (Object obj : JsonUtil.asList(m, "items")) {
            po.items.add(InvoiceItem.fromMap(JsonUtil.asMap(obj)));
        }
        po.total = JsonUtil.asDouble(m, "total", 0);
        po.status = JsonUtil.asString(m, "status", "RECEIVED");
        po.notes = JsonUtil.asString(m, "notes", "");
        return po;
    }
}
