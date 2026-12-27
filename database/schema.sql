-- قاعدة بيانات SQL (SQLite) المتكاملة لإدارة محل مواد البناء والأدوات الصحية والكهربائية
-- تغطي: المستخدمين والصلاحيات، المخزن وحركاته، الفواتير والمبيعات والمدفوعات، العملاء، الموردين، والتقارير
PRAGMA foreign_keys = ON;

-- 1. إعدادات المحل
CREATE TABLE IF NOT EXISTS shop_settings (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    shop_name TEXT NOT NULL,
    commercial_reg TEXT DEFAULT '',
    tax_number TEXT DEFAULT '',
    phone TEXT DEFAULT '',
    address TEXT DEFAULT '',
    currency TEXT NOT NULL DEFAULT 'ر.ع.',
    vat_rate REAL NOT NULL DEFAULT 5.0,
    invoice_footer TEXT DEFAULT ''
);

-- 2. تسلسل الأرقام
CREATE TABLE IF NOT EXISTS sequences (
    name TEXT PRIMARY KEY,
    next_val INTEGER NOT NULL
);

-- 3. المستخدمون والصلاحيات
CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    username TEXT NOT NULL UNIQUE,
    full_name TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'CASHIER' CHECK (role IN ('ADMIN', 'CASHIER', 'STOREKEEPER', 'ACCOUNTANT')),
    phone TEXT DEFAULT '',
    active INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
    last_login TEXT DEFAULT ''
);

-- 4. جلسات تسجيل الدخول
CREATE TABLE IF NOT EXISTS user_sessions (
    token TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    created_at TEXT NOT NULL,
    expires_at TEXT NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 5. سجل نشاط المستخدمين
CREATE TABLE IF NOT EXISTS activity_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT,
    username TEXT NOT NULL DEFAULT 'system',
    action TEXT NOT NULL,
    entity_type TEXT NOT NULL,
    entity_id TEXT DEFAULT '',
    details TEXT DEFAULT '',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL
);

-- 6. المخزن والأصناف
CREATE TABLE IF NOT EXISTS products (
    id TEXT PRIMARY KEY,
    sku TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('BUILDING', 'SANITARY', 'ELECTRICAL')),
    unit TEXT NOT NULL DEFAULT 'قطعة',
    cost_price REAL NOT NULL DEFAULT 0,
    sell_price REAL NOT NULL DEFAULT 0,
    quantity REAL NOT NULL DEFAULT 0,
    min_stock REAL NOT NULL DEFAULT 5,
    supplier TEXT DEFAULT '',
    location TEXT DEFAULT '',
    notes TEXT DEFAULT '',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

-- 7. سجل حركات المخزن (وارد / منصرف / تعديل / مرتجع)
CREATE TABLE IF NOT EXISTS stock_movements (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id TEXT NOT NULL,
    product_name TEXT NOT NULL,
    movement_type TEXT NOT NULL CHECK (movement_type IN ('SALE_OUT', 'PURCHASE_IN', 'ADJUST', 'RETURN_IN')),
    quantity_change REAL NOT NULL,
    quantity_after REAL NOT NULL,
    reference_id TEXT DEFAULT '',
    user_name TEXT DEFAULT 'system',
    notes TEXT DEFAULT '',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
);

-- 8. العملاء والمقاولون
CREATE TABLE IF NOT EXISTS customers (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    phone TEXT DEFAULT '',
    type TEXT NOT NULL DEFAULT 'INDIVIDUAL' CHECK (type IN ('INDIVIDUAL', 'CONTRACTOR', 'COMPANY')),
    address TEXT DEFAULT '',
    balance REAL NOT NULL DEFAULT 0,
    total_purchases REAL NOT NULL DEFAULT 0,
    notes TEXT DEFAULT '',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

-- 9. الموردون
CREATE TABLE IF NOT EXISTS suppliers (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    phone TEXT DEFAULT '',
    specialty TEXT NOT NULL DEFAULT 'ALL' CHECK (specialty IN ('BUILDING', 'SANITARY', 'ELECTRICAL', 'ALL')),
    address TEXT DEFAULT '',
    balance REAL NOT NULL DEFAULT 0,
    notes TEXT DEFAULT '',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

-- 10. الفواتير والمبيعات
CREATE TABLE IF NOT EXISTS invoices (
    id TEXT PRIMARY KEY,
    invoice_number TEXT NOT NULL UNIQUE,
    created_at TEXT NOT NULL,
    customer_id TEXT,
    customer_name TEXT NOT NULL DEFAULT 'عميل نقدي',
    customer_phone TEXT DEFAULT '',
    created_by TEXT DEFAULT 'المدير العام',
    subtotal REAL NOT NULL DEFAULT 0,
    discount REAL NOT NULL DEFAULT 0,
    tax_rate REAL NOT NULL DEFAULT 5.0,
    tax_amount REAL NOT NULL DEFAULT 0,
    total REAL NOT NULL DEFAULT 0,
    paid_amount REAL NOT NULL DEFAULT 0,
    remaining_amount REAL NOT NULL DEFAULT 0,
    payment_method TEXT NOT NULL DEFAULT 'CASH' CHECK (payment_method IN ('CASH', 'CARD', 'TRANSFER', 'CREDIT')),
    status TEXT NOT NULL DEFAULT 'PAID' CHECK (status IN ('PAID', 'PARTIAL', 'CREDIT', 'VOIDED')),
    notes TEXT DEFAULT '',
    FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL
);

-- 11. بنود الفواتير
CREATE TABLE IF NOT EXISTS invoice_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    invoice_id TEXT NOT NULL,
    product_id TEXT NOT NULL,
    sku TEXT DEFAULT '',
    product_name TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'BUILDING',
    unit TEXT NOT NULL DEFAULT 'قطعة',
    quantity REAL NOT NULL,
    unit_price REAL NOT NULL,
    cost_price REAL NOT NULL DEFAULT 0,
    line_total REAL NOT NULL,
    FOREIGN KEY (invoice_id) REFERENCES invoices(id) ON DELETE CASCADE
);

-- 12. سجل المدفوعات والتحصيلات
CREATE TABLE IF NOT EXISTS payments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    invoice_id TEXT,
    customer_id TEXT,
    amount REAL NOT NULL,
    payment_method TEXT NOT NULL DEFAULT 'CASH',
    received_by TEXT DEFAULT 'المدير العام',
    notes TEXT DEFAULT '',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (invoice_id) REFERENCES invoices(id) ON DELETE SET NULL,
    FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE SET NULL
);

