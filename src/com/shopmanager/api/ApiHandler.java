package com.shopmanager.api;

import com.shopmanager.model.*;
import com.shopmanager.store.DataStore;
import com.shopmanager.util.JsonUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * RESTful API router for /api/* endpoints.
 */
public class ApiHandler implements HttpHandler {
    private final DataStore store;

    public ApiHandler(DataStore store) {
        this.store = store;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        if ("OPTIONS".equals(method)) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String path = exchange.getRequestURI().getPath();
        try {
            if (path.equals("/api/dashboard") || path.equals("/api/reports")) {
                sendJson(exchange, 200, store.buildDashboardAndReports());
                return;
            }
            if (path.equals("/api/reports/export.csv") && "GET".equals(method)) {
                byte[] csv = store.exportInvoicesCsv().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=UTF-8");
                exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"invoices-report.csv\"");
                exchange.sendResponseHeaders(200, csv.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(csv);
                }
                return;
            }
            if (path.equals("/api/database/backup") && "GET".equals(method)) {
                byte[] dbBytes = store.createDatabaseBackupBytes();
                exchange.getResponseHeaders().set("Content-Type", "application/x-sqlite3");
                exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"shop-backup.db\"");
                exchange.sendResponseHeaders(200, dbBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(dbBytes);
                }
                return;
            }
            if (path.equals("/api/bootstrap") && "GET".equals(method)) {
                Map<String, Object> boot = new LinkedHashMap<>();
                boot.put("settings", store.getSettings().toMap());
                boot.put("dashboard", store.buildDashboardAndReports());
                boot.put("products", toMaps(store.getProducts()));
                boot.put("customers", toCustomerMaps(store.getCustomers()));
                boot.put("suppliers", toSupplierMaps(store.getSuppliers()));
                boot.put("invoices", toInvoiceMaps(store.getInvoices()));
                boot.put("purchases", toPurchaseMaps(store.getPurchases()));
                sendJson(exchange, 200, boot);
                return;
            }
            if (path.startsWith("/api/products")) {
                handleProducts(exchange, method, path);
                return;
            }
            if (path.startsWith("/api/invoices")) {
                handleInvoices(exchange, method, path);
                return;
            }
            if (path.startsWith("/api/customers")) {
                handleCustomers(exchange, method, path);
                return;
            }
            if (path.startsWith("/api/suppliers")) {
                handleSuppliers(exchange, method, path);
                return;
            }
            if (path.startsWith("/api/purchases")) {
                handlePurchases(exchange, method, path);
                return;
            }
            if (path.equals("/api/settings")) {
                handleSettings(exchange, method);
                return;
            }
            sendError(exchange, 404, "المسار غير موجود: " + path);
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            sendError(exchange, 500, "خطأ في الخادم: " + e.getMessage());
        }
    }

    private void handleProducts(HttpExchange ex, String method, String path) throws IOException {
        if (path.equals("/api/products") && "GET".equals(method)) {
            sendJson(ex, 200, toMaps(store.getProducts()));
            return;
        }
        if (path.equals("/api/products") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Product p = Product.fromMap(body);
            if (p.name == null || p.name.isBlank()) {
                sendError(ex, 400, "اسم الصنف مطلوب");
                return;
            }
            sendJson(ex, 201, store.addProduct(p).toMap());
            return;
        }
        if (path.equals("/api/products/adjust") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            String id = JsonUtil.asString(body, "id", "");
            double delta = JsonUtil.asDouble(body, "delta", 0);
            Product p = store.adjustStock(id, delta);
            if (p == null) {
                sendError(ex, 404, "الصنف غير موجود");
                return;
            }
            sendJson(ex, 200, p.toMap());
            return;
        }
        String id = extractId(path, "/api/products/");
        if (id != null && "PUT".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Product updated = Product.fromMap(body);
            Product saved = store.updateProduct(id, updated);
            if (saved == null) {
                sendError(ex, 404, "الصنف غير موجود");
                return;
            }
            sendJson(ex, 200, saved.toMap());
            return;
        }
        if (id != null && "DELETE".equals(method)) {
            if (!store.deleteProduct(id)) {
                sendError(ex, 404, "الصنف غير موجود");
                return;
            }
            sendJson(ex, 200, Map.of("deleted", true));
            return;
        }
        sendError(ex, 405, "الطريقة غير مدعومة");
    }

    private void handleInvoices(HttpExchange ex, String method, String path) throws IOException {
        if (path.equals("/api/invoices") && "GET".equals(method)) {
            sendJson(ex, 200, toInvoiceMaps(store.getInvoices()));
            return;
        }
        if (path.equals("/api/invoices") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Invoice req = Invoice.fromMap(body);
            Invoice created = store.createInvoice(req);
            sendJson(ex, 201, created.toMap());
            return;
        }
        if (path.equals("/api/invoices/pay") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            String id = JsonUtil.asString(body, "id", "");
            double amount = JsonUtil.asDouble(body, "amount", 0);
            Invoice updated = store.recordInvoicePayment(id, amount);
            if (updated == null) {
                sendError(ex, 400, "تعذر تسجيل الدفعة — تحقق من رقم الفاتورة والمبلغ");
                return;
            }
            sendJson(ex, 200, updated.toMap());
            return;
        }
        if (path.startsWith("/api/invoices/") && path.endsWith("/void") && "POST".equals(method)) {
            String id = path.substring("/api/invoices/".length(), path.length() - "/void".length());
            Invoice voided = store.voidInvoice(id);
            if (voided == null) {
                sendError(ex, 404, "الفاتورة غير موجودة");
                return;
            }
            sendJson(ex, 200, voided.toMap());
            return;
        }
        sendError(ex, 405, "الطريقة غير مدعومة");
    }

    private void handleCustomers(HttpExchange ex, String method, String path) throws IOException {
        if (path.equals("/api/customers") && "GET".equals(method)) {
            sendJson(ex, 200, toCustomerMaps(store.getCustomers()));
            return;
        }
        if (path.equals("/api/customers") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Customer c = Customer.fromMap(body);
            if (c.name == null || c.name.isBlank()) {
                sendError(ex, 400, "اسم العميل مطلوب");
                return;
            }
            sendJson(ex, 201, store.addCustomer(c).toMap());
            return;
        }
        if (path.equals("/api/customers/pay") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            String id = JsonUtil.asString(body, "id", "");
            double amount = JsonUtil.asDouble(body, "amount", 0);
            Customer c = store.recordCustomerPayment(id, amount);
            if (c == null) {
                sendError(ex, 400, "تعذر تسديد الدفعة");
                return;
            }
            sendJson(ex, 200, c.toMap());
            return;
        }
        String id = extractId(path, "/api/customers/");
        if (id != null && "PUT".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Customer saved = store.updateCustomer(id, Customer.fromMap(body));
            if (saved == null) {
                sendError(ex, 404, "العميل غير موجود");
                return;
            }
            sendJson(ex, 200, saved.toMap());
            return;
        }
        if (id != null && "DELETE".equals(method)) {
            if (!store.deleteCustomer(id)) {
                sendError(ex, 404, "العميل غير موجود");
                return;
            }
            sendJson(ex, 200, Map.of("deleted", true));
            return;
        }
        sendError(ex, 405, "الطريقة غير مدعومة");
    }

    private void handleSuppliers(HttpExchange ex, String method, String path) throws IOException {
        if (path.equals("/api/suppliers") && "GET".equals(method)) {
            sendJson(ex, 200, toSupplierMaps(store.getSuppliers()));
            return;
        }
        if (path.equals("/api/suppliers") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Supplier s = Supplier.fromMap(body);
            if (s.name == null || s.name.isBlank()) {
                sendError(ex, 400, "اسم المورد مطلوب");
                return;
            }
            sendJson(ex, 201, store.addSupplier(s).toMap());
            return;
        }
        String id = extractId(path, "/api/suppliers/");
        if (id != null && "PUT".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            Supplier saved = store.updateSupplier(id, Supplier.fromMap(body));
            if (saved == null) {
                sendError(ex, 404, "المورد غير موجود");
                return;
            }
            sendJson(ex, 200, saved.toMap());
            return;
        }
        if (id != null && "DELETE".equals(method)) {
            if (!store.deleteSupplier(id)) {
                sendError(ex, 404, "المورد غير موجود");
                return;
            }
            sendJson(ex, 200, Map.of("deleted", true));
            return;
        }
        sendError(ex, 405, "الطريقة غير مدعومة");
    }

    private void handlePurchases(HttpExchange ex, String method, String path) throws IOException {
        if (path.equals("/api/purchases") && "GET".equals(method)) {
            sendJson(ex, 200, toPurchaseMaps(store.getPurchases()));
            return;
        }
        if (path.equals("/api/purchases") && "POST".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            PurchaseOrder po = store.createPurchase(PurchaseOrder.fromMap(body));
            sendJson(ex, 201, po.toMap());
            return;
        }
        sendError(ex, 405, "الطريقة غير مدعومة");
    }

    private void handleSettings(HttpExchange ex, String method) throws IOException {
        if ("GET".equals(method)) {
            sendJson(ex, 200, store.getSettings().toMap());
            return;
        }
        if ("PUT".equals(method)) {
            Map<String, Object> body = readJsonBody(ex);
            ShopSettings saved = store.updateSettings(ShopSettings.fromMap(body));
            sendJson(ex, 200, saved.toMap());
            return;
        }
        sendError(ex, 405, "الطريقة غير مدعومة");
    }

    private static String extractId(String path, String prefix) {
        if (path.startsWith(prefix) && path.length() > prefix.length()) {
            String rest = path.substring(prefix.length());
            if (!rest.contains("/")) return rest;
        }
        return null;
    }

    private static Map<String, Object> readJsonBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtil.parseObject(raw);
        }
    }

    private static void sendJson(HttpExchange ex, int status, Object payload) throws IOException {
        byte[] bytes = JsonUtil.toJson(payload).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendError(HttpExchange ex, int status, String message) throws IOException {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        sendJson(ex, status, err);
    }

    private static List<Map<String, Object>> toMaps(List<Product> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Product p : list) out.add(p.toMap());
        return out;
    }

    private static List<Map<String, Object>> toCustomerMaps(List<Customer> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Customer c : list) out.add(c.toMap());
        return out;
    }

    private static List<Map<String, Object>> toSupplierMaps(List<Supplier> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Supplier s : list) out.add(s.toMap());
        return out;
    }

    private static List<Map<String, Object>> toInvoiceMaps(List<Invoice> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Invoice inv : list) out.add(inv.toMap());
        return out;
    }

    private static List<Map<String, Object>> toPurchaseMaps(List<PurchaseOrder> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (PurchaseOrder po : list) out.add(po.toMap());
        return out;
    }
}
