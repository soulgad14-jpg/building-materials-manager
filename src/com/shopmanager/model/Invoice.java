package com.shopmanager.model;

import com.shopmanager.util.JsonUtil;
import java.util.*;

public class Invoice {
    public String id;
    public String invoiceNumber;
    public String createdAt;
    public String customerId;
    public String customerName;
    public String customerPhone;
    public String createdBy = "المدير العام";
    public List<InvoiceItem> items = new ArrayList<>();
    public double subtotal;
    public double discount;
    public double taxRate;
    public double taxAmount;
    public double total;
    public double paidAmount;
    public double remainingAmount;
    /** CASH, CARD, TRANSFER, CREDIT */
    public String paymentMethod;
    /** PAID, PARTIAL, CREDIT, VOIDED */
    public String status;
    public String notes;

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("invoiceNumber", invoiceNumber);
        m.put("createdAt", createdAt);
        m.put("customerId", customerId == null ? "" : customerId);
        m.put("customerName", customerName == null ? "عميل نقدي" : customerName);
        m.put("customerPhone", customerPhone == null ? "" : customerPhone);
        m.put("createdBy", createdBy == null ? "المدير العام" : createdBy);
        List<Map<String, Object>> itemMaps = new ArrayList<>();
        for (InvoiceItem it : items) {
            itemMaps.add(it.toMap());
        }
        m.put("items", itemMaps);
        m.put("subtotal", JsonUtil.round3(subtotal));
        m.put("discount", JsonUtil.round3(discount));
        m.put("taxRate", JsonUtil.round3(taxRate));
        m.put("taxAmount", JsonUtil.round3(taxAmount));
        m.put("total", JsonUtil.round3(total));
        m.put("paidAmount", JsonUtil.round3(paidAmount));
        m.put("remainingAmount", JsonUtil.round3(remainingAmount));
        m.put("paymentMethod", paymentMethod == null ? "CASH" : paymentMethod);
        m.put("status", status == null ? "PAID" : status);
        m.put("notes", notes == null ? "" : notes);
        return m;
    }

    public static Invoice fromMap(Map<String, Object> m) {
        Invoice inv = new Invoice();
        inv.id = JsonUtil.asString(m, "id", "");
        inv.invoiceNumber = JsonUtil.asString(m, "invoiceNumber", "");
        inv.createdAt = JsonUtil.asString(m, "createdAt", "");
        inv.customerId = JsonUtil.asString(m, "customerId", "");
        inv.customerName = JsonUtil.asString(m, "customerName", "عميل نقدي");
        inv.customerPhone = JsonUtil.asString(m, "customerPhone", "");
        inv.createdBy = JsonUtil.asString(m, "createdBy", "المدير العام");
        for (Object obj : JsonUtil.asList(m, "items")) {
            inv.items.add(InvoiceItem.fromMap(JsonUtil.asMap(obj)));
        }
        inv.subtotal = JsonUtil.asDouble(m, "subtotal", 0);
        inv.discount = JsonUtil.asDouble(m, "discount", 0);
        inv.taxRate = JsonUtil.asDouble(m, "taxRate", 5);
        inv.taxAmount = JsonUtil.asDouble(m, "taxAmount", 0);
        inv.total = JsonUtil.asDouble(m, "total", 0);
        inv.paidAmount = JsonUtil.asDouble(m, "paidAmount", 0);
        inv.remainingAmount = JsonUtil.asDouble(m, "remainingAmount", 0);
        inv.paymentMethod = JsonUtil.asString(m, "paymentMethod", "CASH");
        inv.status = JsonUtil.asString(m, "status", "PAID");
        inv.notes = JsonUtil.asString(m, "notes", "");
        return inv;
    }
}
