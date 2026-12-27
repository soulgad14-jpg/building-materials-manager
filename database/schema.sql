-- قاعدة بيانات SQL (SQLite) لنظام إدارة محل مواد البناء والأدوات الصحية والكهربائية
PRAGMA foreign_keys = ON;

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

CREATE TABLE IF NOT EXISTS sequences (
    name TEXT PRIMARY KEY,
    next_val INTEGER NOT NULL
);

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

CREATE TABLE IF NOT EXISTS invoices (
    id TEXT PRIMARY KEY,
    invoice_number TEXT NOT NULL UNIQUE,
    created_at TEXT NOT NULL,
    customer_id TEXT,
    customer_name TEXT NOT NULL DEFAULT 'عميل نقدي',
    customer_phone TEXT DEFAULT '',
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

CREATE TABLE IF NOT EXISTS purchases (
    id TEXT PRIMARY KEY,
    po_number TEXT NOT NULL UNIQUE,
    created_at TEXT NOT NULL,
    supplier_id TEXT,
    supplier_name TEXT NOT NULL DEFAULT 'مورد عام',
    total REAL NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'RECEIVED',
    notes TEXT DEFAULT '',
    FOREIGN KEY (supplier_id) REFERENCES suppliers(id) ON DELETE SET NULL
);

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

CREATE INDEX IF NOT EXISTS idx_products_category ON products(category);
CREATE INDEX IF NOT EXISTS idx_invoices_created_at ON invoices(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_invoices_customer_id ON invoices(customer_id);
CREATE INDEX IF NOT EXISTS idx_invoice_items_invoice_id ON invoice_items(invoice_id);
CREATE INDEX IF NOT EXISTS idx_purchase_items_purchase_id ON purchase_items(purchase_id);