-- 13. أوامر الشراء والتوريد
CREATE TABLE IF NOT EXISTS purchases (
    id TEXT PRIMARY KEY,
    po_number TEXT NOT NULL UNIQUE,
    created_at TEXT NOT NULL,
    supplier_id TEXT,
    supplier_name TEXT NOT NULL DEFAULT 'مورد عام',
    created_by TEXT DEFAULT 'المدير العام',
    total REAL NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'RECEIVED',
    notes TEXT DEFAULT '',
    FOREIGN KEY (supplier_id) REFERENCES suppliers(id) ON DELETE SET NULL
);

-- 14. بنود أوامر الشراء
CREATE TABLE IF NOT EXISTS purchase_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    purchase_id TEXT NOT NULL,
    product_id TEXT NOT NULL,
    sku TEXT DEFAULT '',
    product_name TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'BUILDING',
    unit TEXT NOT NULL DEFAULT 'قطعة',
    quantity REAL NOT NULL,
    unit_cost REAL NOT NULL,
    line_total REAL NOT NULL,
    FOREIGN KEY (purchase_id) REFERENCES purchases(id) ON DELETE CASCADE
);

-- 15. التقارير المحفوظة (أرشيف التقارير الدورية)
CREATE TABLE IF NOT EXISTS saved_reports (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    report_type TEXT NOT NULL DEFAULT 'SALES_SUMMARY',
    from_date TEXT DEFAULT '',
    to_date TEXT DEFAULT '',
    total_revenue REAL NOT NULL DEFAULT 0,
    estimated_profit REAL NOT NULL DEFAULT 0,
    invoice_count INTEGER NOT NULL DEFAULT 0,
    created_by TEXT DEFAULT 'المدير العام',
    created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

-- الفهارس (Indexes) لتسريع الاستعلامات
CREATE INDEX IF NOT EXISTS idx_products_category ON products(category);
CREATE INDEX IF NOT EXISTS idx_stock_movements_product ON stock_movements(product_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_invoices_created_at ON invoices(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_invoices_customer_id ON invoices(customer_id);
CREATE INDEX IF NOT EXISTS idx_invoice_items_invoice_id ON invoice_items(invoice_id);
CREATE INDEX IF NOT EXISTS idx_payments_created_at ON payments(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_purchase_items_purchase_id ON purchase_items(purchase_id);
CREATE INDEX IF NOT EXISTS idx_activity_logs_created_at ON activity_logs(created_at DESC);

-- العروض التحليلية SQL Views للتقارير
CREATE VIEW IF NOT EXISTS v_daily_sales_report AS
SELECT
    substr(created_at, 1, 10) AS sale_date,
    COUNT(*) AS invoices_count,
    ROUND(SUM(subtotal), 3) AS total_subtotal,
    ROUND(SUM(discount), 3) AS total_discount,
    ROUND(SUM(tax_amount), 3) AS total_tax,
    ROUND(SUM(total), 3) AS total_sales,
    ROUND(SUM(paid_amount), 3) AS total_collected,
    ROUND(SUM(remaining_amount), 3) AS total_credit
FROM invoices
WHERE status != 'VOIDED'
GROUP BY substr(created_at, 1, 10)
ORDER BY sale_date DESC;

CREATE VIEW IF NOT EXISTS v_category_sales_report AS
SELECT
    ii.category,
    COUNT(DISTINCT ii.invoice_id) AS invoices_count,
    ROUND(SUM(ii.quantity), 3) AS total_units_sold,
    ROUND(SUM(ii.line_total), 3) AS total_revenue,
    ROUND(SUM(ii.cost_price * ii.quantity), 3) AS total_cost,
    ROUND(SUM(ii.line_total - (ii.cost_price * ii.quantity)), 3) AS estimated_profit
FROM invoice_items ii
JOIN invoices i ON i.id = ii.invoice_id
WHERE i.status != 'VOIDED'
GROUP BY ii.category;

CREATE VIEW IF NOT EXISTS v_cashier_sales_report AS
SELECT
    COALESCE(NULLIF(created_by, ''), 'المدير العام') AS cashier_name,
    COUNT(*) AS invoices_count,
    ROUND(SUM(total), 3) AS total_sales,
    ROUND(SUM(paid_amount), 3) AS total_collected
FROM invoices
WHERE status != 'VOIDED'
GROUP BY COALESCE(NULLIF(created_by, ''), 'المدير العام')
ORDER BY total_sales DESC;

CREATE VIEW IF NOT EXISTS v_inventory_valuation AS
SELECT
    category,
    COUNT(*) AS products_count,
    ROUND(SUM(quantity), 3) AS total_quantity,
    ROUND(SUM(cost_price * quantity), 3) AS cost_value,
    ROUND(SUM(sell_price * quantity), 3) AS retail_value,
    SUM(CASE WHEN quantity <= min_stock THEN 1 ELSE 0 END) AS low_stock_items
FROM products
GROUP BY category;
