package com.shopmanager.store;

import com.shopmanager.model.*;
import com.shopmanager.util.JsonUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Thread-safe persistent JSON datastore for the building materials, sanitary, and electrical shop.
 */
public final class DataStore {
    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path dataFile;
    private final List<Product> products = new ArrayList<>();
    private final List<Customer> customers = new ArrayList<>();
    private final List<Supplier> suppliers = new ArrayList<>();
    private final List<Invoice> invoices = new ArrayList<>();
    private final List<PurchaseOrder> purchases = new ArrayList<>();
    private ShopSettings settings = new ShopSettings();
    private int invoiceSeq = 1001;
    private int poSeq = 5001;

    public DataStore(Path dataFile) {
        this.dataFile = dataFile;
        loadOrSeed();
    }

    private synchronized void loadOrSeed() {
        try {
            if (Files.exists(dataFile)) {
                String content = Files.readString(dataFile, StandardCharsets.UTF_8);
                Map<String, Object> root = JsonUtil.parseObject(content);
                products.clear();
                customers.clear();
                suppliers.clear();
                invoices.clear();
                purchases.clear();

                for (Object o : JsonUtil.asList(root, "products")) {
                    products.add(Product.fromMap(JsonUtil.asMap(o)));
                }
                for (Object o : JsonUtil.asList(root, "customers")) {
                    customers.add(Customer.fromMap(JsonUtil.asMap(o)));
                }
                for (Object o : JsonUtil.asList(root, "suppliers")) {
                    suppliers.add(Supplier.fromMap(JsonUtil.asMap(o)));
                }
                for (Object o : JsonUtil.asList(root, "invoices")) {
                    invoices.add(Invoice.fromMap(JsonUtil.asMap(o)));
                }
                for (Object o : JsonUtil.asList(root, "purchases")) {
                    purchases.add(PurchaseOrder.fromMap(JsonUtil.asMap(o)));
                }
                if (root.containsKey("settings")) {
                    settings = ShopSettings.fromMap(JsonUtil.asMap(root.get("settings")));
                }
                invoiceSeq = JsonUtil.asInt(root, "invoiceSeq", 1001);
                poSeq = JsonUtil.asInt(root, "poSeq", 5001);
                return;
            }
        } catch (Exception e) {
            System.err.println("Warning: could not load existing store, seeding defaults: " + e.getMessage());
        }
        seedInitialData();
        save();
    }

