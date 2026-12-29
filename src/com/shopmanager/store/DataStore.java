package com.shopmanager.store;

import com.shopmanager.model.*;
import com.shopmanager.util.JsonUtil;
import com.shopmanager.util.SecurityUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Relational SQL (SQLite via JDBC) persistent datastore with ACID transactions,
 * users & RBAC sessions, stock movements ledger, payments ledger, activity logs,
 * and SQL analytical report views.
 */
public final class DataStore {
    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path dbFile;
    private final Path schemaFile;
    private final String jdbcUrl;

    public DataStore(Path dbFile, Path schemaFile) {
        this.dbFile = dbFile.toAbsolutePath().normalize();
        this.schemaFile = schemaFile.toAbsolutePath().normalize();
        this.jdbcUrl = "jdbc:sqlite:" + this.dbFile;
        initializeDatabase();
    }

    private Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");
            st.execute("PRAGMA busy_timeout = 5000;");
        }
        return conn;
    }

    private synchronized void initializeDatabase() {
        try {
            if (dbFile.getParent() != null) {
                Files.createDirectories(dbFile.getParent());
            }
            Class.forName("org.sqlite.JDBC");
            try (Connection conn = openConnection()) {
                try (Statement st = conn.createStatement()) {
                    st.execute("PRAGMA journal_mode = WAL;");
                }
                applySchema(conn);
                ensureColumnMigrations(conn);
                seedIfEmpty(conn);
                ensureDefaultUsers(conn);
            }
        } catch (Exception e) {
            throw new RuntimeException("فشل تهيئة قاعدة بيانات SQL: " + e.getMessage(), e);
        }
    }

    private void applySchema(Connection conn) throws IOException, SQLException {
        String sql = Files.readString(schemaFile, StandardCharsets.UTF_8);
        StringBuilder current = new StringBuilder();
        try (Statement st = conn.createStatement()) {
            for (String line : sql.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("--")) continue;
                current.append(line).append('\n');
                if (trimmed.endsWith(";")) {
                    st.execute(current.toString());
                    current.setLength(0);
                }
            }
            if (!current.toString().isBlank()) {
                st.execute(current.toString());
            }
        }
    }

    private void ensureColumnMigrations(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "invoices", "created_by", "TEXT DEFAULT 'المدير العام'");
        addColumnIfMissing(conn, "purchases", "created_by", "TEXT DEFAULT 'المدير العام'");
    }

    private void addColumnIfMissing(Connection conn, String table, String column, String definition) throws SQLException {
        boolean found = false;
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    found = true;
                    break;
                }
            }
        }
        if (!found) {
            try (Statement st = conn.createStatement()) {
                st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        }
    }

    private void ensureDefaultUsers(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            if (rs.next() && rs.getInt(1) > 0) return;
        }
        String now = nowString();
        insertUserRow(conn, "usr-admin", "admin", "المدير العام", SecurityUtil.hashPassword("admin123"), "ADMIN", "+968 9200 1122", true, now);
        insertUserRow(conn, "usr-cashier", "cashier", "أحمد السالمي (كاشير)", SecurityUtil.hashPassword("cashier123"), "CASHIER", "+968 9211 3344", true, now);
        insertUserRow(conn, "usr-store", "store", "خالد البلوشي (أمين المخزن)", SecurityUtil.hashPassword("store123"), "STOREKEEPER", "+968 9222 5566", true, now);
        insertUserRow(conn, "usr-accountant", "accountant", "سارة الحارثي (محاسب)", SecurityUtil.hashPassword("accountant123"), "ACCOUNTANT", "+968 9233 7788", true, now);
    }

    private void seedIfEmpty(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM shop_settings")) {
            if (rs.next() && rs.getInt(1) > 0) return;
        }

        conn.setAutoCommit(false);
        try {
            ShopSettings def = new ShopSettings();
            try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO shop_settings (id, shop_name, commercial_reg, tax_number, phone, address, currency, vat_rate, invoice_footer) " +
                "VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, def.shopName);
                ps.setString(2, def.commercialReg);
                ps.setString(3, def.taxNumber);
                ps.setString(4, def.phone);
                ps.setString(5, def.address);
                ps.setString(6, def.currency);
                ps.setDouble(7, def.vatRate);
                ps.setString(8, def.invoiceFooter);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement("INSERT INTO sequences (name, next_val) VALUES (?, ?)")) {
                ps.setString(1, "invoice");
                ps.setInt(2, 1004);
                ps.executeUpdate();
                ps.setString(1, "po");
                ps.setInt(2, 5002);
                ps.executeUpdate();
            }

            ensureDefaultUsers(conn);

            List<Supplier> seedSuppliers = List.of(
                new Supplier("sup-1", "شركة عُمان للأسمنت ومواد البناء", "+968 2450 1100", "BUILDING", "رسيل الصناعية", 0, "توريد الأسمنت والحديد والطابوق"),
                new Supplier("sup-2", "مؤسسة الخليج للأدوات الصحية", "+968 2478 3320", "SANITARY", "المعبيلة الصناعية", 0, "خلاطات، أنابيب PVC، سخانات، سيراميك"),
                new Supplier("sup-3", "شركة كابلات عُمان والأنظمة الكهربائية", "+968 2444 9900", "ELECTRICAL", "صحار الصناعية", 0, "كابلات، قواطع شنايدر، إنارة LED")
            );
            for (Supplier s : seedSuppliers) insertSupplier(conn, s);

            List<Product> seedProducts = List.of(
                new Product("prd-101", "BLD-001", "أسمنت بورتلاندي عادي 50 كجم", "BUILDING", "كيس", 1.150, 1.450, 180, 40, "شركة عُمان للأسمنت ومواد البناء", "ساحة A1", "أسمنت عُمان المقاوم للرطوبة"),
                new Product("prd-102", "BLD-002", "حديد تسليح 12 ملم (طول 12 متر)", "BUILDING", "سيخ", 2.400, 2.950, 95, 30, "شركة عُمان للأسمنت ومواد البناء", "ساحة A2", "مطابق للمواصفات الخليجية"),
                new Product("prd-103", "BLD-003", "طابوق أسمنتي مجوف 20 سم", "BUILDING", "حبة", 0.165, 0.220, 620, 150, "شركة عُمان للأسمنت ومواد البناء", "ساحة B1", "ضغط عالي للأساسات والجدران"),
                new Product("prd-104", "BLD-004", "دهان جوتن فينوماستيك أبيض 18 لتر", "BUILDING", "دلو", 17.500, 22.000, 14, 10, "شركة عُمان للأسمنت ومواد البناء", "رف C1", "قابل للغسل ومقاوم للبقع"),
                new Product("prd-105", "BLD-005", "لاصق بلاط سيراميك مقاوم للماء 20 كجم", "BUILDING", "كيس", 2.100, 2.800, 8, 15, "شركة عُمان للأسمنت ومواد البناء", "رف C2", "مخزون منخفض — يحتاج طلب توريد"),
                new Product("prd-106", "BLD-006", "عازل مائي بيتومين للأسطح 20 لتر", "BUILDING", "دلو", 11.200, 14.500, 22, 8, "شركة عُمان للأسمنت ومواد البناء", "رف C3", "عزل حراري ومائي للأسطح"),

                new Product("prd-201", "SAN-001", "أنبوب PVC ضغط عالي 4 بوصة (6 متر)", "SANITARY", "ماسورة", 3.600, 4.750, 54, 15, "مؤسسة الخليج للأدوات الصحية", "قسم S1", "للصرف الصحي الخارجي"),
                new Product("prd-202", "SAN-002", "أنبوب PPR حراري أخضر 1 بوصة (4 متر)", "SANITARY", "ماسورة", 1.350, 1.900, 82, 20, "مؤسسة الخليج للأدوات الصحية", "قسم S1", "لتمديدات المياه الساخنة والباردة"),
                new Product("prd-203", "SAN-003", "خلاط مغسلة كروم إيطالي", "SANITARY", "قطعة", 13.500, 18.500, 19, 6, "مؤسسة الخليج للأدوات الصحية", "معرض S2", "ضمان 5 سنوات ضد الصدأ"),
                new Product("prd-204", "SAN-004", "سخان مياه كهربائي أريستون 50 لتر", "SANITARY", "جهاز", 36.000, 46.500, 4, 6, "مؤسسة الخليج للأدوات الصحية", "مخزن S3", "عمودي مع صمام أمان"),
                new Product("prd-205", "SAN-005", "طقم كرسي إفرنجي سيراميك قطعة واحدة", "SANITARY", "طقم", 34.000, 44.000, 11, 4, "مؤسسة الخليج للأدوات الصحية", "معرض S4", "غطاء هيدروليك بطيء الإغلاق"),
                new Product("prd-206", "SAN-006", "شطاف حمام ستانلس ستيل 304 مع هوز", "SANITARY", "طقم", 2.400, 3.800, 45, 12, "مؤسسة الخليج للأدوات الصحية", "رف S5", "مقاوم للضغط العالي"),

                new Product("prd-301", "ELC-001", "كابل كهربائي نحاسي 4 ملم (لفة 90 متر)", "ELECTRICAL", "لفة", 18.500, 23.500, 26, 8, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E1", "معتمد من هيئة الكهرباء — عزل PVC"),
                new Product("prd-302", "ELC-002", "كابل كهربائي نحاسي 2.5 ملم (لفة 90 متر)", "ELECTRICAL", "لفة", 11.800, 15.200, 34, 10, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E1", "للإنارة والمقابس المنزلية"),
                new Product("prd-303", "ELC-003", "قاطع كهربائي فرعي شنايدر 32 أمبير", "ELECTRICAL", "قطعة", 2.200, 3.400, 38, 12, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E2", "حماية فائقة من الالتماس"),
                new Product("prd-304", "ELC-004", "لوحة توزيع كهربائية 12 خط معدنية", "ELECTRICAL", "قطعة", 21.000, 28.500, 3, 5, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E2", "مخزون منخفض — تشمل القاطع الرئيسي"),
                new Product("prd-305", "ELC-005", "سبوت لايت LED سقف 18 واط إضاءة نهارية", "ELECTRICAL", "قطعة", 1.100, 1.850, 110, 25, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E3", "موفر للطاقة — عمر 30,000 ساعة"),
                new Product("prd-306", "ELC-006", "مقبس كهربائي ثلاثي 13 أمبير مع USB", "ELECTRICAL", "قطعة", 1.950, 3.100, 48, 15, "شركة كابلات عُمان والأنظمة الكهربائية", "رف E4", "إطار أبيض مطفي مقاوم للحريق")
            );
            for (Product p : seedProducts) insertProduct(conn, p);

            List<Customer> seedCustomers = List.of(
                new Customer("cus-1", "مقاولات النهضة الحديثة", "+968 9511 4402", "CONTRACTOR", "عبري — الحي التجاري", 62.475, 248.325, "مقاول مشاريع سكنية — سداد شهري"),
                new Customer("cus-2", "سالم بن حمد المعمري", "+968 9933 2180", "INDIVIDUAL", "المرتفعة", 0, 84.525, "عميل دائم"),
                new Customer("cus-3", "شركة الإعمار للمشاريع الهندسية", "+968 9122 8890", "COMPANY", "صحار", 45.000, 310.000, "توريد دوري للكهرباء والسباكة")
            );
            for (Customer c : seedCustomers) insertCustomer(conn, c);

            String today = LocalDate.now().toString();
            String yesterday = LocalDate.now().minusDays(1).toString();

            Invoice inv1 = new Invoice();
            inv1.id = "inv-1001";
            inv1.invoiceNumber = "INV-1001";
            inv1.createdAt = today + " 09:15:00";
            inv1.customerId = "cus-2";
            inv1.customerName = "سالم بن حمد المعمري";
            inv1.customerPhone = "+968 9933 2180";
            inv1.createdBy = "أحمد السالمي (كاشير)";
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
            insertInvoiceAndItems(conn, inv1);
            insertPayment(conn, inv1.id, inv1.customerId, inv1.paidAmount, inv1.paymentMethod, inv1.createdBy, "تحصيل فوري للفاتورة INV-1001", inv1.createdAt);

            Invoice inv2 = new Invoice();
            inv2.id = "inv-1002";
            inv2.invoiceNumber = "INV-1002";
            inv2.createdAt = today + " 11:40:00";
            inv2.customerId = "cus-1";
            inv2.customerName = "مقاولات النهضة الحديثة";
            inv2.customerPhone = "+968 9511 4402";
            inv2.createdBy = "المدير العام";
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
            insertInvoiceAndItems(conn, inv2);
            insertPayment(conn, inv2.id, inv2.customerId, inv2.paidAmount, "CASH", inv2.createdBy, "دفعة مقدمة للفاتورة INV-1002", inv2.createdAt);

            Invoice inv3 = new Invoice();
            inv3.id = "inv-1003";
            inv3.invoiceNumber = "INV-1003";
            inv3.createdAt = yesterday + " 16:20:00";
            inv3.customerId = "";
            inv3.customerName = "عميل نقدي";
            inv3.customerPhone = "";
            inv3.createdBy = "أحمد السالمي (كاشير)";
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
            insertInvoiceAndItems(conn, inv3);
            insertPayment(conn, inv3.id, null, inv3.paidAmount, inv3.paymentMethod, inv3.createdBy, "تحصيل نقدي للفاتورة INV-1003", inv3.createdAt);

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
            insertPurchaseAndItems(conn, po, "خالد البلوشي (أمين المخزن)");
            insertStockMovement(conn, "prd-101", "أسمنت بورتلاندي عادي 50 كجم", "PURCHASE_IN", 100, 180, "PO-5001", "خالد البلوشي (أمين المخزن)", "توريد أسبوعي للمخزن", po.createdAt);
            insertStockMovement(conn, "prd-101", "أسمنت بورتلاندي عادي 50 كجم", "SALE_OUT", -20, 180, "INV-1001", "أحمد السالمي (كاشير)", "مبيعات فاتورة INV-1001", inv1.createdAt);
            insertStockMovement(conn, "prd-102", "حديد تسليح 12 ملم (طول 12 متر)", "SALE_OUT", -25, 95, "INV-1002", "المدير العام", "مبيعات فاتورة INV-1002", inv2.createdAt);

            insertActivityLog(conn, "usr-admin", "admin", "INIT", "SYSTEM", "database", "تهيئة قاعدة بيانات SQL والجداول الأولية");
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    public static String nowString() {
        return LocalDateTime.now().format(ISO_FMT);
    }

    public synchronized byte[] createDatabaseBackupBytes() {
        Path tmpBackup = dbFile.resolveSibling("shop-backup-" + System.currentTimeMillis() + ".db");
        try (Connection conn = openConnection();
             Statement st = conn.createStatement()) {
            String escaped = tmpBackup.toString().replace("'", "''");
            st.execute("VACUUM INTO '" + escaped + "'");
            return Files.readAllBytes(tmpBackup);
        } catch (Exception e) {
            throw new RuntimeException("تعذر إنشاء نسخة احتياطية من قاعدة البيانات: " + e.getMessage(), e);
        } finally {
            try { Files.deleteIfExists(tmpBackup); } catch (IOException ignored) {}
        }
    }

    // --- Audit & Movement Helpers ---
    private void insertActivityLog(Connection conn, String userId, String username, String action,
                                   String entityType, String entityId, String details) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO activity_logs (user_id, username, action, entity_type, entity_id, details, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            if (userId == null || userId.isBlank()) ps.setNull(1, Types.VARCHAR);
            else ps.setString(1, userId);
            ps.setString(2, username == null || username.isBlank() ? "system" : username);
            ps.setString(3, action);
            ps.setString(4, entityType);
            ps.setString(5, entityId == null ? "" : entityId);
            ps.setString(6, details == null ? "" : details);
            ps.setString(7, nowString());
            ps.executeUpdate();
        }
    }

    private void insertStockMovement(Connection conn, String productId, String productName, String type,
                                     double qtyChange, double qtyAfter, String refId, String userName,
                                     String notes, String createdAt) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO stock_movements (product_id, product_name, movement_type, quantity_change, quantity_after, reference_id, user_name, notes, created_at) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, productId);
            ps.setString(2, productName);
            ps.setString(3, type);
            ps.setDouble(4, JsonUtil.round3(qtyChange));
            ps.setDouble(5, JsonUtil.round3(qtyAfter));
            ps.setString(6, refId == null ? "" : refId);
            ps.setString(7, userName == null || userName.isBlank() ? "المدير العام" : userName);
            ps.setString(8, notes == null ? "" : notes);
            ps.setString(9, createdAt == null ? nowString() : createdAt);
            ps.executeUpdate();
        }
    }

    private void insertPayment(Connection conn, String invoiceId, String customerId, double amount,
                               String paymentMethod, String receivedBy, String notes, String createdAt) throws SQLException {
        if (amount <= 0.0005) return;
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO payments (invoice_id, customer_id, amount, payment_method, received_by, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            if (invoiceId == null || invoiceId.isBlank()) ps.setNull(1, Types.VARCHAR);
            else ps.setString(1, invoiceId);
            if (customerId == null || customerId.isBlank()) ps.setNull(2, Types.VARCHAR);
            else ps.setString(2, customerId);
            ps.setDouble(3, JsonUtil.round3(amount));
            ps.setString(4, paymentMethod == null || paymentMethod.isBlank() ? "CASH" : paymentMethod);
            ps.setString(5, receivedBy == null || receivedBy.isBlank() ? "المدير العام" : receivedBy);
            ps.setString(6, notes == null ? "" : notes);
            ps.setString(7, createdAt == null ? nowString() : createdAt);
            ps.executeUpdate();
        }
    }

    // --- Users & Authentication ---
    private void insertUserRow(Connection conn, String id, String username, String fullName,
                               String passwordHash, String role, String phone, boolean active, String createdAt) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO users (id, username, full_name, password_hash, role, phone, active, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, username);
            ps.setString(3, fullName);
            ps.setString(4, passwordHash);
            ps.setString(5, role);
            ps.setString(6, phone == null ? "" : phone);
            ps.setInt(7, active ? 1 : 0);
            ps.setString(8, createdAt);
            ps.executeUpdate();
        }
    }

    private User mapUser(ResultSet rs) throws SQLException {
        return new User(
            rs.getString("id"),
            rs.getString("username"),
            rs.getString("full_name"),
            rs.getString("role"),
            rs.getString("phone"),
            rs.getInt("active") == 1,
            rs.getString("created_at"),
            rs.getString("last_login")
        );
    }

    public synchronized Map<String, Object> login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("يرجى إدخال اسم المستخدم وكلمة المرور");
        }
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM users WHERE lower(username) = lower(?)")) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("اسم المستخدم أو كلمة المرور غير صحيحة");
                if (rs.getInt("active") != 1) throw new IllegalArgumentException("هذا الحساب معطّل — يرجى مراجعة المدير");
                String storedHash = rs.getString("password_hash");
                if (!SecurityUtil.verifyPassword(password, storedHash)) {
                    throw new IllegalArgumentException("اسم المستخدم أو كلمة المرور غير صحيحة");
                }
                User user = mapUser(rs);
                String token = SecurityUtil.generateToken();
                String now = nowString();
                String expires = LocalDateTime.now().plusDays(7).format(ISO_FMT);

                try (PreparedStatement sps = conn.prepareStatement(
                    "INSERT INTO user_sessions (token, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)")) {
                    sps.setString(1, token);
                    sps.setString(2, user.id);
                    sps.setString(3, now);
                    sps.setString(4, expires);
                    sps.executeUpdate();
                }
                try (PreparedStatement ups = conn.prepareStatement("UPDATE users SET last_login = ? WHERE id = ?")) {
                    ups.setString(1, now);
                    ups.setString(2, user.id);
                    ups.executeUpdate();
                }
                user.lastLogin = now;
                insertActivityLog(conn, user.id, user.username, "LOGIN", "USER", user.id, "تسجيل دخول ناجح للمستخدم " + user.fullName);

                Map<String, Object> out = new LinkedHashMap<>();
                out.put("token", token);
                out.put("user", user.toMap());
                return out;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized User findUserByToken(String token) {
        if (token == null || token.isBlank()) return null;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT u.* FROM user_sessions s JOIN users u ON u.id = s.user_id " +
                 "WHERE s.token = ? AND u.active = 1 AND s.expires_at >= ?")) {
            ps.setString(1, token.trim());
            ps.setString(2, nowString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapUser(rs) : null;
            }
        } catch (SQLException e) {
            return null;
        }
    }

    public synchronized void logout(String token) {
        if (token == null || token.isBlank()) return;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM user_sessions WHERE token = ?")) {
            ps.setString(1, token.trim());
            ps.executeUpdate();
        } catch (SQLException ignored) {}
    }

    public synchronized List<User> getUsers() {
        List<User> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM users ORDER BY rowid ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapUser(rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized User createUser(User u, String rawPassword, User actor) {
        if (u.username == null || u.username.isBlank() || u.fullName == null || u.fullName.isBlank()) {
            throw new IllegalArgumentException("اسم المستخدم والاسم الكامل مطلوبان");
        }
        if (rawPassword == null || rawPassword.length() < 4) {
            throw new IllegalArgumentException("كلمة المرور يجب أن لا تقل عن 4 أحرف");
        }
        try (Connection conn = openConnection()) {
            u.id = "usr-" + UUID.randomUUID().toString().substring(0, 8);
            u.createdAt = nowString();
            insertUserRow(conn, u.id, u.username.trim(), u.fullName.trim(),
                SecurityUtil.hashPassword(rawPassword), u.role == null ? "CASHIER" : u.role,
                u.phone, u.active, u.createdAt);
            insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "admin",
                "CREATE_USER", "USER", u.id, "إضافة مستخدم جديد: " + u.fullName + " (" + u.role + ")");
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM users WHERE id = ?")) {
                ps.setString(1, u.id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? mapUser(rs) : u;
                }
            }
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                throw new IllegalArgumentException("اسم المستخدم مستخدم بالفعل");
            }
            throw new RuntimeException(e);
        }
    }

    public synchronized User updateUser(String id, User u, String newPassword, User actor) {
        try (Connection conn = openConnection()) {
            if (newPassword != null && !newPassword.isBlank()) {
                if (newPassword.length() < 4) throw new IllegalArgumentException("كلمة المرور يجب أن لا تقل عن 4 أحرف");
                try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE users SET full_name=?, role=?, phone=?, active=?, password_hash=? WHERE id=?")) {
                    ps.setString(1, u.fullName);
                    ps.setString(2, u.role);
                    ps.setString(3, u.phone == null ? "" : u.phone);
                    ps.setInt(4, u.active ? 1 : 0);
                    ps.setString(5, SecurityUtil.hashPassword(newPassword));
                    ps.setString(6, id);
                    if (ps.executeUpdate() == 0) return null;
                }
            } else {
                try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE users SET full_name=?, role=?, phone=?, active=? WHERE id=?")) {
                    ps.setString(1, u.fullName);
                    ps.setString(2, u.role);
                    ps.setString(3, u.phone == null ? "" : u.phone);
                    ps.setInt(4, u.active ? 1 : 0);
                    ps.setString(5, id);
                    if (ps.executeUpdate() == 0) return null;
                }
            }
            insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "admin",
                "UPDATE_USER", "USER", id, "تحديث بيانات المستخدم: " + u.fullName);
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM users WHERE id = ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? mapUser(rs) : null;
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized boolean deleteUser(String id, User actor) {
        try (Connection conn = openConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND active = 1 AND id != ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        throw new IllegalArgumentException("لا يمكن حذف آخر مدير نشط في النظام");
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
                ps.setString(1, id);
                boolean ok = ps.executeUpdate() > 0;
                if (ok) {
                    insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "admin",
                        "DELETE_USER", "USER", id, "حذف حساب مستخدم");
                }
                return ok;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized List<Map<String, Object>> getActivityLogs() {
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM activity_logs ORDER BY id DESC LIMIT 80");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt("id"));
                m.put("username", rs.getString("username"));
                m.put("action", rs.getString("action"));
                m.put("entityType", rs.getString("entity_type"));
                m.put("entityId", rs.getString("entity_id"));
                m.put("details", rs.getString("details"));
                m.put("createdAt", rs.getString("created_at"));
                list.add(m);
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized List<Map<String, Object>> getStockMovements() {
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM stock_movements ORDER BY id DESC LIMIT 100");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt("id"));
                m.put("productId", rs.getString("product_id"));
                m.put("productName", rs.getString("product_name"));
                m.put("movementType", rs.getString("movement_type"));
                m.put("quantityChange", JsonUtil.round3(rs.getDouble("quantity_change")));
                m.put("quantityAfter", JsonUtil.round3(rs.getDouble("quantity_after")));
                m.put("referenceId", rs.getString("reference_id"));
                m.put("userName", rs.getString("user_name"));
                m.put("notes", rs.getString("notes"));
                m.put("createdAt", rs.getString("created_at"));
                list.add(m);
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized List<Map<String, Object>> getPayments() {
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT p.*, i.invoice_number, COALESCE(c.name, i.customer_name, 'عميل نقدي') AS cust_name " +
                 "FROM payments p LEFT JOIN invoices i ON i.id = p.invoice_id LEFT JOIN customers c ON c.id = p.customer_id " +
                 "ORDER BY p.id DESC LIMIT 100");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt("id"));
                m.put("invoiceNumber", rs.getString("invoice_number") == null ? "—" : rs.getString("invoice_number"));
                m.put("customerName", rs.getString("cust_name"));
                m.put("amount", JsonUtil.round3(rs.getDouble("amount")));
                m.put("paymentMethod", rs.getString("payment_method"));
                m.put("receivedBy", rs.getString("received_by"));
                m.put("notes", rs.getString("notes"));
                m.put("createdAt", rs.getString("created_at"));
                list.add(m);
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Sequence Helper ---
    private int nextSequence(Connection conn, String name) throws SQLException {
        int val = 1001;
        try (PreparedStatement ps = conn.prepareStatement("SELECT next_val FROM sequences WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) val = rs.getInt(1);
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO sequences (name, next_val) VALUES (?, ?) ON CONFLICT(name) DO UPDATE SET next_val = excluded.next_val")) {
            ps.setString(1, name);
            ps.setInt(2, val + 1);
            ps.executeUpdate();
        }
        return val;
    }

    // --- Products ---
    private void insertProduct(Connection conn, Product p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO products (id, sku, name, category, unit, cost_price, sell_price, quantity, min_stock, supplier, location, notes) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, p.id);
            ps.setString(2, p.sku);
            ps.setString(3, p.name);
            ps.setString(4, p.category);
            ps.setString(5, p.unit);
            ps.setDouble(6, JsonUtil.round3(p.costPrice));
            ps.setDouble(7, JsonUtil.round3(p.sellPrice));
            ps.setDouble(8, JsonUtil.round3(p.quantity));
            ps.setDouble(9, JsonUtil.round3(p.minStock));
            ps.setString(10, p.supplier == null ? "" : p.supplier);
            ps.setString(11, p.location == null ? "" : p.location);
            ps.setString(12, p.notes == null ? "" : p.notes);
            ps.executeUpdate();
        }
    }

    private Product mapProduct(ResultSet rs) throws SQLException {
        return new Product(
            rs.getString("id"), rs.getString("sku"), rs.getString("name"),
            rs.getString("category"), rs.getString("unit"), rs.getDouble("cost_price"),
            rs.getDouble("sell_price"), rs.getDouble("quantity"), rs.getDouble("min_stock"),
            rs.getString("supplier"), rs.getString("location"), rs.getString("notes")
        );
    }

    public synchronized List<Product> getProducts() {
        List<Product> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM products ORDER BY rowid DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapProduct(rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private Product findProduct(Connection conn, String id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM products WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapProduct(rs) : null;
            }
        }
    }

    public synchronized Product addProduct(Product p, User actor) {
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                if (p.id == null || p.id.isBlank()) p.id = "prd-" + UUID.randomUUID().toString().substring(0, 8);
                if (p.sku == null || p.sku.isBlank()) {
                    String prefix = switch (p.category) {
                        case "SANITARY" -> "SAN";
                        case "ELECTRICAL" -> "ELC";
                        default -> "BLD";
                    };
                    int count = 0;
                    try (Statement st = conn.createStatement();
                         ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM products")) {
                        if (rs.next()) count = rs.getInt(1);
                    }
                    p.sku = prefix + "-" + String.format("%03d", count + 1) + "-" + UUID.randomUUID().toString().substring(0, 3).toUpperCase();
                }
                insertProduct(conn, p);
                String actorName = actor != null ? actor.fullName : "المدير العام";
                if (p.quantity > 0) {
                    insertStockMovement(conn, p.id, p.name, "ADJUST", p.quantity, p.quantity, p.sku, actorName, "رصيد افتتاحي لصنف جديد", nowString());
                }
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "ADD_PRODUCT", "PRODUCT", p.id, "إضافة صنف: " + p.name + " (" + p.sku + ")");
                conn.commit();
                return findProduct(conn, p.id);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                throw new IllegalArgumentException("كود الصنف (SKU) مستخدم بالفعل، يرجى اختيار كود آخر");
            }
            throw new RuntimeException(e);
        }
    }

    public synchronized Product updateProduct(String id, Product u, User actor) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE products SET sku=?, name=?, category=?, unit=?, cost_price=?, sell_price=?, " +
                 "quantity=?, min_stock=?, supplier=?, location=?, notes=? WHERE id=?")) {
            ps.setString(1, u.sku);
            ps.setString(2, u.name);
            ps.setString(3, u.category);
            ps.setString(4, u.unit);
            ps.setDouble(5, JsonUtil.round3(u.costPrice));
            ps.setDouble(6, JsonUtil.round3(u.sellPrice));
            ps.setDouble(7, JsonUtil.round3(u.quantity));
            ps.setDouble(8, JsonUtil.round3(u.minStock));
            ps.setString(9, u.supplier == null ? "" : u.supplier);
            ps.setString(10, u.location == null ? "" : u.location);
            ps.setString(11, u.notes == null ? "" : u.notes);
            ps.setString(12, id);
            if (ps.executeUpdate() == 0) return null;
            insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                "UPDATE_PRODUCT", "PRODUCT", id, "تعديل الصنف: " + u.name);
            return findProduct(conn, id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Product adjustStock(String id, double delta, String note, User actor) {
        try (Connection conn = openConnection()) {
            Product existing = findProduct(conn, id);
            if (existing == null) return null;
            conn.setAutoCommit(false);
            try {
                double newQty = Math.max(0, JsonUtil.round3(existing.quantity + delta));
                try (PreparedStatement ps = conn.prepareStatement("UPDATE products SET quantity = ? WHERE id = ?")) {
                    ps.setDouble(1, newQty);
                    ps.setString(2, id);
                    ps.executeUpdate();
                }
                String actorName = actor != null ? actor.fullName : "المدير العام";
                insertStockMovement(conn, id, existing.name, "ADJUST", delta, newQty, existing.sku, actorName,
                    (note == null || note.isBlank()) ? "تعديل جرد يدوي للمخزن" : note, nowString());
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "ADJUST_STOCK", "PRODUCT", id, "تعديل رصيد " + existing.name + " بمقدار " + delta);
                conn.commit();
                return findProduct(conn, id);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized boolean deleteProduct(String id, User actor) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM products WHERE id = ?")) {
            ps.setString(1, id);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "DELETE_PRODUCT", "PRODUCT", id, "حذف صنف من المخزن");
            }
            return ok;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Customers ---
    private void insertCustomer(Connection conn, Customer c) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO customers (id, name, phone, type, address, balance, total_purchases, notes) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, c.id);
            ps.setString(2, c.name);
            ps.setString(3, c.phone == null ? "" : c.phone);
            ps.setString(4, c.type == null ? "INDIVIDUAL" : c.type);
            ps.setString(5, c.address == null ? "" : c.address);
            ps.setDouble(6, JsonUtil.round3(c.balance));
            ps.setDouble(7, JsonUtil.round3(c.totalPurchases));
            ps.setString(8, c.notes == null ? "" : c.notes);
            ps.executeUpdate();
        }
    }

    private Customer mapCustomer(ResultSet rs) throws SQLException {
        return new Customer(rs.getString("id"), rs.getString("name"), rs.getString("phone"),
            rs.getString("type"), rs.getString("address"), rs.getDouble("balance"),
            rs.getDouble("total_purchases"), rs.getString("notes"));
    }

    private Customer findCustomer(Connection conn, String id) throws SQLException {
        if (id == null || id.isBlank()) return null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM customers WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapCustomer(rs) : null;
            }
        }
    }

    public synchronized List<Customer> getCustomers() {
        List<Customer> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM customers ORDER BY rowid DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapCustomer(rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Customer addCustomer(Customer c, User actor) {
        try (Connection conn = openConnection()) {
            if (c.id == null || c.id.isBlank()) c.id = "cus-" + UUID.randomUUID().toString().substring(0, 8);
            insertCustomer(conn, c);
            insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                "ADD_CUSTOMER", "CUSTOMER", c.id, "إضافة عميل: " + c.name);
            return findCustomer(conn, c.id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Customer updateCustomer(String id, Customer u) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE customers SET name=?, phone=?, type=?, address=?, notes=? WHERE id=?")) {
            ps.setString(1, u.name);
            ps.setString(2, u.phone == null ? "" : u.phone);
            ps.setString(3, u.type == null ? "INDIVIDUAL" : u.type);
            ps.setString(4, u.address == null ? "" : u.address);
            ps.setString(5, u.notes == null ? "" : u.notes);
            ps.setString(6, id);
            if (ps.executeUpdate() == 0) return null;
            return findCustomer(conn, id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Customer recordCustomerPayment(String id, double amount, String paymentMethod, User actor) {
        if (amount <= 0) return null;
        String method = ("CARD".equals(paymentMethod) || "TRANSFER".equals(paymentMethod)) ? paymentMethod : "CASH";
        try (Connection conn = openConnection()) {
            Customer c = findCustomer(conn, id);
            if (c == null) return null;
            conn.setAutoCommit(false);
            try {
                double newBalance = Math.max(0, JsonUtil.round3(c.balance - amount));
                try (PreparedStatement ps = conn.prepareStatement("UPDATE customers SET balance = ? WHERE id = ?")) {
                    ps.setDouble(1, newBalance);
                    ps.setString(2, id);
                    ps.executeUpdate();
                }

                double remainingToApply = amount;
                String actorName = actor != null ? actor.fullName : "المدير العام";
                try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, invoice_number, total, paid_amount, remaining_amount FROM invoices " +
                    "WHERE customer_id = ? AND status != 'VOIDED' AND remaining_amount > 0.0005 ORDER BY created_at ASC")) {
                    ps.setString(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next() && remainingToApply > 0.0005) {
                            String invId = rs.getString("id");
                            String invNum = rs.getString("invoice_number");
                            double total = rs.getDouble("total");
                            double paid = rs.getDouble("paid_amount");
                            double rem = rs.getDouble("remaining_amount");
                            double apply = Math.min(rem, remainingToApply);
                            double newPaid = JsonUtil.round3(paid + apply);
                            double newRem = Math.max(0, JsonUtil.round3(total - newPaid));
                            String newStatus = newRem <= 0.0005 ? "PAID" : "PARTIAL";
                            try (PreparedStatement ups = conn.prepareStatement(
                                "UPDATE invoices SET paid_amount = ?, remaining_amount = ?, status = ? WHERE id = ?")) {
                                ups.setDouble(1, newPaid);
                                ups.setDouble(2, newRem);
                                ups.setString(3, newStatus);
                                ups.setString(4, invId);
                                ups.executeUpdate();
                            }
                            insertPayment(conn, invId, id, apply, method, actorName, "تسديد دفعة على الفاتورة " + invNum, nowString());
                            remainingToApply = JsonUtil.round3(remainingToApply - apply);
                        }
                    }
                }
                if (remainingToApply > 0.0005) {
                    insertPayment(conn, null, id, remainingToApply, method, actorName, "تسديد من حساب العميل " + c.name, nowString());
                }
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "CUSTOMER_PAYMENT", "CUSTOMER", id, "تسديد دفعة بمبلغ " + JsonUtil.round3(amount) + " للعميل " + c.name);
                conn.commit();
                return findCustomer(conn, id);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized boolean deleteCustomer(String id) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM customers WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Suppliers ---
    private void insertSupplier(Connection conn, Supplier s) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO suppliers (id, name, phone, specialty, address, balance, notes) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, s.id);
            ps.setString(2, s.name);
            ps.setString(3, s.phone == null ? "" : s.phone);
            ps.setString(4, s.specialty == null ? "ALL" : s.specialty);
            ps.setString(5, s.address == null ? "" : s.address);
            ps.setDouble(6, JsonUtil.round3(s.balance));
            ps.setString(7, s.notes == null ? "" : s.notes);
            ps.executeUpdate();
        }
    }

    private Supplier mapSupplier(ResultSet rs) throws SQLException {
        return new Supplier(rs.getString("id"), rs.getString("name"), rs.getString("phone"),
            rs.getString("specialty"), rs.getString("address"), rs.getDouble("balance"), rs.getString("notes"));
    }

    private Supplier findSupplier(Connection conn, String id) throws SQLException {
        if (id == null || id.isBlank()) return null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM suppliers WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapSupplier(rs) : null;
            }
        }
    }

    public synchronized List<Supplier> getSuppliers() {
        List<Supplier> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM suppliers ORDER BY rowid DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapSupplier(rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Supplier addSupplier(Supplier s) {
        try (Connection conn = openConnection()) {
            if (s.id == null || s.id.isBlank()) s.id = "sup-" + UUID.randomUUID().toString().substring(0, 8);
            insertSupplier(conn, s);
            return findSupplier(conn, s.id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Supplier updateSupplier(String id, Supplier u) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE suppliers SET name=?, phone=?, specialty=?, address=?, balance=?, notes=? WHERE id=?")) {
            ps.setString(1, u.name);
            ps.setString(2, u.phone == null ? "" : u.phone);
            ps.setString(3, u.specialty == null ? "ALL" : u.specialty);
            ps.setString(4, u.address == null ? "" : u.address);
            ps.setDouble(5, JsonUtil.round3(u.balance));
            ps.setString(6, u.notes == null ? "" : u.notes);
            ps.setString(7, id);
            if (ps.executeUpdate() == 0) return null;
            return findSupplier(conn, id);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized boolean deleteSupplier(String id) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM suppliers WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Invoices & Sales ---
    private void insertInvoiceAndItems(Connection conn, Invoice inv) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO invoices (id, invoice_number, created_at, customer_id, customer_name, customer_phone, created_by, " +
            "subtotal, discount, tax_rate, tax_amount, total, paid_amount, remaining_amount, payment_method, status, notes) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, inv.id);
            ps.setString(2, inv.invoiceNumber);
            ps.setString(3, inv.createdAt);
            if (inv.customerId == null || inv.customerId.isBlank()) ps.setNull(4, Types.VARCHAR);
            else ps.setString(4, inv.customerId);
            ps.setString(5, inv.customerName);
            ps.setString(6, inv.customerPhone == null ? "" : inv.customerPhone);
            ps.setString(7, inv.createdBy == null || inv.createdBy.isBlank() ? "المدير العام" : inv.createdBy);
            ps.setDouble(8, JsonUtil.round3(inv.subtotal));
            ps.setDouble(9, JsonUtil.round3(inv.discount));
            ps.setDouble(10, JsonUtil.round3(inv.taxRate));
            ps.setDouble(11, JsonUtil.round3(inv.taxAmount));
            ps.setDouble(12, JsonUtil.round3(inv.total));
            ps.setDouble(13, JsonUtil.round3(inv.paidAmount));
            ps.setDouble(14, JsonUtil.round3(inv.remainingAmount));
            ps.setString(15, inv.paymentMethod);
            ps.setString(16, inv.status);
            ps.setString(17, inv.notes == null ? "" : inv.notes);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO invoice_items (invoice_id, product_id, sku, product_name, category, unit, quantity, unit_price, cost_price, line_total) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            for (InvoiceItem it : inv.items) {
                ps.setString(1, inv.id);
                ps.setString(2, it.productId);
                ps.setString(3, it.sku == null ? "" : it.sku);
                ps.setString(4, it.productName);
                ps.setString(5, it.category);
                ps.setString(6, it.unit);
                ps.setDouble(7, JsonUtil.round3(it.quantity));
                ps.setDouble(8, JsonUtil.round3(it.unitPrice));
                ps.setDouble(9, JsonUtil.round3(it.costPrice));
                ps.setDouble(10, JsonUtil.round3(it.lineTotal));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private List<InvoiceItem> loadInvoiceItems(Connection conn, String invoiceId) throws SQLException {
        List<InvoiceItem> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM invoice_items WHERE invoice_id = ? ORDER BY id ASC")) {
            ps.setString(1, invoiceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    InvoiceItem it = new InvoiceItem(
                        rs.getString("product_id"), rs.getString("sku"), rs.getString("product_name"),
                        rs.getString("category"), rs.getString("unit"), rs.getDouble("quantity"),
                        rs.getDouble("unit_price"), rs.getDouble("cost_price")
                    );
                    it.lineTotal = rs.getDouble("line_total");
                    items.add(it);
                }
            }
        }
        return items;
    }

    private Invoice mapInvoice(Connection conn, ResultSet rs) throws SQLException {
        Invoice inv = new Invoice();
        inv.id = rs.getString("id");
        inv.invoiceNumber = rs.getString("invoice_number");
        inv.createdAt = rs.getString("created_at");
        inv.customerId = rs.getString("customer_id") == null ? "" : rs.getString("customer_id");
        inv.customerName = rs.getString("customer_name");
        inv.customerPhone = rs.getString("customer_phone");
        inv.createdBy = rs.getString("created_by") == null ? "المدير العام" : rs.getString("created_by");
        inv.subtotal = rs.getDouble("subtotal");
        inv.discount = rs.getDouble("discount");
        inv.taxRate = rs.getDouble("tax_rate");
        inv.taxAmount = rs.getDouble("tax_amount");
        inv.total = rs.getDouble("total");
        inv.paidAmount = rs.getDouble("paid_amount");
        inv.remainingAmount = rs.getDouble("remaining_amount");
        inv.paymentMethod = rs.getString("payment_method");
        inv.status = rs.getString("status");
        inv.notes = rs.getString("notes");
        inv.items = loadInvoiceItems(conn, inv.id);
        return inv;
    }

    private Invoice findInvoice(Connection conn, String id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM invoices WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapInvoice(conn, rs) : null;
            }
        }
    }

    public synchronized List<Invoice> getInvoices() {
        List<Invoice> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM invoices ORDER BY created_at DESC, rowid DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapInvoice(conn, rs));
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Invoice createInvoice(Invoice req, User actor) {
        if (req.items == null || req.items.isEmpty()) {
            throw new IllegalArgumentException("الفاتورة يجب أن تحتوي على صنف واحد على الأقل");
        }
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                ShopSettings settings = loadSettings(conn);
                double subtotal = 0;
                List<InvoiceItem> hydrated = new ArrayList<>();
                Map<String, Double> newStockLevels = new LinkedHashMap<>();

                for (InvoiceItem item : req.items) {
                    if (item.quantity <= 0) throw new IllegalArgumentException("الكمية يجب أن تكون أكبر من صفر");
                    Product p = findProduct(conn, item.productId);
                    if (p == null) throw new IllegalArgumentException("الصنف غير موجود: " + item.productName);
                    double available = newStockLevels.getOrDefault(p.id, p.quantity);
                    if (available + 0.0001 < item.quantity) {
                        throw new IllegalArgumentException("الكمية المطلوبة غير متوفرة في المخزن للصنف: " + p.name + " (المتوفر: " + available + ")");
                    }
                    newStockLevels.put(p.id, Math.max(0, JsonUtil.round3(available - item.quantity)));
                    double unitPrice = item.unitPrice > 0 ? item.unitPrice : p.sellPrice;
                    InvoiceItem hi = new InvoiceItem(p.id, p.sku, p.name, p.category, p.unit, item.quantity, unitPrice, p.costPrice);
                    hydrated.add(hi);
                    subtotal += hi.lineTotal;
                }

                int seq = nextSequence(conn, "invoice");
                String actorName = actor != null ? actor.fullName : "المدير العام";
                String now = nowString();

                Invoice inv = new Invoice();
                inv.id = "inv-" + seq;
                inv.invoiceNumber = "INV-" + seq;
                inv.createdAt = now;
                inv.createdBy = actorName;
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
                    inv.paidAmount = inv.total;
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

                // Deduct stock & log movements
                for (InvoiceItem hi : hydrated) {
                    double afterQty = newStockLevels.get(hi.productId);
                    try (PreparedStatement ps = conn.prepareStatement("UPDATE products SET quantity = ? WHERE id = ?")) {
                        ps.setDouble(1, afterQty);
                        ps.setString(2, hi.productId);
                        ps.executeUpdate();
                    }
                    insertStockMovement(conn, hi.productId, hi.productName, "SALE_OUT", -hi.quantity, afterQty,
                        inv.invoiceNumber, actorName, "خصم مبيعات فاتورة " + inv.invoiceNumber, now);
                }

                Customer c = findCustomer(conn, req.customerId);
                if (c != null) {
                    inv.customerId = c.id;
                    inv.customerName = c.name;
                    inv.customerPhone = c.phone;
                    try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE customers SET total_purchases = ROUND(total_purchases + ?, 3), balance = ROUND(balance + ?, 3) WHERE id = ?")) {
                        ps.setDouble(1, inv.total);
                        ps.setDouble(2, inv.remainingAmount);
                        ps.setString(3, c.id);
                        ps.executeUpdate();
                    }
                } else {
                    inv.customerId = "";
                    inv.customerName = (req.customerName == null || req.customerName.isBlank()) ? "عميل نقدي" : req.customerName;
                    inv.customerPhone = req.customerPhone == null ? "" : req.customerPhone;
                }

                insertInvoiceAndItems(conn, inv);
                if (inv.paidAmount > 0.0005) {
                    String payMethod = "CREDIT".equals(inv.paymentMethod) ? "CASH" : inv.paymentMethod;
                    insertPayment(conn, inv.id, inv.customerId, inv.paidAmount, payMethod, actorName, "تحصيل عند إصدار الفاتورة " + inv.invoiceNumber, now);
                }
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "CREATE_INVOICE", "INVOICE", inv.invoiceNumber, "إصدار فاتورة مبيعات بقيمة " + inv.total);
                conn.commit();
                return findInvoice(conn, inv.id);
            } catch (Exception e) {
                conn.rollback();
                if (e instanceof IllegalArgumentException iae) throw iae;
                throw new RuntimeException(e);
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Invoice recordInvoicePayment(String id, double amount, String paymentMethod, User actor) {
        if (amount <= 0) return null;
        String method = ("CARD".equals(paymentMethod) || "TRANSFER".equals(paymentMethod)) ? paymentMethod : "CASH";
        try (Connection conn = openConnection()) {
            Invoice inv = findInvoice(conn, id);
            if (inv == null || "VOIDED".equals(inv.status)) return null;
            conn.setAutoCommit(false);
            try {
                double applied = Math.min(inv.remainingAmount, JsonUtil.round3(amount));
                double newPaid = JsonUtil.round3(inv.paidAmount + applied);
                double newRem = Math.max(0, JsonUtil.round3(inv.total - newPaid));
                String newStatus = newRem <= 0.0005 ? "PAID" : "PARTIAL";
                String actorName = actor != null ? actor.fullName : "المدير العام";

                try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE invoices SET paid_amount = ?, remaining_amount = ?, status = ? WHERE id = ?")) {
                    ps.setDouble(1, newPaid);
                    ps.setDouble(2, newRem);
                    ps.setString(3, newStatus);
                    ps.setString(4, id);
                    ps.executeUpdate();
                }
                if (inv.customerId != null && !inv.customerId.isBlank()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE customers SET balance = MAX(0, ROUND(balance - ?, 3)) WHERE id = ?")) {
                        ps.setDouble(1, applied);
                        ps.setString(2, inv.customerId);
                        ps.executeUpdate();
                    }
                }
                insertPayment(conn, inv.id, inv.customerId, applied, method, actorName, "تحصيل دفعة على الفاتورة " + inv.invoiceNumber, nowString());
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "INVOICE_PAYMENT", "INVOICE", inv.invoiceNumber, "تحصيل مبلغ " + applied + " على الفاتورة " + inv.invoiceNumber);
                conn.commit();
                return findInvoice(conn, id);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Invoice voidInvoice(String id, User actor) {
        try (Connection conn = openConnection()) {
            Invoice inv = findInvoice(conn, id);
            if (inv == null || "VOIDED".equals(inv.status)) return inv;
            conn.setAutoCommit(false);
            try {
                String actorName = actor != null ? actor.fullName : "المدير العام";
                String now = nowString();
                for (InvoiceItem it : inv.items) {
                    Product p = findProduct(conn, it.productId);
                    if (p != null) {
                        double afterQty = JsonUtil.round3(p.quantity + it.quantity);
                        try (PreparedStatement ps = conn.prepareStatement("UPDATE products SET quantity = ? WHERE id = ?")) {
                            ps.setDouble(1, afterQty);
                            ps.setString(2, it.productId);
                            ps.executeUpdate();
                        }
                        insertStockMovement(conn, it.productId, it.productName, "RETURN_IN", it.quantity, afterQty,
                            inv.invoiceNumber, actorName, "استرجاع مخزن بعد إلغاء الفاتورة " + inv.invoiceNumber, now);
                    }
                }
                if (inv.customerId != null && !inv.customerId.isBlank()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE customers SET balance = MAX(0, ROUND(balance - ?, 3)), total_purchases = MAX(0, ROUND(total_purchases - ?, 3)) WHERE id = ?")) {
                        ps.setDouble(1, inv.remainingAmount);
                        ps.setDouble(2, inv.total);
                        ps.setString(3, inv.customerId);
                        ps.executeUpdate();
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("UPDATE invoices SET remaining_amount = 0, status = 'VOIDED' WHERE id = ?")) {
                    ps.setString(1, id);
                    ps.executeUpdate();
                }
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "VOID_INVOICE", "INVOICE", inv.invoiceNumber, "إلغاء ومرتجع الفاتورة " + inv.invoiceNumber);
                conn.commit();
                return findInvoice(conn, id);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Purchases ---
    private void insertPurchaseAndItems(Connection conn, PurchaseOrder po, String createdBy) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO purchases (id, po_number, created_at, supplier_id, supplier_name, created_by, total, status, notes) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, po.id);
            ps.setString(2, po.poNumber);
            ps.setString(3, po.createdAt);
            if (po.supplierId == null || po.supplierId.isBlank()) ps.setNull(4, Types.VARCHAR);
            else ps.setString(4, po.supplierId);
            ps.setString(5, po.supplierName);
            ps.setString(6, createdBy == null ? "المدير العام" : createdBy);
            ps.setDouble(7, JsonUtil.round3(po.total));
            ps.setString(8, po.status);
            ps.setString(9, po.notes == null ? "" : po.notes);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
            "INSERT INTO purchase_items (purchase_id, product_id, sku, product_name, category, unit, quantity, unit_cost, line_total) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            for (InvoiceItem it : po.items) {
                ps.setString(1, po.id);
                ps.setString(2, it.productId);
                ps.setString(3, it.sku == null ? "" : it.sku);
                ps.setString(4, it.productName);
                ps.setString(5, it.category);
                ps.setString(6, it.unit);
                ps.setDouble(7, JsonUtil.round3(it.quantity));
                ps.setDouble(8, JsonUtil.round3(it.unitPrice));
                ps.setDouble(9, JsonUtil.round3(it.lineTotal));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public synchronized List<PurchaseOrder> getPurchases() {
        List<PurchaseOrder> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM purchases ORDER BY created_at DESC, rowid DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                PurchaseOrder po = new PurchaseOrder();
                po.id = rs.getString("id");
                po.poNumber = rs.getString("po_number");
                po.createdAt = rs.getString("created_at");
                po.supplierId = rs.getString("supplier_id") == null ? "" : rs.getString("supplier_id");
                po.supplierName = rs.getString("supplier_name");
                po.total = rs.getDouble("total");
                po.status = rs.getString("status");
                po.notes = rs.getString("notes");
                try (PreparedStatement ips = conn.prepareStatement("SELECT * FROM purchase_items WHERE purchase_id = ? ORDER BY id ASC")) {
                    ips.setString(1, po.id);
                    try (ResultSet irs = ips.executeQuery()) {
                        while (irs.next()) {
                            InvoiceItem it = new InvoiceItem(
                                irs.getString("product_id"), irs.getString("sku"), irs.getString("product_name"),
                                irs.getString("category"), irs.getString("unit"), irs.getDouble("quantity"),
                                irs.getDouble("unit_cost"), irs.getDouble("unit_cost")
                            );
                            it.lineTotal = irs.getDouble("line_total");
                            po.items.add(it);
                        }
                    }
                }
                list.add(po);
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized PurchaseOrder createPurchase(PurchaseOrder req, User actor) {
        if (req.items == null || req.items.isEmpty()) {
            throw new IllegalArgumentException("أمر الشراء يجب أن يحتوي على صنف واحد على الأقل");
        }
        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);
            try {
                int seq = nextSequence(conn, "po");
                String actorName = actor != null ? actor.fullName : "المدير العام";
                String now = nowString();

                PurchaseOrder po = new PurchaseOrder();
                po.id = "po-" + seq;
                po.poNumber = "PO-" + seq;
                po.createdAt = now;
                po.status = "RECEIVED";
                po.notes = req.notes == null ? "" : req.notes;

                Supplier sup = findSupplier(conn, req.supplierId);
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
                    Product p = findProduct(conn, item.productId);
                    if (p == null) continue;
                    double unitCost = item.unitPrice > 0 ? item.unitPrice : p.costPrice;
                    double afterQty = JsonUtil.round3(p.quantity + item.quantity);
                    try (PreparedStatement ups = conn.prepareStatement("UPDATE products SET quantity = ?, cost_price = ? WHERE id = ?")) {
                        ups.setDouble(1, afterQty);
                        ups.setDouble(2, JsonUtil.round3(unitCost));
                        ups.setString(3, p.id);
                        ups.executeUpdate();
                    }
                    insertStockMovement(conn, p.id, p.name, "PURCHASE_IN", item.quantity, afterQty,
                        po.poNumber, actorName, "توريد بضاعة من " + po.supplierName, now);
                    InvoiceItem hi = new InvoiceItem(p.id, p.sku, p.name, p.category, p.unit, item.quantity, unitCost, unitCost);
                    po.items.add(hi);
                    total += hi.lineTotal;
                }
                po.total = JsonUtil.round3(total);
                insertPurchaseAndItems(conn, po, actorName);
                insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                    "CREATE_PURCHASE", "PURCHASE", po.poNumber, "توريد مشتريات بقيمة " + po.total);
                conn.commit();
                return po;
            } catch (Exception e) {
                conn.rollback();
                throw new RuntimeException(e);
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Settings ---
    private ShopSettings loadSettings(Connection conn) throws SQLException {
        ShopSettings s = new ShopSettings();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM shop_settings WHERE id = 1")) {
            if (rs.next()) {
                s.shopName = rs.getString("shop_name");
                s.commercialReg = rs.getString("commercial_reg");
                s.taxNumber = rs.getString("tax_number");
                s.phone = rs.getString("phone");
                s.address = rs.getString("address");
                s.currency = rs.getString("currency");
                s.vatRate = rs.getDouble("vat_rate");
                s.invoiceFooter = rs.getString("invoice_footer");
            }
        }
        return s;
    }

    public synchronized ShopSettings getSettings() {
        try (Connection conn = openConnection()) {
            return loadSettings(conn);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized ShopSettings updateSettings(ShopSettings u, User actor) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE shop_settings SET shop_name=?, commercial_reg=?, tax_number=?, phone=?, " +
                 "address=?, currency=?, vat_rate=?, invoice_footer=? WHERE id = 1")) {
            ps.setString(1, u.shopName);
            ps.setString(2, u.commercialReg);
            ps.setString(3, u.taxNumber);
            ps.setString(4, u.phone);
            ps.setString(5, u.address);
            ps.setString(6, u.currency);
            ps.setDouble(7, JsonUtil.round3(u.vatRate));
            ps.setString(8, u.invoiceFooter);
            ps.executeUpdate();
            insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                "UPDATE_SETTINGS", "SETTINGS", "1", "تحديث إعدادات المحل والضريبة");
            return loadSettings(conn);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    // --- SQL Analytics, Date-Range Reports & Saved Snapshots ---
    public synchronized Map<String, Object> buildDashboardAndReports(String fromDate, String toDate) {
        String todayPrefix = LocalDate.now().toString() + "%";
        boolean hasFrom = fromDate != null && !fromDate.isBlank();
        boolean hasTo = toDate != null && !toDate.isBlank();

        StringBuilder dateFilter = new StringBuilder();
        List<String> params = new ArrayList<>();
        if (hasFrom) {
            dateFilter.append(" AND substr(i.created_at, 1, 10) >= ?");
            params.add(fromDate.trim());
        }
        if (hasTo) {
            dateFilter.append(" AND substr(i.created_at, 1, 10) <= ?");
            params.add(toDate.trim());
        }

        try (Connection conn = openConnection()) {
            double todaySales = 0;
            int todayInvoicesCount = 0;
            double totalRevenue = 0;
            double totalReceivables = 0;
            int activeInvoicesCount = 0;
            double totalCost = 0;

            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(total), 0), COUNT(*) FROM invoices WHERE status != 'VOIDED' AND created_at LIKE ?")) {
                ps.setString(1, todayPrefix);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        todaySales = rs.getDouble(1);
                        todayInvoicesCount = rs.getInt(2);
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(i.total), 0), COALESCE(SUM(i.remaining_amount), 0), COUNT(*) " +
                "FROM invoices i WHERE i.status != 'VOIDED'" + dateFilter)) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        totalRevenue = rs.getDouble(1);
                        totalReceivables = rs.getDouble(2);
                        activeInvoicesCount = rs.getInt(3);
                    }
                }
            }

            Map<String, Double> revenueByCategory = new LinkedHashMap<>();
            revenueByCategory.put("BUILDING", 0.0);
            revenueByCategory.put("SANITARY", 0.0);
            revenueByCategory.put("ELECTRICAL", 0.0);

            Map<String, Double> profitByCategory = new LinkedHashMap<>();
            profitByCategory.put("BUILDING", 0.0);
            profitByCategory.put("SANITARY", 0.0);
            profitByCategory.put("ELECTRICAL", 0.0);

            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT ii.category, COALESCE(SUM(ii.line_total), 0) AS rev, COALESCE(SUM(ii.cost_price * ii.quantity), 0) AS cost " +
                "FROM invoice_items ii JOIN invoices i ON i.id = ii.invoice_id WHERE i.status != 'VOIDED'" + dateFilter + " GROUP BY ii.category")) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String cat = rs.getString("category");
                        double rev = rs.getDouble("rev");
                        double cost = rs.getDouble("cost");
                        totalCost += cost;
                        revenueByCategory.put(cat, JsonUtil.round3(rev));
                        profitByCategory.put(cat, JsonUtil.round3(rev - cost));
                    }
                }
            }

            Map<String, Double> paymentTotals = new LinkedHashMap<>();
            paymentTotals.put("CASH", 0.0);
            paymentTotals.put("CARD", 0.0);
            paymentTotals.put("TRANSFER", 0.0);
            paymentTotals.put("CREDIT", 0.0);
            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT i.payment_method, COALESCE(SUM(i.total), 0) FROM invoices i WHERE i.status != 'VOIDED'" + dateFilter + " GROUP BY i.payment_method")) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        paymentTotals.put(rs.getString(1), JsonUtil.round3(rs.getDouble(2)));
                    }
                }
            }

            // Cash vs Bank collected revenue from SQL payments ledger (excluding voided invoices)
            StringBuilder payDateFilter = new StringBuilder();
            if (hasFrom) payDateFilter.append(" AND substr(p.created_at, 1, 10) >= ?");
            if (hasTo) payDateFilter.append(" AND substr(p.created_at, 1, 10) <= ?");

            double cashRevenue = 0;
            int cashPaymentsCount = 0;
            double bankCardRevenue = 0;
            double bankTransferRevenue = 0;
            int bankPaymentsCount = 0;

            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT " +
                "COALESCE(SUM(CASE WHEN p.payment_method = 'CASH' THEN p.amount ELSE 0 END), 0), " +
                "SUM(CASE WHEN p.payment_method = 'CASH' THEN 1 ELSE 0 END), " +
                "COALESCE(SUM(CASE WHEN p.payment_method = 'CARD' THEN p.amount ELSE 0 END), 0), " +
                "COALESCE(SUM(CASE WHEN p.payment_method = 'TRANSFER' THEN p.amount ELSE 0 END), 0), " +
                "SUM(CASE WHEN p.payment_method IN ('CARD', 'TRANSFER') THEN 1 ELSE 0 END) " +
                "FROM payments p LEFT JOIN invoices i ON i.id = p.invoice_id " +
                "WHERE (p.invoice_id IS NULL OR i.status != 'VOIDED')" + payDateFilter)) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        cashRevenue = rs.getDouble(1);
                        cashPaymentsCount = rs.getInt(2);
                        bankCardRevenue = rs.getDouble(3);
                        bankTransferRevenue = rs.getDouble(4);
                        bankPaymentsCount = rs.getInt(5);
                    }
                }
            }
            double bankRevenue = JsonUtil.round3(bankCardRevenue + bankTransferRevenue);

            // Daily cash vs bank map from payments
            Map<String, double[]> dailyCashBank = new HashMap<>();
            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT substr(p.created_at, 1, 10) AS pay_date, " +
                "COALESCE(SUM(CASE WHEN p.payment_method = 'CASH' THEN p.amount ELSE 0 END), 0), " +
                "COALESCE(SUM(CASE WHEN p.payment_method IN ('CARD', 'TRANSFER') THEN p.amount ELSE 0 END), 0) " +
                "FROM payments p LEFT JOIN invoices i ON i.id = p.invoice_id " +
                "WHERE (p.invoice_id IS NULL OR i.status != 'VOIDED')" + payDateFilter +
                " GROUP BY substr(p.created_at, 1, 10)")) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        dailyCashBank.put(rs.getString(1), new double[]{ rs.getDouble(2), rs.getDouble(3) });
                    }
                }
            }

            // Daily sales report from SQL
            List<Map<String, Object>> dailySales = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT substr(i.created_at, 1, 10) AS sale_date, COUNT(*) AS cnt, ROUND(SUM(i.total), 3) AS sales, " +
                "ROUND(SUM(i.paid_amount), 3) AS collected, ROUND(SUM(i.remaining_amount), 3) AS credit " +
                "FROM invoices i WHERE i.status != 'VOIDED'" + dateFilter + " GROUP BY substr(i.created_at, 1, 10) ORDER BY sale_date DESC LIMIT 30")) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String dStr = rs.getString("sale_date");
                        double[] cb = dailyCashBank.getOrDefault(dStr, new double[]{ 0.0, 0.0 });
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("date", dStr);
                        m.put("invoicesCount", rs.getInt("cnt"));
                        m.put("totalSales", rs.getDouble("sales"));
                        m.put("cashCollected", JsonUtil.round3(cb[0]));
                        m.put("bankCollected", JsonUtil.round3(cb[1]));
                        m.put("collected", rs.getDouble("collected"));
                        m.put("credit", rs.getDouble("credit"));
                        dailySales.add(m);
                    }
                }
            }

            // Sales by cashier/user
            List<Map<String, Object>> cashierSales = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(NULLIF(i.created_by, ''), 'المدير العام') AS cashier, COUNT(*) AS cnt, " +
                "ROUND(SUM(i.total), 3) AS sales, ROUND(SUM(i.paid_amount), 3) AS collected " +
                "FROM invoices i WHERE i.status != 'VOIDED'" + dateFilter + " GROUP BY cashier ORDER BY sales DESC")) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("cashier", rs.getString("cashier"));
                        m.put("invoicesCount", rs.getInt("cnt"));
                        m.put("totalSales", rs.getDouble("sales"));
                        m.put("collected", rs.getDouble("collected"));
                        cashierSales.add(m);
                    }
                }
            }

            // Inventory valuation via SQL view
            Map<String, Integer> countByCategory = new LinkedHashMap<>();
            countByCategory.put("BUILDING", 0);
            countByCategory.put("SANITARY", 0);
            countByCategory.put("ELECTRICAL", 0);
            int totalProducts = 0;
            double inventoryCostValue = 0;
            double inventoryRetailValue = 0;

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM v_inventory_valuation")) {
                while (rs.next()) {
                    String cat = rs.getString("category");
                    int cnt = rs.getInt("products_count");
                    countByCategory.put(cat, cnt);
                    totalProducts += cnt;
                    inventoryCostValue += rs.getDouble("cost_value");
                    inventoryRetailValue += rs.getDouble("retail_value");
                }
            }

            List<Map<String, Object>> lowStock = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM products WHERE quantity <= min_stock ORDER BY quantity ASC")) {
                while (rs.next()) lowStock.add(mapProduct(rs).toMap());
            }

            List<Map<String, Object>> topProducts = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                "SELECT ii.product_id, ii.product_name, ii.category, SUM(ii.quantity) AS qty, SUM(ii.line_total) AS rev " +
                "FROM invoice_items ii JOIN invoices i ON i.id = ii.invoice_id WHERE i.status != 'VOIDED'" + dateFilter +
                " GROUP BY ii.product_id, ii.product_name, ii.category ORDER BY rev DESC LIMIT 6")) {
                bindStrings(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("productId", rs.getString("product_id"));
                        m.put("productName", rs.getString("product_name"));
                        m.put("category", rs.getString("category"));
                        m.put("quantitySold", JsonUtil.round3(rs.getDouble("qty")));
                        m.put("revenue", JsonUtil.round3(rs.getDouble("rev")));
                        topProducts.add(m);
                    }
                }
            }

            List<Map<String, Object>> recentInvoices = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM invoices ORDER BY created_at DESC, rowid DESC LIMIT 6")) {
                while (rs.next()) recentInvoices.add(mapInvoice(conn, rs).toMap());
            }

            List<Map<String, Object>> savedReports = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT * FROM saved_reports ORDER BY created_at DESC LIMIT 20")) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getString("id"));
                    m.put("title", rs.getString("title"));
                    m.put("reportType", rs.getString("report_type"));
                    m.put("fromDate", rs.getString("from_date"));
                    m.put("toDate", rs.getString("to_date"));
                    m.put("totalRevenue", rs.getDouble("total_revenue"));
                    m.put("estimatedProfit", rs.getDouble("estimated_profit"));
                    m.put("invoiceCount", rs.getInt("invoice_count"));
                    m.put("createdBy", rs.getString("created_by"));
                    m.put("createdAt", rs.getString("created_at"));
                    savedReports.add(m);
                }
            }

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("todaySales", JsonUtil.round3(todaySales));
            res.put("todayInvoicesCount", todayInvoicesCount);
            res.put("activeInvoicesCount", activeInvoicesCount);
            res.put("totalRevenue", JsonUtil.round3(totalRevenue));
            res.put("estimatedProfit", JsonUtil.round3(totalRevenue - totalCost));
            res.put("totalReceivables", JsonUtil.round3(totalReceivables));
            res.put("cashRevenue", JsonUtil.round3(cashRevenue));
            res.put("cashPaymentsCount", cashPaymentsCount);
            res.put("bankRevenue", bankRevenue);
            res.put("bankCardRevenue", JsonUtil.round3(bankCardRevenue));
            res.put("bankTransferRevenue", JsonUtil.round3(bankTransferRevenue));
            res.put("bankPaymentsCount", bankPaymentsCount);
            res.put("totalProducts", totalProducts);
            res.put("lowStockCount", lowStock.size());
            res.put("inventoryCostValue", JsonUtil.round3(inventoryCostValue));
            res.put("inventoryRetailValue", JsonUtil.round3(inventoryRetailValue));
            res.put("revenueByCategory", revenueByCategory);
            res.put("profitByCategory", profitByCategory);
            res.put("countByCategory", countByCategory);
            res.put("paymentTotals", paymentTotals);
            res.put("dailySales", dailySales);
            res.put("cashierSales", cashierSales);
            res.put("lowStock", lowStock);
            res.put("topProducts", topProducts);
            res.put("recentInvoices", recentInvoices);
            res.put("savedReports", savedReports);
            return res;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized Map<String, Object> saveReportSnapshot(String title, String fromDate, String toDate, User actor) {
        Map<String, Object> stats = buildDashboardAndReports(fromDate, toDate);
        String id = "rep-" + UUID.randomUUID().toString().substring(0, 8);
        String now = nowString();
        String actorName = actor != null ? actor.fullName : "المدير العام";
        String cleanTitle = (title == null || title.isBlank()) ? ("تقرير مبيعات " + LocalDate.now()) : title.trim();
        double rev = ((Number) stats.get("totalRevenue")).doubleValue();
        double prof = ((Number) stats.get("estimatedProfit")).doubleValue();
        int cnt = ((Number) stats.get("activeInvoicesCount")).intValue();

        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO saved_reports (id, title, report_type, from_date, to_date, total_revenue, estimated_profit, invoice_count, created_by, created_at) " +
                 "VALUES (?, ?, 'SALES_SUMMARY', ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, id);
            ps.setString(2, cleanTitle);
            ps.setString(3, fromDate == null ? "" : fromDate);
            ps.setString(4, toDate == null ? "" : toDate);
            ps.setDouble(5, JsonUtil.round3(rev));
            ps.setDouble(6, JsonUtil.round3(prof));
            ps.setInt(7, cnt);
            ps.setString(8, actorName);
            ps.setString(9, now);
            ps.executeUpdate();
            insertActivityLog(conn, actor != null ? actor.id : null, actor != null ? actor.username : "system",
                "SAVE_REPORT", "REPORT", id, "حفظ تقرير مالي: " + cleanTitle);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("title", cleanTitle);
            m.put("fromDate", fromDate == null ? "" : fromDate);
            m.put("toDate", toDate == null ? "" : toDate);
            m.put("totalRevenue", JsonUtil.round3(rev));
            m.put("estimatedProfit", JsonUtil.round3(prof));
            m.put("invoiceCount", cnt);
            m.put("createdBy", actorName);
            m.put("createdAt", now);
            return m;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized boolean deleteSavedReport(String id) {
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM saved_reports WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void bindStrings(PreparedStatement ps, List<String> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            ps.setString(i + 1, params.get(i));
        }
    }

    public synchronized String exportInvoicesCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("رقم الفاتورة,التاريخ,المستخدم,العميل,الهاتف,طريقة الدفع,الحالة,المجموع الفرعي,الخصم,الضريبة,الإجمالي,المدفوع,المتبقي\n");
        for (Invoice inv : getInvoices()) {
            sb.append(csvCell(inv.invoiceNumber)).append(',')
              .append(csvCell(inv.createdAt)).append(',')
              .append(csvCell(inv.createdBy)).append(',')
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
