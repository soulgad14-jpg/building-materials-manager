# نظام إدارة محل بيع مواد البناء والأدوات الصحية والكهربائية (Java + HTML + SQL)

برنامج متكامل لإدارة محلات ومؤسسات بيع **مواد البناء**، **الأدوات الصحية (السباكة)**، و**الأدوات الكهربائية** مبني بلغة **Java (JDK 17+)** مع قاعدة بيانات علاقية **SQL (SQLite عبر JDBC)** وواجهة ويب تفاعلية تدعم **3 لغات: العربية (`RTL`)، الإنجليزية (`English`)، والهندية (`हिन्दी`)** باستخدام **HTML / CSS / JavaScript**.

## بنية قاعدة البيانات SQL (`database/shop.db` و `database/schema.sql`)
تضم قاعدة البيانات **15 جدولاً علاقياً** و**4 عروض تحليلية (SQL Views)** مع مفاتيح خارجية (`FOREIGN KEY`) ومعاملات ذرّية (`ACID Transactions`):

- **المستخدمون والصلاحيات:** `users` (تشفير كلمات المرور بـ PBKDF2-HMAC-SHA256)، `user_sessions` (جلسات الدخول)، `activity_logs` (سجل نشاط العمليات).
- **المخزن والأصناف:** `products` (الأصناف والأقسام والحد الأدنى)، `stock_movements` (سجل حركات المخزن: وارد، منصرف، جرد، مرتجع).
- **الفواتير والمبيعات والتحصيل:** `invoices`، `invoice_items`، `payments` (سجل المدفوعات والتحصيلات المرتبط بالفواتير والعملاء).
- **العملاء والموردون والمشتريات:** `customers`، `suppliers`، `purchases`، `purchase_items`.
- **التقارير والإعدادات:** `saved_reports` (أرشيف التقارير المحفوظة)، `shop_settings`، `sequences`، إضافة إلى العروض التحليلية `v_daily_sales_report`، `v_category_sales_report`، `v_cashier_sales_report`، `v_inventory_valuation`.

## الحسابات الافتراضية الجاهزة للتجربة
| الدور | اسم المستخدم | كلمة المرور |
|---|---|---|
| المدير العام (`ADMIN`) | `admin` | `admin123` |
| كاشير (`CASHIER`) | `cashier` | `cashier123` |
| أمين مخزن (`STOREKEEPER`) | `store` | `store123` |
| محاسب (`ACCOUNTANT`) | `accountant` | `accountant123` |

## طريقة التشغيل

### على Windows
اضغط مرتين على الملف **`run.bat`** (يتطلب تثبيت **JDK 17** أو أحدث).

### على Linux / macOS
```bash
chmod +x run.sh
./run.sh
```

يتم إنشاء قاعدة البيانات `database/shop.db` تلقائياً عند أول تشغيل وتعبئتها ببيانات أولية جاهزة، ويمكن تحميل نسخة احتياطية كاملة (`shop-backup.db`) في أي وقت من صفحة **إعدادات المحل**.