    private void seedInitialData() {
        products.clear();
        customers.clear();
        suppliers.clear();
        invoices.clear();
        purchases.clear();

        // Suppliers
        suppliers.add(new Supplier("sup-1", "شركة عُمان للأسمنت ومواد البناء", "+968 2450 1100", "BUILDING", "رسيل الصناعية", 0, "توريد الأسمنت والحديد والطابوق"));
        suppliers.add(new Supplier("sup-2", "مؤسسة الخليج للأدوات الصحية", "+968 2478 3320", "SANITARY", "المعبيلة الصناعية", 0, "خلاطات، أنابيب PVC، سخانات، سيراميك"));
        suppliers.add(new Supplier("sup-3", "شركة كابلات عُمان والأنظمة الكهربائية", "+968 2444 9900", "ELECTRICAL", "صحار الصناعية", 0, "كابلات، قواطع شنايدر، إنارة LED"));

        // Products — مواد البناء (BUILDING)
        products.add(new Product("prd-101", "BLD-001", "أسمنت بورتلاندي عادي 50 كجم", "BUILDING", "كيس", 1.150, 1.450, 180, 40, "شركة عُمان للأسمنت ومواد البناء", "ساحة A1", "أسمنت عُمان المقاوم للرطوبة"));
        products.add(new Product("prd-102", "BLD-002", "حديد تسليح 12 ملم (طول 12 متر)", "BUILDING", "سيخ", 2.400, 2.950, 95, 30, "شركة عُمان للأسمنت ومواد البناء", "ساحة A2", "مطابق للمواصفات الخليجية"));
        products.add(new Product("prd-103", "BLD-003", "طابوق أسمنتي مجوف 20 سم", "BUILDING", "حبة", 0.165, 0.220, 620, 150, "شركة عُمان للأسمنت ومواد البناء", "ساحة B1", "ضغط عالي للأساسات والجدران"));
        products.add(new Product("prd-104", "BLD-004", "دهان جوتن فينوماستيك أبيض 18 لتر", "BUILDING", "دلو", 17.500, 22.000, 14, 10, "شركة عُمان للأسمنت ومواد البناء", "رف C1", "قابل للغسل ومقاوم للبقع"));
        products.add(new Product("prd-105", "BLD-005", "لاصق بلاط سيراميك مقاوم للماء 20 كجم", "BUILDING", "كيس", 2.100, 2.800, 8, 15, "شركة عُمان للأسمنت ومواد البناء", "رف C2", "مخزون منخفض — يحتاج طلب توريد"));
        products.add(new Product("prd-106", "BLD-006", "عازل مائي بيتومين للأسطح 20 لتر", "BUILDING", "دلو", 11.200, 14.500, 22, 8, "شركة عُمان للأسمنت ومواد البناء", "رف C3", "عزل حراري ومائي للأسطح"));

        // Products — الأدوات الصحية (SANITARY)
        products.add(new Product("prd-201", "SAN-001", "أنبوب PVC ضغط عالي 4 بوصة (6 متر)", "SANITARY", "ماسورة", 3.600, 4.750, 54, 15, "مؤسسة الخليج للأدوات الصحية", "قسم S1", "للصرف الصحي الخارجي"));
        products.add(new Product("prd-202", "SAN-002", "أنبوب PPR حراري أخضر 1 بوصة (4 متر)", "SANITARY", "ماسورة", 1.350, 1.900, 82, 20, "مؤسسة الخليج للأدوات الصحية", "قسم S1", "لتمديدات المياه الساخنة والباردة"));
        products.add(new Product("prd-203", "SAN-003", "خلاط مغسلة كروم إيطالي", "SANITARY", "قطعة", 13.500, 18.500, 19, 6, "مؤسسة الخليج للأدوات الصحية", "معرض S2", "ضمان 5 سنوات ضد الصدأ"));
        products.add(new Product("prd-204", "SAN-004", "سخان مياه كهربائي أريستون 50 لتر", "SANITARY", "جهاز", 36.000, 46.500, 4, 6, "مؤسسة الخليج للأدوات الصحية", "مخزن S3", "عمودي مع صمام أمان"));
        products.add(new Product("prd-205", "SAN-005", "طقم كرسي إفرنجي سيراميك قطعة واحدة", "SANITARY", "طقم", 34.000, 44.000, 11, 4, "مؤسسة الخليج للأدوات الصحية", "معرض S4", "غطاء هيدروليك بطيء الإغلاق"));
        products.add(new Product("prd-206", "SAN-006", "شطاف حمام ستانلس ستيل 304 مع هوز", "SANITARY", "طقم", 2.400, 3.800, 45, 12, "مؤسسة الخليج للأدوات الصحية", "رف S5", "مقاوم للضغط العالي"));

        // Products — الأدوات الكهربائية (ELECTRICAL)
        products.add(new Product("prd-301", "ELC-001", "كابل كهربائي نحاسي 4 ملم (لفة 90 متر)", "ELECTRICAL", "لفة", 18.500, 23.500, 26, 8, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E1", "معتمد من هيئة الكهرباء — عزل PVC"));
        products.add(new Product("prd-302", "ELC-002", "كابل كهربائي نحاسي 2.5 ملم (لفة 90 متر)", "ELECTRICAL", "لفة", 11.800, 15.200, 34, 10, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E1", "للإنارة والمقابس المنزلية"));
        products.add(new Product("prd-303", "ELC-003", "قاطع كهربائي فرعي شنايدر 32 أمبير", "ELECTRICAL", "قطعة", 2.200, 3.400, 38, 12, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E2", "حماية فائقة من الالتماس"));
        products.add(new Product("prd-304", "ELC-004", "لوحة توزيع كهربائية 12 خط معدنية", "ELECTRICAL", "قطعة", 21.000, 28.500, 3, 5, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E2", "مخزون منخفض — تشمل القاطع الرئيسي"));
        products.add(new Product("prd-305", "ELC-005", "سبوت لايت LED سقف 18 واط إضاءة نهارية", "ELECTRICAL", "قطعة", 1.100, 1.850, 110, 25, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E3", "موفر للطاقة — عمر 30,000 ساعة"));
        products.add(new Product("prd-306", "ELC-006", "مقبس كهربائي ثلاثي 13 أمبير مع USB", "ELECTRICAL", "قطعة", 1.950, 3.100, 48, 15, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E4", "إطار أبيض مطفي مقاوم للحريق"));

        // Customers & Contractors
        customers.add(new Customer("cus-1", "مقاولات النهضة الحديثة", "+968 9511 4402", "CONTRACTOR", "عبري — الحي التجاري", 62.475, 248.325, "مقاول مشاريع سكنية — سداد شهري"));
        customers.add(new Customer("cus-2", "سالم بن حمد المعمري", "+968 9933 2180", "INDIVIDUAL", "المرتفعة", 0, 84.525, "عميل دائم"));
        customers.add(new Customer("cus-3", "شركة الإعمار للمشاريع الهندسية", "+968 9122 8890", "COMPANY", "صحار", 45.000, 310.000, "توريد دوري للكهرباء والسباكة"));

        // Sample Invoices
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();

        Invoice inv1 = new Invoice();
        inv1.id = "inv-1001";
        inv1.invoiceNumber = "INV-1001";
        inv1.createdAt = today + " 09:15:00";
        inv1.customerId = "cus-2";
        inv1.customerName = "سالم بن حمد المعمري";
        inv1.customerPhone = "+968 9933 2180";
        inv1.items.add(new InvoiceItem("prd-101", "BLD-001", "أسمنت بورتلاندي عادي 50 كجم", "BUILDING", "كيس", 20, 1.450, 1.150));
        inv1.items.add(new InvoiceItem("prd-203", "SAN-003", "خلاط مغسلة كروم إيطالي", "SANITARY", "قطعة", 2, 18.500, 13.500));
        inv1.items.add(new InvoiceItem("prd-305", "ELC-005", "سبوت لايت LED سقف 18 واط إضاءة نهارية", "ELECTRICAL", "قطعة", 8, 1.850, 1.100));
        inv1.subtotal = 80.800;
        inv1.discount = 0.300;
        inv1.taxRate = 5.0;
        inv1.taxAmount = 4.025;
        inv1.total = 84.525;
        inv1.paidAmount = 84.525;
        inv1.remainingAmount = 0;
        inv1.paymentMethod = "CARD";
        inv1.status = "PAID";
        inv1.notes = "تسليم فوري من المعرض";
        invoices.add(inv1);

        Invoice inv2 = new Invoice();
        inv2.id = "inv-1002";
        inv2.invoiceNumber = "INV-1002";
        inv2.createdAt = today + " 11:40:00";
        inv2.customerId = "cus-1";
        inv2.customerName = "مقاولات النهضة الحديثة";
        inv2.customerPhone = "+968 9511 4402";
        inv2.items.add(new InvoiceItem("prd-102", "BLD-002", "حديد تسليح 12 ملم (طول 12 متر)", "BUILDING", "سيخ", 25, 2.950, 2.400));
        inv2.items.add(new InvoiceItem("prd-301", "ELC-001", "كابل كهربائي نحاسي 4 ملم (لفة 90 متر)", "ELECTRICAL", "لفة", 2, 23.500, 18.500));
        inv2.items.add(new InvoiceItem("prd-201", "SAN-001", "أنبوب PVC ضغط عالي 4 بوصة (6 متر)", "SANITARY", "ماسورة", 6, 4.750, 3.600));
        inv2.subtotal = 149.250;
        inv2.discount = 4.250;
        inv2.taxRate = 5.0;
        inv2.taxAmount = 7.250;
        inv2.total = 152.250;
        inv2.paidAmount = 89.775;
        inv2.remainingAmount = 62.475;
        inv2.paymentMethod = "CREDIT";
        inv2.status = "PARTIAL";
        inv2.notes = "مشروع فيلا المرتفعة — المتبقي يسدد نهاية الشهر";
        invoices.add(inv2);

        Invoice inv3 = new Invoice();
        inv3.id = "inv-1003";
        inv3.invoiceNumber = "INV-1003";
        inv3.createdAt = yesterday + " 16:20:00";
        inv3.customerId = "";
        inv3.customerName = "عميل نقدي";
        inv3.customerPhone = "";
        inv3.items.add(new InvoiceItem("prd-204", "SAN-004", "سخان مياه كهربائي أريستون 50 لتر", "SANITARY", "جهاز", 1, 46.500, 36.000));
        inv3.items.add(new InvoiceItem("prd-303", "ELC-003", "قاطع كهربائي فرعي شنايدر 32 أمبير", "ELECTRICAL", "قطعة", 3, 3.400, 2.200));
        inv3.subtotal = 56.700;
        inv3.discount = 0;
        inv3.taxRate = 5.0;
        inv3.taxAmount = 2.835;
        inv3.total = 59.535;
        inv3.paidAmount = 59.535;
        inv3.remainingAmount = 0;
        inv3.paymentMethod = "CASH";
        inv3.status = "PAID";
        inv3.notes = "";
        invoices.add(inv3);

        invoiceSeq = 1004;
        poSeq = 5002;

        PurchaseOrder po = new PurchaseOrder();
        po.id = "po-5001";
        po.poNumber = "PO-5001";
        po.createdAt = yesterday + " 10:00:00";
        po.supplierId = "sup-1";
        po.supplierName = "شركة عُمان للأسمنت ومواد البناء";
        po.items.add(new InvoiceItem("prd-101", "BLD-001", "أسمنت بورتلاندي عادي 50 كجم", "BUILDING", "كيس", 100, 1.150, 1.150));
        po.total = 115.000;
        po.status = "RECEIVED";
        po.notes = "توريد أسبوعي للمخزن";
        purchases.add(po);
    }

    public synchronized void save() {
        try {
            if (dataFile.getParent() != null) {
                Files.createDirectories(dataFile.getParent());
            }
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("invoiceSeq", invoiceSeq);
            root.put("poSeq", poSeq);
            root.put("settings", settings.toMap());

            List<Map<String, Object>> prds = new ArrayList<>();
            for (Product p : products) prds.add(p.toMap());
            root.put("products", prds);

            List<Map<String, Object>> custs = new ArrayList<>();
            for (Customer c : customers) custs.add(c.toMap());
            root.put("customers", custs);

            List<Map<String, Object>> sups = new ArrayList<>();
            for (Supplier s : suppliers) sups.add(s.toMap());
            root.put("suppliers", sups);

            List<Map<String, Object>> invs = new ArrayList<>();
            for (Invoice inv : invoices) invs.add(inv.toMap());
            root.put("invoices", invs);

            List<Map<String, Object>> pos = new ArrayList<>();
            for (PurchaseOrder po : purchases) pos.add(po.toMap());
            root.put("purchases", pos);

            Path tmp = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
            Files.writeString(tmp, JsonUtil.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new RuntimeException("Failed to save store: " + e.getMessage(), e);
        }
    }

    public static String nowString() {
        return LocalDateTime.now().format(ISO_FMT);
    }

    // --- Products ---

    public synchronized List<Product> getProducts() {
        return new ArrayList<>(products);
    }

    public synchronized Product findProduct(String id) {
        for (Product p : products) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public synchronized Product addProduct(Product p) {
        if (p.id == null || p.id.isBlank()) {
            p.id = "prd-" + UUID.randomUUID().toString().substring(0, 8);
        }
        if (p.sku == null || p.sku.isBlank()) {
            String prefix = switch (p.category) {
                case "SANITARY" -> "SAN";
                case "ELECTRICAL" -> "ELC";
                default -> "BLD";
            };
            p.sku = prefix + "-" + String.format("%03d", products.size() + 1);
        }
        products.add(0, p);
        save();
        return p;
    }

    public synchronized Product updateProduct(String id, Product updated) {
        Product existing = findProduct(id);
        if (existing == null) return null;
        existing.sku = updated.sku;
        existing.name = updated.name;
        existing.category = updated.category;
        existing.unit = updated.unit;
        existing.costPrice = updated.costPrice;
        existing.sellPrice = updated.sellPrice;
        existing.quantity = updated.quantity;
        existing.minStock = updated.minStock;
        existing.supplier = updated.supplier;
        existing.location = updated.location;
        existing.notes = updated.notes;
        save();
        return existing;
    }

    public synchronized Product adjustStock(String id, double delta) {
        Product existing = findProduct(id);
        if (existing == null) return null;
        existing.quantity = Math.max(0, JsonUtil.round3(existing.quantity + delta));
        save();
        return existing;
    }

    public synchronized boolean deleteProduct(String id) {
        boolean removed = products.removeIf(p -> p.id.equals(id));
        if (removed) save();
        return removed;
    }

    // --- Customers ---

    public synchronized List<Customer> getCustomers() {
        return new ArrayList<>(customers);
    }

    public synchronized Customer findCustomer(String id) {
        if (id == null || id.isBlank()) return null;
        for (Customer c : customers) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    public synchronized Customer addCustomer(Customer c) {
        if (c.id == null || c.id.isBlank()) {
            c.id = "cus-" + UUID.randomUUID().toString().substring(0, 8);
        }
        customers.add(0, c);
        save();
        return c;
    }

    public synchronized Customer updateCustomer(String id, Customer updated) {
        Customer existing = findCustomer(id);
        if (existing == null) return null;
        existing.name = updated.name;
        existing.phone = updated.phone;
        existing.type = updated.type;
        existing.address = updated.address;
        existing.notes = updated.notes;
        save();
        return existing;
    }

    public synchronized Customer recordCustomerPayment(String id, double amount) {
        Customer existing = findCustomer(id);
        if (existing == null || amount <= 0) return null;
        existing.balance = Math.max(0, JsonUtil.round3(existing.balance - amount));
        // Also apply payment chronologically to open invoices of this customer
        double remainingToApply = amount;
        List<Invoice> customerInvs = new ArrayList<>();
        for (Invoice inv : invoices) {
            if (id.equals(inv.customerId) && !"VOIDED".equals(inv.status) && inv.remainingAmount > 0.0005) {
                customerInvs.add(inv);
            }
        }
        Collections.reverse(customerInvs);
        for (Invoice inv : customerInvs) {
            if (remainingToApply <= 0.0005) break;
            double apply = Math.min(inv.remainingAmount, remainingToApply);
            inv.paidAmount = JsonUtil.round3(inv.paidAmount + apply);
            inv.remainingAmount = Math.max(0, JsonUtil.round3(inv.total - inv.paidAmount));
            inv.status = inv.remainingAmount <= 0.0005 ? "PAID" : "PARTIAL";
            remainingToApply = JsonUtil.round3(remainingToApply - apply);
        }
        save();
        return existing;
    }

    public synchronized boolean deleteCustomer(String id) {
        boolean removed = customers.removeIf(c -> c.id.equals(id));
        if (removed) save();
        return removed;
    }

    // --- Suppliers ---

    public synchronized List<Supplier> getSuppliers() {
        return new ArrayList<>(suppliers);
    }

    public synchronized Supplier findSupplier(String id) {
        if (id == null || id.isBlank()) return null;
        for (Supplier s : suppliers) {
            if (s.id.equals(id)) return s;
        }
        return null;
    }

    public synchronized Supplier addSupplier(Supplier s) {
        if (s.id == null || s.id.isBlank()) {
            s.id = "sup-" + UUID.randomUUID().toString().substring(0, 8);
        }
        suppliers.add(0, s);
        save();
        return s;
    }

    public synchronized Supplier updateSupplier(String id, Supplier updated) {
        Supplier existing = findSupplier(id);
        if (existing == null) return null;
        existing.name = updated.name;
        existing.phone = updated.phone;
        existing.specialty = updated.specialty;
        existing.address = updated.address;
        existing.balance = updated.balance;
        existing.notes = updated.notes;
        save();
        return existing;
    }

    public synchronized boolean deleteSupplier(String id) {
        boolean removed = suppliers.removeIf(s -> s.id.equals(id));
        if (removed) save();
        return removed;
    }

    // --- Invoices ---

    public synchronized List<Invoice> getInvoices() {
        return new ArrayList<>(invoices);
    }

    public synchronized Invoice findInvoice(String id) {
        for (Invoice inv : invoices) {
            if (inv.id.equals(id)) return inv;
        }
        return null;
    }

    public synchronized Invoice createInvoice(Invoice req) {
        if (req.items == null || req.items.isEmpty()) {
            throw new IllegalArgumentException("الفاتورة يجب أن تحتوي على صنف واحد على الأقل");
        }

        // Validate stock and hydrate item details from inventory
        double subtotal = 0;
        List<InvoiceItem> hydrated = new ArrayList<>();
        for (InvoiceItem item : req.items) {
            if (item.quantity <= 0) {
                throw new IllegalArgumentException("الكمية يجب أن تكون أكبر من صفر");
            }
            Product p = findProduct(item.productId);
            if (p == null) {
                throw new IllegalArgumentException("الصنف غير موجود: " + item.productName);
            }
            if (p.quantity + 0.0001 < item.quantity) {
                throw new IllegalArgumentException("الكمية المطلوبة غير متوفرة في المخزون للصنف: " + p.name + " (المتوفر: " + p.quantity + ")");
            }
            double unitPrice = item.unitPrice > 0 ? item.unitPrice : p.sellPrice;
            InvoiceItem hi = new InvoiceItem(p.id, p.sku, p.name, p.category, p.unit, item.quantity, unitPrice, p.costPrice);
            hydrated.add(hi);
            subtotal += hi.lineTotal;
        }

        // Deduct stock
        for (InvoiceItem hi : hydrated) {
            Product p = findProduct(hi.productId);
            if (p != null) {
                p.quantity = Math.max(0, JsonUtil.round3(p.quantity - hi.quantity));
            }
        }

        Invoice inv = new Invoice();
        int seq = invoiceSeq++;
        inv.id = "inv-" + seq;
        inv.invoiceNumber = "INV-" + seq;
        inv.createdAt = nowString();
        inv.items = hydrated;
        inv.subtotal = JsonUtil.round3(subtotal);
        inv.discount = Math.max(0, Math.min(inv.subtotal, JsonUtil.round3(req.discount)));
        inv.taxRate = req.taxRate >= 0 ? req.taxRate : settings.vatRate;
        double taxable = Math.max(0, inv.subtotal - inv.discount);
        inv.taxAmount = JsonUtil.round3(taxable * (inv.taxRate / 100.0));
        inv.total = JsonUtil.round3(taxable + inv.taxAmount);
        inv.paymentMethod = (req.paymentMethod == null || req.paymentMethod.isBlank()) ? "CASH" : req.paymentMethod;
        inv.notes = req.notes == null ? "" : req.notes;

        if ("CREDIT".equals(inv.paymentMethod)) {
            inv.paidAmount = Math.max(0, Math.min(inv.total, JsonUtil.round3(req.paidAmount)));
        } else {
            inv.paidAmount = req.paidAmount >= 0 && req.paidAmount < inv.total
                ? JsonUtil.round3(req.paidAmount)
                : inv.total;
        }
        inv.remainingAmount = Math.max(0, JsonUtil.round3(inv.total - inv.paidAmount));
        if (inv.remainingAmount <= 0.0005) {
            inv.paidAmount = inv.total;
            inv.remainingAmount = 0;
            inv.status = "PAID";
        } else if (inv.paidAmount > 0.0005) {
            inv.status = "PARTIAL";
        } else {
            inv.status = "CREDIT";
        }

        Customer c = findCustomer(req.customerId);
        if (c != null) {
            inv.customerId = c.id;
            inv.customerName = c.name;
            inv.customerPhone = c.phone;
            c.totalPurchases = JsonUtil.round3(c.totalPurchases + inv.total);
            if (inv.remainingAmount > 0) {
                c.balance = JsonUtil.round3(c.balance + inv.remainingAmount);
            }
        } else {
            inv.customerId = "";
            inv.customerName = (req.customerName == null || req.customerName.isBlank()) ? "عميل نقدي" : req.customerName;
            inv.customerPhone = req.customerPhone == null ? "" : req.customerPhone;
        }

        invoices.add(0, inv);
        save();
        return inv;
    }

    public synchronized Invoice recordInvoicePayment(String id, double amount) {
        Invoice inv = findInvoice(id);
        if (inv == null || "VOIDED".equals(inv.status) || amount <= 0) return null;
        double applied = Math.min(inv.remainingAmount, JsonUtil.round3(amount));
        inv.paidAmount = JsonUtil.round3(inv.paidAmount + applied);
        inv.remainingAmount = Math.max(0, JsonUtil.round3(inv.total - inv.paidAmount));
        inv.status = inv.remainingAmount <= 0.0005 ? "PAID" : "PARTIAL";

        Customer c = findCustomer(inv.customerId);
        if (c != null) {
            c.balance = Math.max(0, JsonUtil.round3(c.balance - applied));
        }
        save();
        return inv;
    }

    public synchronized Invoice voidInvoice(String id) {
        Invoice inv = findInvoice(id);
        if (inv == null || "VOIDED".equals(inv.status)) return inv;

        // Restore stock
        for (InvoiceItem it : inv.items) {
            Product p = findProduct(it.productId);
            if (p != null) {
                p.quantity = JsonUtil.round3(p.quantity + it.quantity);
            }
        }
        // Adjust customer balance & total purchases
        Customer c = findCustomer(inv.customerId);
        if (c != null) {
            c.balance = Math.max(0, JsonUtil.round3(c.balance - inv.remainingAmount));
            c.totalPurchases = Math.max(0, JsonUtil.round3(c.totalPurchases - inv.total));
        }
        inv.remainingAmount = 0;
        inv.status = "VOIDED";
        save();
        return inv;
    }

    // --- Purchases (Restock) ---

    public synchronized List<PurchaseOrder> getPurchases() {
        return new ArrayList<>(purchases);
    }

    public synchronized PurchaseOrder createPurchase(PurchaseOrder req) {
        if (req.items == null || req.items.isEmpty()) {
            throw new IllegalArgumentException("أمر الشراء يجب أن يحتوي على صنف واحد على الأقل");
        }
        PurchaseOrder po = new PurchaseOrder();
        int seq = poSeq++;
        po.id = "po-" + seq;
        po.poNumber = "PO-" + seq;
        po.createdAt = nowString();
        po.status = "RECEIVED";
        po.notes = req.notes == null ? "" : req.notes;

        Supplier sup = findSupplier(req.supplierId);
        if (sup != null) {
            po.supplierId = sup.id;
            po.supplierName = sup.name;
        } else {
            po.supplierId = "";
            po.supplierName = (req.supplierName == null || req.supplierName.isBlank()) ? "مورد عام" : req.supplierName;
        }

        double total = 0;
        for (InvoiceItem item : req.items) {
            if (item.quantity <= 0) continue;
            Product p = findProduct(item.productId);
            if (p == null) continue;
            double unitCost = item.unitPrice > 0 ? item.unitPrice : p.costPrice;
            p.quantity = JsonUtil.round3(p.quantity + item.quantity);
            p.costPrice = JsonUtil.round3(unitCost);
            InvoiceItem hi = new InvoiceItem(p.id, p.sku, p.name, p.category, p.unit, item.quantity, unitCost, unitCost);
            po.items.add(hi);
            total += hi.lineTotal;
        }
        po.total = JsonUtil.round3(total);
        purchases.add(0, po);
        save();
        return po;
    }

    // --- Settings ---

    public synchronized ShopSettings getSettings() {
        return settings;
    }

    public synchronized ShopSettings updateSettings(ShopSettings updated) {
        this.settings = updated;
        save();
        return this.settings;
    }

    // --- Analytics & Reports ---

    public synchronized Map<String, Object> buildDashboardAndReports() {
        String todayPrefix = LocalDate.now().toString();
        double todaySales = 0;
        int todayInvoicesCount = 0;
        double totalRevenue = 0;
        double totalCost = 0;
        double totalReceivables = 0;

        Map<String, Double> revenueByCategory = new LinkedHashMap<>();
        revenueByCategory.put("BUILDING", 0.0);
        revenueByCategory.put("SANITARY", 0.0);
        revenueByCategory.put("ELECTRICAL", 0.0);

        Map<String, Double> profitByCategory = new LinkedHashMap<>();
        profitByCategory.put("BUILDING", 0.0);
        profitByCategory.put("SANITARY", 0.0);
        profitByCategory.put("ELECTRICAL", 0.0);

        Map<String, Double> paymentTotals = new LinkedHashMap<>();
        paymentTotals.put("CASH", 0.0);
        paymentTotals.put("CARD", 0.0);
        paymentTotals.put("TRANSFER", 0.0);
        paymentTotals.put("CREDIT", 0.0);

        Map<String, double[]> productSales = new HashMap<>(); // [qty, revenue]
        Map<String, String> productNames = new HashMap<>();
        Map<String, String> productCats = new HashMap<>();

        for (Invoice inv : invoices) {
            if ("VOIDED".equals(inv.status)) continue;
            totalRevenue += inv.total;
            totalReceivables += inv.remainingAmount;
            if (inv.createdAt != null && inv.createdAt.startsWith(todayPrefix)) {
                todaySales += inv.total;
                todayInvoicesCount++;
            }
            String pm = inv.paymentMethod != null ? inv.paymentMethod : "CASH";
            paymentTotals.put(pm, JsonUtil.round3(paymentTotals.getOrDefault(pm, 0.0) + inv.total));

            for (InvoiceItem it : inv.items) {
                String cat = it.category != null ? it.category : "BUILDING";
                double itemCost = it.costPrice * it.quantity;
                totalCost += itemCost;
                revenueByCategory.put(cat, JsonUtil.round3(revenueByCategory.getOrDefault(cat, 0.0) + it.lineTotal));
                profitByCategory.put(cat, JsonUtil.round3(profitByCategory.getOrDefault(cat, 0.0) + (it.lineTotal - itemCost)));

                double[] stats = productSales.computeIfAbsent(it.productId, k -> new double[2]);
                stats[0] += it.quantity;
                stats[1] += it.lineTotal;
                productNames.put(it.productId, it.productName);
                productCats.put(it.productId, cat);
            }
        }

        List<Map<String, Object>> lowStock = new ArrayList<>();
        double inventoryCostValue = 0;
        double inventoryRetailValue = 0;
        Map<String, Integer> countByCategory = new LinkedHashMap<>();
        countByCategory.put("BUILDING", 0);
        countByCategory.put("SANITARY", 0);
        countByCategory.put("ELECTRICAL", 0);

        for (Product p : products) {
            inventoryCostValue += p.costPrice * p.quantity;
            inventoryRetailValue += p.sellPrice * p.quantity;
            countByCategory.put(p.category, countByCategory.getOrDefault(p.category, 0) + 1);
            if (p.quantity <= p.minStock) {
                lowStock.add(p.toMap());
            }
        }

        // Top selling products
        List<Map<String, Object>> topProducts = new ArrayList<>();
        productSales.entrySet().stream()
            .sorted((a, b) -> Double.compare(b.getValue()[1], a.getValue()[1]))
            .limit(6)
            .forEach(e -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("productId", e.getKey());
                m.put("productName", productNames.getOrDefault(e.getKey(), ""));
                m.put("category", productCats.getOrDefault(e.getKey(), "BUILDING"));
                m.put("quantitySold", JsonUtil.round3(e.getValue()[0]));
                m.put("revenue", JsonUtil.round3(e.getValue()[1]));
                topProducts.add(m);
            });

        List<Map<String, Object>> recentInvoices = new ArrayList<>();
        for (int i = 0; i < Math.min(6, invoices.size()); i++) {
            recentInvoices.add(invoices.get(i).toMap());
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("todaySales", JsonUtil.round3(todaySales));
        res.put("todayInvoicesCount", todayInvoicesCount);
        res.put("totalRevenue", JsonUtil.round3(totalRevenue));
        res.put("estimatedProfit", JsonUtil.round3(totalRevenue - totalCost));
        res.put("totalReceivables", JsonUtil.round3(totalReceivables));
        res.put("totalProducts", products.size());
        res.put("lowStockCount", lowStock.size());
        res.put("inventoryCostValue", JsonUtil.round3(inventoryCostValue));
        res.put("inventoryRetailValue", JsonUtil.round3(inventoryRetailValue));
        res.put("revenueByCategory", revenueByCategory);
        res.put("profitByCategory", profitByCategory);
        res.put("countByCategory", countByCategory);
        res.put("paymentTotals", paymentTotals);
        res.put("lowStock", lowStock);
        res.put("topProducts", topProducts);
        res.put("recentInvoices", recentInvoices);
        return res;
    }

    public synchronized String exportInvoicesCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Arabic Excel compatibility
        sb.append("رقم الفاتورة,التاريخ,العميل,الهاتف,طريقة الدفع,الحالة,المجموع الفرعي,الخصم,الضريبة,الإجمالي,المدفوع,المتبقي\n");
        for (Invoice inv : invoices) {
            sb.append(csvCell(inv.invoiceNumber)).append(',')
              .append(csvCell(inv.createdAt)).append(',')
              .append(csvCell(inv.customerName)).append(',')
              .append(csvCell(inv.customerPhone)).append(',')
              .append(csvCell(inv.paymentMethod)).append(',')
              .append(csvCell(inv.status)).append(',')
              .append(JsonUtil.round3(inv.subtotal)).append(',')
              .append(JsonUtil.round3(inv.discount)).append(',')
              .append(JsonUtil.round3(inv.taxAmount)).append(',')
              .append(JsonUtil.round3(inv.total)).append(',')
              .append(JsonUtil.round3(inv.paidAmount)).append(',')
              .append(JsonUtil.round3(inv.remainingAmount)).append('\n');
        }
        return sb.toString();
    }

    private String csvCell(String val) {
        if (val == null) return "\"\"";
        return "\"" + val.replace("\"", "\"\"") + "\"";
    }
}
