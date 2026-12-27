(() => {
  'use strict';

  const CATEGORY_LABELS = {
    BUILDING: 'مواد البناء',
    SANITARY: 'الأدوات الصحية',
    ELECTRICAL: 'الأدوات الكهربائية',
    ALL: 'شامل'
  };

  const PAYMENT_LABELS = {
    CASH: 'نقدي',
    CARD: 'بطاقة بنكية',
    TRANSFER: 'تحويل بنكي',
    CREDIT: 'آجل / دين'
  };

  const STATUS_LABELS = {
    PAID: 'مدفوعة',
    PARTIAL: 'مدفوعة جزئياً',
    CREDIT: 'آجل',
    VOIDED: 'ملغاة / مرتجع'
  };

  const CUSTOMER_TYPE_LABELS = {
    INDIVIDUAL: 'عميل فردي',
    CONTRACTOR: 'مقاول',
    COMPANY: 'شركة'
  };

  const ROLE_LABELS = {
    ADMIN: 'مدير عام',
    CASHIER: 'كاشير',
    STOREKEEPER: 'أمين مخزن',
    ACCOUNTANT: 'محاسب'
  };

  const MOVEMENT_LABELS = {
    SALE_OUT: ['مبيعات (منصرف)', 'badge-danger'],
    PURCHASE_IN: ['توريد (وارد)', 'badge-success'],
    ADJUST: ['تعديل جرد', 'badge-warning'],
    RETURN_IN: ['مرتجع فاتورة', 'badge-sanitary']
  };

  const VIEW_META = {
    dashboard: ['لوحة التحكم', 'ملخص المبيعات والمخزون للأقسام الثلاثة'],
    pos: ['نقطة البيع (الكاشير)', 'إصدار الفواتير وخصم المخزون الفوري'],
    inventory: ['المخزون وحركات المخزن', 'إدارة الأصناف وتتبع الوارد والمنصرف'],
    invoices: ['الفواتير والتحصيلات', 'مراجعة الفواتير، سجل المدفوعات، والطباعة'],
    customers: ['العملاء والمقاولون', 'إدارة الحسابات والمبالغ الآجلة'],
    suppliers: ['الموردون والمشتريات', 'تسجيل فواتير التوريد وتغذية المخزون'],
    reports: ['التقارير المالية والمبيعات', 'تحليل المبيعات اليومية، الأقسام، المستخدمين، والأرشيف'],
    users: ['المستخدمون والصلاحيات', 'إدارة الحسابات، الأدوار، وسجل نشاط العمليات'],
    settings: ['إعدادات المحل', 'تخصيص بيانات المؤسسة والضريبة والنسخ الاحتياطي']
  };

  const state = {
    token: localStorage.getItem('shop_auth_token') || '',
    currentUser: null,
    settings: { currency: 'ر.ع.', vatRate: 5 },
    dashboard: {},
    products: [],
    stockMovements: [],
    customers: [],
    suppliers: [],
    invoices: [],
    payments: [],
    purchases: [],
    users: [],
    activityLogs: [],
    posCategory: 'ALL',
    posPayment: 'CASH',
    cart: [],
    poDraftItems: [],
    reportFrom: '',
    reportTo: ''
  };

  const $ = (id) => document.getElementById(id);

  function esc(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function fmtMoney(val) {
    const n = Number(val || 0);
    return `${n.toFixed(3)} ${state.settings.currency || 'ر.ع.'}`;
  }

  function fmtQty(val) {
    const n = Number(val || 0);
    return Number.isInteger(n) ? String(n) : n.toFixed(2).replace(/\.?0+$/, '');
  }

  function catBadge(cat) {
    const cls = cat === 'SANITARY' ? 'badge-sanitary' : cat === 'ELECTRICAL' ? 'badge-electrical' : 'badge-building';
    return `<span class="badge ${cls}">${esc(CATEGORY_LABELS[cat] || cat)}</span>`;
  }

  function statusBadge(status) {
    const cls = status === 'PAID' ? 'badge-success'
      : status === 'PARTIAL' ? 'badge-warning'
      : status === 'CREDIT' ? 'badge-danger'
      : 'badge-muted';
    return `<span class="badge ${cls}">${esc(STATUS_LABELS[status] || status)}</span>`;
  }

  function toast(msg, type = 'success') {
    const el = document.createElement('div');
    el.className = `toast ${type}`;
    el.textContent = msg;
    $('toastContainer').appendChild(el);
    setTimeout(() => el.remove(), 3400);
  }

  async function api(url, options = {}) {
    const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
    if (state.token) {
      headers['Authorization'] = `Bearer ${state.token}`;
    }
    const res = await fetch(url, { ...options, headers });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new Error(data.error || 'حدث خطأ أثناء الاتصال بالخادم');
    }
    return data;
  }

  async function refreshAll() {
    const qs = new URLSearchParams();
    if (state.reportFrom) qs.set('from', state.reportFrom);
    if (state.reportTo) qs.set('to', state.reportTo);
    const suffix = qs.toString() ? `?${qs.toString()}` : '';

    const data = await api(`/api/bootstrap${suffix}`);
    state.currentUser = data.currentUser || null;
    state.settings = data.settings;
    state.dashboard = data.dashboard;
    state.products = data.products || [];
    state.stockMovements = data.stockMovements || [];
    state.customers = data.customers || [];
    state.suppliers = data.suppliers || [];
    state.invoices = data.invoices || [];
    state.payments = data.payments || [];
    state.purchases = data.purchases || [];
    state.users = data.users || [];
    state.activityLogs = data.activityLogs || [];
    renderAll();
  }

  function renderAll() {
    $('sidebarShopName').textContent = state.settings.shopName || 'مؤسسة البنيان';
    $('cartVatRateLabel').textContent = state.settings.vatRate ?? 5;

    if (state.currentUser) {
      $('currentUserLabel').textContent = `${state.currentUser.fullName} (${ROLE_LABELS[state.currentUser.role] || state.currentUser.role})`;
      $('logoutBtn').hidden = false;
    } else {
      $('currentUserLabel').textContent = 'تسجيل الدخول';
      $('logoutBtn').hidden = true;
    }

    const lowCount = state.dashboard.lowStockCount || 0;
    const badge = $('navLowStockBadge');
    badge.textContent = lowCount;
    badge.hidden = lowCount === 0;

    renderDashboard();
    renderPosCatalog();
    renderPosCustomers();
    renderCart();
    renderInventory();
    renderStockMovements();
    renderInvoices();
    renderPayments();
    renderCustomers();
    renderSuppliersAndPurchases();
    renderReports();
    renderUsersAndLogs();
    renderSettingsForm();
  }

  function switchView(viewName) {
    document.querySelectorAll('.nav-item').forEach((b) => {
      b.classList.toggle('active', b.dataset.view === viewName);
    });
    document.querySelectorAll('.view').forEach((s) => {
      s.classList.toggle('active', s.id === `view-${viewName}`);
    });
    const [title, sub] = VIEW_META[viewName] || ['لوحة التحكم', ''];
    $('pageTitle').textContent = title;
    $('pageSubtitle').textContent = sub;
    $('sidebar').classList.remove('open');
  }

  function openModal(id) { $(id).hidden = false; }
  function closeModal(id) { $(id).hidden = true; }

  // --- Dashboard ---
  function renderDashboard() {
    const d = state.dashboard;
    $('dashboardKpis').innerHTML = `
      <div class="kpi-card">
        <span class="kpi-label">مبيعات اليوم</span>
        <span class="kpi-value num">${fmtMoney(d.todaySales)}</span>
        <span class="kpi-foot">${d.todayInvoicesCount || 0} فاتورة اليوم</span>
      </div>
      <div class="kpi-card success">
        <span class="kpi-label">إجمالي الإيرادات</span>
        <span class="kpi-value num">${fmtMoney(d.totalRevenue)}</span>
        <span class="kpi-foot">صافي ربح تقديري: <span class="num">${fmtMoney(d.estimatedProfit)}</span></span>
      </div>
      <div class="kpi-card ${d.totalReceivables > 0 ? 'warn' : ''}">
        <span class="kpi-label">المبالغ الآجلة (الذمم)</span>
        <span class="kpi-value num">${fmtMoney(d.totalReceivables)}</span>
        <span class="kpi-foot">مستحقات غير محصلة من العملاء</span>
      </div>
      <div class="kpi-card ${d.lowStockCount > 0 ? 'danger' : ''}">
        <span class="kpi-label">تنبيهات المخزون المنخفض</span>
        <span class="kpi-value num">${d.lowStockCount || 0}</span>
        <span class="kpi-foot">من أصل ${d.totalProducts || 0} صنف مسجل</span>
      </div>
    `;

    const rev = d.revenueByCategory || {};
    const maxRev = Math.max(1, rev.BUILDING || 0, rev.SANITARY || 0, rev.ELECTRICAL || 0);
    const cats = [
      { key: 'BUILDING', label: 'مواد البناء', cls: 'building' },
      { key: 'SANITARY', label: 'الأدوات الصحية', cls: 'sanitary' },
      { key: 'ELECTRICAL', label: 'الأدوات الكهربائية', cls: 'electrical' }
    ];
    $('categoryBars').innerHTML = cats.map((c) => {
      const amount = rev[c.key] || 0;
      const pct = Math.round((amount / maxRev) * 100);
      return `
        <div class="bar-item">
          <div class="bar-meta">
            <span>${c.label}</span>
            <span class="num">${fmtMoney(amount)}</span>
          </div>
          <div class="bar-track">
            <div class="bar-fill ${c.cls}" style="width:${pct}%"></div>
          </div>
        </div>
      `;
    }).join('');

    const low = d.lowStock || [];
    $('lowStockList').innerHTML = low.length === 0
      ? '<div class="empty-state">جميع الأصناف ضمن المستويات الآمنة للمخزون</div>'
      : low.map((p) => `
        <div class="alert-row">
          <div class="alert-info">
            <span class="alert-title">${esc(p.name)}</span>
            <span class="alert-sub">${esc(p.sku)} · المتبقي: <strong>${fmtQty(p.quantity)} ${esc(p.unit)}</strong> (الحد الأدنى: ${fmtQty(p.minStock)})</span>
          </div>
          <button class="btn btn-sm btn-outline" data-quick-restock="${esc(p.id)}">توريد سريع</button>
        </div>
      `).join('');

    const recent = d.recentInvoices || [];
    $('recentInvoicesBody').innerHTML = recent.length === 0
      ? '<tr><td colspan="7" class="empty-state">لا توجد فواتير مسجلة بعد</td></tr>'
      : recent.map((inv) => `
        <tr>
          <td><strong class="num">${esc(inv.invoiceNumber)}</strong></td>
          <td class="num muted">${esc(inv.createdAt)}</td>
          <td>${esc(inv.customerName)}</td>
          <td>${esc(PAYMENT_LABELS[inv.paymentMethod] || inv.paymentMethod)}</td>
          <td class="num"><strong>${fmtMoney(inv.total)}</strong></td>
          <td>${statusBadge(inv.status)}</td>
          <td><button class="btn btn-sm btn-outline" data-view-invoice="${esc(inv.id)}">عرض وطباعة</button></td>
        </tr>
      `).join('');
  }

  // --- POS ---
  function renderPosCatalog() {
    const q = ($('posSearchInput').value || '').trim().toLowerCase();
    const list = state.products.filter((p) => {
      if (state.posCategory !== 'ALL' && p.category !== state.posCategory) return false;
      if (q && !p.name.toLowerCase().includes(q) && !p.sku.toLowerCase().includes(q)) return false;
      return true;
    });

    $('posProductsGrid').innerHTML = list.length === 0
      ? '<div class="empty-state">لا توجد أصناف مطابقة للبحث</div>'
      : list.map((p) => `
        <button type="button" class="pos-item-card" data-add-cart="${esc(p.id)}" ${p.quantity <= 0 ? 'disabled' : ''}>
          <div class="pos-item-top">
            ${catBadge(p.category)}
            <span class="muted num">${esc(p.sku)}</span>
          </div>
          <div class="pos-item-name">${esc(p.name)}</div>
          <div class="pos-item-foot">
            <span class="pos-price num">${fmtMoney(p.sellPrice)}</span>
            <span class="pos-stock">${p.quantity <= 0 ? 'نفد' : `${fmtQty(p.quantity)} ${esc(p.unit)}`}</span>
          </div>
        </button>
      `).join('');
  }

  function renderPosCustomers() {
    const sel = $('posCustomerSelect');
    const prev = sel.value;
    sel.innerHTML = `<option value="">عميل نقدي مباشر</option>` + state.customers.map((c) => {
      const bal = c.balance > 0 ? ` — آجل: ${fmtMoney(c.balance)}` : '';
      return `<option value="${esc(c.id)}">${esc(c.name)} (${esc(CUSTOMER_TYPE_LABELS[c.type] || c.type)})${esc(bal)}</option>`;
    }).join('');
    if (prev) sel.value = prev;
  }

  function addToCart(productId) {
    const p = state.products.find((x) => x.id === productId);
    if (!p || p.quantity <= 0) return;
    const existing = state.cart.find((c) => c.productId === productId);
    if (existing) {
      if (existing.quantity + 1 > p.quantity) {
        toast(`الكمية القصوى المتوفرة هي ${fmtQty(p.quantity)} ${p.unit}`, 'error');
        return;
      }
      existing.quantity = Math.round((existing.quantity + 1) * 1000) / 1000;
    } else {
      state.cart.push({
        productId: p.id, sku: p.sku, productName: p.name, category: p.category,
        unit: p.unit, unitPrice: p.sellPrice, maxStock: p.quantity, quantity: 1
      });
    }
    renderCart();
  }

  function renderCart() {
    const box = $('posCartItems');
    if (state.cart.length === 0) {
      box.innerHTML = '<div class="empty-state">اختر الأصناف من القائمة لإضافتها إلى الفاتورة</div>';
    } else {
      box.innerHTML = state.cart.map((item, idx) => `
        <div class="cart-line">
          <div>
            <div class="cart-line-title">${esc(item.productName)}</div>
            <div class="muted">${fmtMoney(item.unitPrice)} / ${esc(item.unit)}</div>
            <div class="cart-line-controls">
              <button type="button" class="qty-btn" data-cart-dec="${idx}">-</button>
              <input type="number" class="qty-input" data-cart-qty="${idx}" min="0.1" step="0.5" max="${item.maxStock}" value="${item.quantity}">
              <button type="button" class="qty-btn" data-cart-inc="${idx}">+</button>
              <button type="button" class="btn btn-sm btn-ghost danger-text" data-cart-del="${idx}">حذف</button>
            </div>
          </div>
          <div class="num"><strong>${fmtMoney(item.quantity * item.unitPrice)}</strong></div>
        </div>
      `).join('');
    }
    updateCartTotals();
  }

  function updateCartTotals() {
    const subtotal = state.cart.reduce((sum, i) => sum + i.quantity * i.unitPrice, 0);
    const discount = Math.max(0, Math.min(subtotal, parseFloat($('posDiscountInput').value) || 0));
    const vatRate = Number(state.settings.vatRate ?? 5);
    const taxable = Math.max(0, subtotal - discount);
    const tax = taxable * (vatRate / 100);
    const grand = taxable + tax;

    $('cartSubtotal').textContent = fmtMoney(subtotal);
    $('cartTaxAmount').textContent = fmtMoney(tax);
    $('cartGrandTotal').textContent = fmtMoney(grand);
  }

  async function checkoutPos() {
    if (state.cart.length === 0) {
      toast('أضف صنفاً واحداً على الأقل لإصدار الفاتورة', 'error');
      return;
    }
    const subtotal = state.cart.reduce((sum, i) => sum + i.quantity * i.unitPrice, 0);
    const discount = Math.max(0, parseFloat($('posDiscountInput').value) || 0);
    const vatRate = Number(state.settings.vatRate ?? 5);
    const grand = Math.max(0, subtotal - discount) * (1 + vatRate / 100);
    const paidAmount = state.posPayment === 'CREDIT'
      ? Math.max(0, parseFloat($('posPaidAmountInput').value) || 0)
      : grand;

    const payload = {
      customerId: $('posCustomerSelect').value,
      paymentMethod: state.posPayment,
      discount,
      taxRate: vatRate,
      paidAmount,
      notes: $('posNotesInput').value.trim(),
      items: state.cart.map((c) => ({ productId: c.productId, quantity: c.quantity, unitPrice: c.unitPrice }))
    };

    try {
      const created = await api('/api/invoices', { method: 'POST', body: JSON.stringify(payload) });
      state.cart = [];
      $('posDiscountInput').value = 0;
      $('posPaidAmountInput').value = 0;
      $('posNotesInput').value = '';
      await refreshAll();
      toast(`تم إصدار الفاتورة ${created.invoiceNumber} بنجاح`);
      openInvoicePreview(created);
    } catch (err) {
      toast(err.message, 'error');
    }
  }

  // --- Inventory & Stock Movements ---
  function renderInventory() {
    const q = ($('invSearchInput').value || '').trim().toLowerCase();
    const cat = $('invCategoryFilter').value;
    const stockFilter = $('invStockFilter').value;

    const list = state.products.filter((p) => {
      if (cat !== 'ALL' && p.category !== cat) return false;
      if (stockFilter === 'LOW' && !(p.quantity > 0 && p.quantity <= p.minStock)) return false;
      if (stockFilter === 'OUT' && p.quantity > 0) return false;
      if (q && !`${p.name} ${p.sku} ${p.supplier} ${p.location}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('inventoryTableBody').innerHTML = list.length === 0
      ? '<tr><td colspan="9" class="empty-state">لا توجد أصناف مطابقة</td></tr>'
      : list.map((p) => {
        const stockBadge = p.quantity <= 0
          ? '<span class="badge badge-danger">نفد</span>'
          : p.quantity <= p.minStock
          ? '<span class="badge badge-warning">منخفض</span>'
          : '<span class="badge badge-success">متوفر</span>';
        return `
          <tr>
            <td class="num"><strong>${esc(p.sku)}</strong></td>
            <td>
              <div><strong>${esc(p.name)}</strong></div>
              <div class="muted">${esc(p.location || '—')} ${p.supplier ? `· ${esc(p.supplier)}` : ''}</div>
            </td>
            <td>${catBadge(p.category)}</td>
            <td>${esc(p.unit)}</td>
            <td class="num muted">${fmtMoney(p.costPrice)}</td>
            <td class="num"><strong>${fmtMoney(p.sellPrice)}</strong></td>
            <td class="num"><strong>${fmtQty(p.quantity)}</strong> <span class="muted">/ أدنى ${fmtQty(p.minStock)}</span></td>
            <td>${stockBadge}</td>
            <td>
              <div class="row-actions">
                <button class="btn btn-sm btn-outline" data-adjust-prod="${esc(p.id)}">+/- رصيد</button>
                <button class="btn btn-sm btn-ghost" data-edit-prod="${esc(p.id)}">تعديل</button>
                <button class="btn btn-sm btn-ghost danger-text" data-del-prod="${esc(p.id)}">حذف</button>
              </div>
            </td>
          </tr>
        `;
      }).join('');

    $('supplierSuggestions').innerHTML = state.suppliers
      .map((s) => `<option value="${esc(s.name)}">`)
      .join('');
  }

  function renderStockMovements() {
    $('stockMovementsBody').innerHTML = state.stockMovements.length === 0
      ? '<tr><td colspan="8" class="empty-state">لا توجد حركات مخزن مسجلة بعد</td></tr>'
      : state.stockMovements.map((m) => {
        const [label, cls] = MOVEMENT_LABELS[m.movementType] || [m.movementType, 'badge-muted'];
        const sign = m.quantityChange > 0 ? '+' : '';
        return `
          <tr>
            <td class="num muted">${esc(m.createdAt)}</td>
            <td><strong>${esc(m.productName)}</strong></td>
            <td><span class="badge ${cls}">${esc(label)}</span></td>
            <td class="num ${m.quantityChange < 0 ? 'danger-text' : ''}"><strong>${sign}${fmtQty(m.quantityChange)}</strong></td>
            <td class="num">${fmtQty(m.quantityAfter)}</td>
            <td class="num muted">${esc(m.referenceId || '—')}</td>
            <td>${esc(m.userName || '—')}</td>
            <td class="muted">${esc(m.notes || '—')}</td>
          </tr>
        `;
      }).join('');
  }

  function openProductModal(product = null) {
    $('productModalTitle').textContent = product ? 'تعديل بيانات الصنف' : 'إضافة صنف جديد';
    $('prodId').value = product ? product.id : '';
    $('prodSku').value = product ? product.sku : '';
    $('prodCategory').value = product ? product.category : 'BUILDING';
    $('prodName').value = product ? product.name : '';
    $('prodUnit').value = product ? product.unit : 'قطعة';
    $('prodLocation').value = product ? product.location : '';
    $('prodCost').value = product ? product.costPrice : '';
    $('prodSell').value = product ? product.sellPrice : '';
    $('prodQty').value = product ? product.quantity : 0;
    $('prodMinStock').value = product ? product.minStock : 5;
    $('prodSupplier').value = product ? product.supplier : '';
    $('prodNotes').value = product ? product.notes : '';
    openModal('productModal');
  }

  // --- Invoices & Payments ---
  function renderInvoices() {
    const q = ($('invoicesSearchInput').value || '').trim().toLowerCase();
    const st = $('invoicesStatusFilter').value;

    const list = state.invoices.filter((inv) => {
      if (st !== 'ALL' && inv.status !== st) return false;
      if (q && !`${inv.invoiceNumber} ${inv.customerName} ${inv.customerPhone} ${inv.createdBy}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('invoicesTableBody').innerHTML = list.length === 0
      ? '<tr><td colspan="10" class="empty-state">لا توجد فواتير مطابقة</td></tr>'
      : list.map((inv) => `
        <tr>
          <td class="num"><strong>${esc(inv.invoiceNumber)}</strong></td>
          <td class="num muted">${esc(inv.createdAt)}</td>
          <td>${esc(inv.customerName)}</td>
          <td class="muted">${esc(inv.createdBy || '—')}</td>
          <td>${esc(PAYMENT_LABELS[inv.paymentMethod] || inv.paymentMethod)}</td>
          <td class="num"><strong>${fmtMoney(inv.total)}</strong></td>
          <td class="num">${fmtMoney(inv.paidAmount)}</td>
          <td class="num ${inv.remainingAmount > 0 ? 'danger-text' : 'muted'}">${fmtMoney(inv.remainingAmount)}</td>
          <td>${statusBadge(inv.status)}</td>
          <td>
            <div class="row-actions">
              <button class="btn btn-sm btn-outline" data-view-invoice="${esc(inv.id)}">طباعة</button>
              ${inv.remainingAmount > 0 && inv.status !== 'VOIDED'
                ? `<button class="btn btn-sm btn-primary" data-pay-invoice="${esc(inv.id)}">تحصيل</button>` : ''}
              ${inv.status !== 'VOIDED'
                ? `<button class="btn btn-sm btn-ghost danger-text" data-void-invoice="${esc(inv.id)}">إلغاء</button>` : ''}
            </div>
          </td>
        </tr>
      `).join('');
  }

  function renderPayments() {
    $('paymentsTableBody').innerHTML = state.payments.length === 0
      ? '<tr><td colspan="7" class="empty-state">لا توجد تحصيلات مسجلة بعد</td></tr>'
      : state.payments.map((p) => `
        <tr>
          <td class="num muted">${esc(p.createdAt)}</td>
          <td class="num"><strong>${esc(p.invoiceNumber)}</strong></td>
          <td>${esc(p.customerName)}</td>
          <td class="num"><strong>${fmtMoney(p.amount)}</strong></td>
          <td>${esc(PAYMENT_LABELS[p.paymentMethod] || p.paymentMethod)}</td>
          <td>${esc(p.receivedBy || '—')}</td>
          <td class="muted">${esc(p.notes || '—')}</td>
        </tr>
      `).join('');
  }

  function openInvoicePreview(inv) {
    const s = state.settings;
    const rows = (inv.items || []).map((it, idx) => `
      <tr>
        <td class="num">${idx + 1}</td>
        <td>${esc(it.productName)} <span style="color:#66707a;font-size:0.8em">(${esc(it.sku)})</span></td>
        <td>${esc(CATEGORY_LABELS[it.category] || it.category)}</td>
        <td class="num">${fmtQty(it.quantity)} ${esc(it.unit)}</td>
        <td class="num">${fmtMoney(it.unitPrice)}</td>
        <td class="num"><strong>${fmtMoney(it.lineTotal)}</strong></td>
      </tr>
    `).join('');

    $('printableInvoiceArea').innerHTML = `
      <div class="inv-head">
        <div>
          <h2 class="inv-shop-title">${esc(s.shopName)}</h2>
          <div>السجل التجاري: <span class="num">${esc(s.commercialReg || '—')}</span> · الرقم الضريبي: <span class="num">${esc(s.taxNumber || '—')}</span></div>
          <div>${esc(s.address || '')} · هاتف: <span class="num">${esc(s.phone || '')}</span></div>
        </div>
        <div class="inv-meta-box">
          <div><strong>فاتورة ضريبية مبسطة</strong></div>
          <div>رقم الفاتورة: <strong class="num">${esc(inv.invoiceNumber)}</strong></div>
          <div>التاريخ: <span class="num">${esc(inv.createdAt)}</span></div>
          <div>البائع: ${esc(inv.createdBy || 'المدير العام')}</div>
        </div>
      </div>

      <div class="inv-customer-strip">
        <div><strong>العميل:</strong> ${esc(inv.customerName)}</div>
        <div><strong>الهاتف:</strong> <span class="num">${esc(inv.customerPhone || '—')}</span></div>
        <div><strong>طريقة الدفع:</strong> ${esc(PAYMENT_LABELS[inv.paymentMethod] || inv.paymentMethod)}</div>
      </div>

      <table class="inv-table">
        <thead>
          <tr><th>#</th><th>الصنف</th><th>القسم</th><th>الكمية</th><th>سعر الوحدة</th><th>الإجمالي</th></tr>
        </thead>
        <tbody>${rows}</tbody>
      </table>

      <div class="inv-totals">
        <div class="inv-totals-row"><span>المجموع الفرعي:</span><span class="num">${fmtMoney(inv.subtotal)}</span></div>
        ${inv.discount > 0 ? `<div class="inv-totals-row"><span>الخصم:</span><span class="num">-${fmtMoney(inv.discount)}</span></div>` : ''}
        <div class="inv-totals-row"><span>ضريبة القيمة المضافة (${inv.taxRate}%):</span><span class="num">${fmtMoney(inv.taxAmount)}</span></div>
        <div class="inv-totals-row inv-totals-grand"><span>الإجمالي النهائي:</span><span class="num">${fmtMoney(inv.total)}</span></div>
        <div class="inv-totals-row"><span>المدفوع:</span><span class="num">${fmtMoney(inv.paidAmount)}</span></div>
        ${inv.remainingAmount > 0 ? `<div class="inv-totals-row" style="color:#b82d25;font-weight:700"><span>المتبقي (آجل):</span><span class="num">${fmtMoney(inv.remainingAmount)}</span></div>` : ''}
      </div>

      ${inv.notes ? `<div style="margin-top:14px;font-size:0.88rem"><strong>ملاحظات:</strong> ${esc(inv.notes)}</div>` : ''}
      <div class="inv-footer">${esc(s.invoiceFooter || '')}</div>
    `;
    openModal('invoicePrintModal');
  }

  // --- Customers ---
  function renderCustomers() {
    const q = ($('customersSearchInput').value || '').trim().toLowerCase();
    const tf = $('customersTypeFilter').value;

    const list = state.customers.filter((c) => {
      if (tf === 'DEBT' && !(c.balance > 0)) return false;
      if (tf !== 'ALL' && tf !== 'DEBT' && c.type !== tf) return false;
      if (q && !`${c.name} ${c.phone} ${c.address}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('customersTableBody').innerHTML = list.length === 0
      ? '<tr><td colspan="7" class="empty-state">لا يوجد عملاء مطابقون</td></tr>'
      : list.map((c) => `
        <tr>
          <td><strong>${esc(c.name)}</strong>${c.notes ? `<div class="muted">${esc(c.notes)}</div>` : ''}</td>
          <td><span class="badge badge-muted">${esc(CUSTOMER_TYPE_LABELS[c.type] || c.type)}</span></td>
          <td class="num">${esc(c.phone || '—')}</td>
          <td>${esc(c.address || '—')}</td>
          <td class="num">${fmtMoney(c.totalPurchases)}</td>
          <td class="num ${c.balance > 0 ? 'danger-text' : ''}"><strong>${fmtMoney(c.balance)}</strong></td>
          <td>
            <div class="row-actions">
              ${c.balance > 0 ? `<button class="btn btn-sm btn-primary" data-pay-cust="${esc(c.id)}">تسديد دفعة</button>` : ''}
              <button class="btn btn-sm btn-ghost" data-edit-cust="${esc(c.id)}">تعديل</button>
              <button class="btn btn-sm btn-ghost danger-text" data-del-cust="${esc(c.id)}">حذف</button>
            </div>
          </td>
        </tr>
      `).join('');
  }

  // --- Suppliers & Purchases ---
  function renderSuppliersAndPurchases() {
    $('purchasesTableBody').innerHTML = state.purchases.length === 0
      ? '<tr><td colspan="6" class="empty-state">لا توجد أوامر توريد مسجلة بعد</td></tr>'
      : state.purchases.map((po) => {
        const summary = (po.items || []).map((it) => `${it.productName} (${fmtQty(it.quantity)} ${it.unit})`).join('، ');
        return `
          <tr>
            <td class="num"><strong>${esc(po.poNumber)}</strong></td>
            <td class="num muted">${esc(po.createdAt)}</td>
            <td>${esc(po.supplierName)}</td>
            <td>${esc(summary)}</td>
            <td class="num"><strong>${fmtMoney(po.total)}</strong></td>
            <td class="muted">${esc(po.notes || '—')}</td>
          </tr>
        `;
      }).join('');

    $('suppliersTableBody').innerHTML = state.suppliers.length === 0
      ? '<tr><td colspan="6" class="empty-state">لا يوجد موردون مسجلون</td></tr>'
      : state.suppliers.map((s) => `
        <tr>
          <td><strong>${esc(s.name)}</strong></td>
          <td>${catBadge(s.specialty)}</td>
          <td class="num">${esc(s.phone || '—')}</td>
          <td>${esc(s.address || '—')}</td>
          <td class="muted">${esc(s.notes || '—')}</td>
          <td>
            <div class="row-actions">
              <button class="btn btn-sm btn-ghost" data-edit-sup="${esc(s.id)}">تعديل</button>
              <button class="btn btn-sm btn-ghost danger-text" data-del-sup="${esc(s.id)}">حذف</button>
            </div>
          </td>
        </tr>
      `).join('');
  }

  function openPurchaseModal(preselectProductId = null) {
    state.poDraftItems = [];
    $('poSupplierSelect').innerHTML = '<option value="">مورد عام</option>' + state.suppliers
      .map((s) => `<option value="${esc(s.id)}">${esc(s.name)}</option>`).join('');
    $('poProductSelect').innerHTML = state.products
      .map((p) => `<option value="${esc(p.id)}">${esc(p.name)} (${esc(p.sku)})</option>`).join('');
    $('poNotesInput').value = '';

    if (preselectProductId) {
      const p = state.products.find((x) => x.id === preselectProductId);
      if (p) {
        $('poProductSelect').value = p.id;
        $('poCostInput').value = p.costPrice;
        $('poQtyInput').value = Math.max(10, Math.ceil((p.minStock || 10) * 2));
        state.poDraftItems.push({
          productId: p.id, productName: p.name, unit: p.unit,
          quantity: Number($('poQtyInput').value), unitPrice: p.costPrice
        });
      }
    } else if (state.products.length > 0) {
      $('poCostInput').value = state.products[0].costPrice;
    }
    renderPoDraftItems();
    openModal('purchaseModal');
  }

  function renderPoDraftItems() {
    const box = $('poItemsList');
    if (state.poDraftItems.length === 0) {
      box.innerHTML = '<div class="muted" style="text-align:center;padding:8px">أضف الأصناف المراد توريدها للمخزون</div>';
      return;
    }
    box.innerHTML = state.poDraftItems.map((it, idx) => `
      <div class="po-item-row">
        <span><strong>${esc(it.productName)}</strong> — ${fmtQty(it.quantity)} ${esc(it.unit)} × ${fmtMoney(it.unitPrice)}</span>
        <button type="button" class="btn btn-sm btn-ghost danger-text" data-po-del="${idx}">حذف</button>
      </div>
    `).join('');
  }

  // --- Reports ---
  function renderReports() {
    const d = state.dashboard;
    $('reportKpis').innerHTML = `
      <div class="kpi-card">
        <span class="kpi-label">إجمالي المبيعات</span>
        <span class="kpi-value num">${fmtMoney(d.totalRevenue)}</span>
        <span class="kpi-foot">${d.activeInvoicesCount || 0} فاتورة نشطة</span>
      </div>
      <div class="kpi-card success">
        <span class="kpi-label">الربح التقديري</span>
        <span class="kpi-value num">${fmtMoney(d.estimatedProfit)}</span>
        <span class="kpi-foot">بعد خصم تكلفة البضاعة</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">قيمة المخزون بالتكلفة</span>
        <span class="kpi-value num">${fmtMoney(d.inventoryCostValue)}</span>
        <span class="kpi-foot">بسعر البيع: <span class="num">${fmtMoney(d.inventoryRetailValue)}</span></span>
      </div>
      <div class="kpi-card ${d.totalReceivables > 0 ? 'warn' : ''}">
        <span class="kpi-label">الذمم المدينة (الآجل)</span>
        <span class="kpi-value num">${fmtMoney(d.totalReceivables)}</span>
        <span class="kpi-foot">مبالغ قيد التحصيل</span>
      </div>
    `;

    const rev = d.revenueByCategory || {};
    const prof = d.profitByCategory || {};
    const cnt = d.countByCategory || {};
    $('reportDeptTableBody').innerHTML = ['BUILDING', 'SANITARY', 'ELECTRICAL'].map((cat) => `
      <tr>
        <td>${catBadge(cat)}</td>
        <td class="num">${cnt[cat] || 0}</td>
        <td class="num"><strong>${fmtMoney(rev[cat] || 0)}</strong></td>
        <td class="num">${fmtMoney(prof[cat] || 0)}</td>
      </tr>
    `).join('');

    const pay = d.paymentTotals || {};
    const maxPay = Math.max(1, ...Object.values(pay));
    $('paymentBars').innerHTML = Object.keys(PAYMENT_LABELS).map((k) => {
      const amt = pay[k] || 0;
      const pct = Math.round((amt / maxPay) * 100);
      return `
        <div class="bar-item">
          <div class="bar-meta">
            <span>${PAYMENT_LABELS[k]}</span>
            <span class="num">${fmtMoney(amt)}</span>
          </div>
          <div class="bar-track">
            <div class="bar-fill ${k === 'CASH' ? 'building' : k === 'CARD' ? 'sanitary' : k === 'TRANSFER' ? 'electrical' : 'neutral'}" style="width:${pct}%"></div>
          </div>
        </div>
      `;
    }).join('');

    const daily = d.dailySales || [];
    $('dailySalesBody').innerHTML = daily.length === 0
      ? '<tr><td colspan="5" class="empty-state">لا توجد مبيعات في هذه الفترة</td></tr>'
      : daily.map((r) => `
        <tr>
          <td class="num"><strong>${esc(r.date)}</strong></td>
          <td class="num">${r.invoicesCount}</td>
          <td class="num"><strong>${fmtMoney(r.totalSales)}</strong></td>
          <td class="num">${fmtMoney(r.collected)}</td>
          <td class="num ${r.credit > 0 ? 'danger-text' : 'muted'}">${fmtMoney(r.credit)}</td>
        </tr>
      `).join('');

    const cashiers = d.cashierSales || [];
    $('cashierSalesBody').innerHTML = cashiers.length === 0
      ? '<tr><td colspan="4" class="empty-state">لا توجد بيانات</td></tr>'
      : cashiers.map((c) => `
        <tr>
          <td><strong>${esc(c.cashier)}</strong></td>
          <td class="num">${c.invoicesCount}</td>
          <td class="num"><strong>${fmtMoney(c.totalSales)}</strong></td>
          <td class="num">${fmtMoney(c.collected)}</td>
        </tr>
      `).join('');

    const top = d.topProducts || [];
    $('topProductsBody').innerHTML = top.length === 0
      ? '<tr><td colspan="4" class="empty-state">لا توجد بيانات مبيعات بعد</td></tr>'
      : top.map((p) => `
        <tr>
          <td><strong>${esc(p.productName)}</strong></td>
          <td>${catBadge(p.category)}</td>
          <td class="num">${fmtQty(p.quantitySold)}</td>
          <td class="num"><strong>${fmtMoney(p.revenue)}</strong></td>
        </tr>
      `).join('');

    const saved = d.savedReports || [];
    $('savedReportsBody').innerHTML = saved.length === 0
      ? '<tr><td colspan="8" class="empty-state">لم يتم حفظ تقارير في الأرشيف بعد — اضغط "حفظ التقرير بالأرشيف"</td></tr>'
      : saved.map((r) => `
        <tr>
          <td><strong>${esc(r.title)}</strong></td>
          <td class="num muted">${r.fromDate || 'البداية'} ← ${r.toDate || 'الآن'}</td>
          <td class="num">${r.invoiceCount}</td>
          <td class="num"><strong>${fmtMoney(r.totalRevenue)}</strong></td>
          <td class="num">${fmtMoney(r.estimatedProfit)}</td>
          <td>${esc(r.createdBy)}</td>
          <td class="num muted">${esc(r.createdAt)}</td>
          <td><button class="btn btn-sm btn-ghost danger-text" data-del-saved-rep="${esc(r.id)}">حذف</button></td>
        </tr>
      `).join('');
  }

  // --- Users & Activity Logs ---
  function renderUsersAndLogs() {
    $('usersTableBody').innerHTML = state.users.length === 0
      ? '<tr><td colspan="7" class="empty-state">لا يوجد مستخدمون</td></tr>'
      : state.users.map((u) => `
        <tr>
          <td><strong>${esc(u.fullName)}</strong></td>
          <td class="num">${esc(u.username)}</td>
          <td><span class="badge ${u.role === 'ADMIN' ? 'badge-building' : u.role === 'STOREKEEPER' ? 'badge-sanitary' : 'badge-electrical'}">${esc(ROLE_LABELS[u.role] || u.role)}</span></td>
          <td class="num">${esc(u.phone || '—')}</td>
          <td>${u.active ? '<span class="badge badge-success">نشط</span>' : '<span class="badge badge-danger">معطّل</span>'}</td>
          <td class="num muted">${esc(u.lastLogin || 'لم يسجل بعد')}</td>
          <td>
            <div class="row-actions">
              <button class="btn btn-sm btn-ghost" data-edit-user="${esc(u.id)}">تعديل</button>
              <button class="btn btn-sm btn-ghost danger-text" data-del-user="${esc(u.id)}">حذف</button>
            </div>
          </td>
        </tr>
      `).join('');

    $('activityLogsBody').innerHTML = state.activityLogs.length === 0
      ? '<tr><td colspan="5" class="empty-state">لا توجد سجلات نشاط بعد</td></tr>'
      : state.activityLogs.map((l) => `
        <tr>
          <td class="num muted">${esc(l.createdAt)}</td>
          <td class="num"><strong>${esc(l.username)}</strong></td>
          <td><span class="badge badge-muted">${esc(l.action)}</span></td>
          <td class="muted">${esc(l.entityType)}</td>
          <td>${esc(l.details)}</td>
        </tr>
      `).join('');
  }

  function renderSettingsForm() {
    const s = state.settings;
    $('setShopName').value = s.shopName || '';
    $('setCommercialReg').value = s.commercialReg || '';
    $('setTaxNumber').value = s.taxNumber || '';
    $('setPhone').value = s.phone || '';
    $('setAddress').value = s.address || '';
    $('setCurrency').value = s.currency || 'ر.ع.';
    $('setVatRate').value = s.vatRate ?? 5;
    $('setInvoiceFooter').value = s.invoiceFooter || '';
  }

  // --- Events ---
  function bindEvents() {
    $('todayDateLabel').textContent = new Date().toLocaleDateString('ar-OM', {
      weekday: 'long', year: 'numeric', month: 'long', day: 'numeric'
    });

    const savedTheme = localStorage.getItem('shop_theme');
    if (savedTheme === 'dark') document.documentElement.setAttribute('data-theme', 'dark');
    $('themeToggleBtn').addEventListener('click', () => {
      const isDark = document.documentElement.getAttribute('data-theme') === 'dark';
      if (isDark) {
        document.documentElement.removeAttribute('data-theme');
        localStorage.setItem('shop_theme', 'light');
      } else {
        document.documentElement.setAttribute('data-theme', 'dark');
        localStorage.setItem('shop_theme', 'dark');
      }
    });

    $('mobileMenuBtn').addEventListener('click', () => $('sidebar').classList.toggle('open'));
    $('userSessionBtn').addEventListener('click', () => openModal('loginModal'));

    $('loginForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        const res = await api('/api/auth/login', {
          method: 'POST',
          body: JSON.stringify({
            username: $('loginUsername').value.trim(),
            password: $('loginPassword').value
          })
        });
        state.token = res.token;
        localStorage.setItem('shop_auth_token', res.token);
        $('loginPassword').value = '';
        closeModal('loginModal');
        await refreshAll();
        toast(`مرحباً ${res.user.fullName}`);
      } catch (err) {
        toast(err.message, 'error');
      }
    });

    $('logoutBtn').addEventListener('click', async () => {
      try { await api('/api/auth/logout', { method: 'POST' }); } catch (_) {}
      state.token = '';
      localStorage.removeItem('shop_auth_token');
      closeModal('loginModal');
      await refreshAll();
      toast('تم تسجيل الخروج');
    });

    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.addEventListener('click', () => switchView(btn.dataset.view));
    });
    $('quickNewSaleBtn').addEventListener('click', () => switchView('pos'));
    $('invoicesNewSaleBtn').addEventListener('click', () => switchView('pos'));
    $('dashGoInventoryBtn').addEventListener('click', () => switchView('inventory'));
    $('dashGoInvoicesBtn').addEventListener('click', () => switchView('invoices'));

    document.querySelectorAll('[data-close]').forEach((btn) => {
      btn.addEventListener('click', () => closeModal(btn.dataset.close));
    });
    document.querySelectorAll('.modal-backdrop').forEach((bg) => {
      bg.addEventListener('click', (e) => { if (e.target === bg) bg.hidden = true; });
    });

    // Sub-tabs
    $('invSubTabs').addEventListener('click', (e) => {
      const chip = e.target.closest('[data-sub]');
      if (!chip) return;
      const sub = chip.dataset.sub;
      $('invSubTabs').querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c === chip));
      $('invProductsPanel').hidden = sub !== 'products';
      $('invMovementsPanel').hidden = sub !== 'movements';
    });

    $('invoicesSubTabs').addEventListener('click', (e) => {
      const chip = e.target.closest('[data-sub]');
      if (!chip) return;
      const sub = chip.dataset.sub;
      $('invoicesSubTabs').querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c === chip));
      $('invoicesListPanel').hidden = sub !== 'list';
      $('paymentsListPanel').hidden = sub !== 'payments';
    });

    $('usersSubTabs').addEventListener('click', (e) => {
      const chip = e.target.closest('[data-sub]');
      if (!chip) return;
      const sub = chip.dataset.sub;
      $('usersSubTabs').querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c === chip));
      $('usersAccountsPanel').hidden = sub !== 'accounts';
      $('usersLogsPanel').hidden = sub !== 'logs';
    });

    // POS
    $('posSearchInput').addEventListener('input', renderPosCatalog);
    $('posCategoryTabs').addEventListener('click', (e) => {
      const chip = e.target.closest('[data-cat]');
      if (!chip) return;
      state.posCategory = chip.dataset.cat;
      $('posCategoryTabs').querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c === chip));
      renderPosCatalog();
    });
    $('posProductsGrid').addEventListener('click', (e) => {
      const card = e.target.closest('[data-add-cart]');
      if (card) addToCart(card.dataset.addCart);
    });
    $('posCartItems').addEventListener('click', (e) => {
      const dec = e.target.closest('[data-cart-dec]');
      const inc = e.target.closest('[data-cart-inc]');
      const del = e.target.closest('[data-cart-del]');
      if (dec) {
        const idx = Number(dec.dataset.cartDec);
        if (state.cart[idx].quantity > 1) state.cart[idx].quantity -= 1;
        else state.cart.splice(idx, 1);
        renderCart();
      } else if (inc) {
        const idx = Number(inc.dataset.cartInc);
        if (state.cart[idx].quantity + 1 <= state.cart[idx].maxStock) {
          state.cart[idx].quantity += 1;
          renderCart();
        } else toast('تجاوزت الكمية المتوفرة في المخزون', 'error');
      } else if (del) {
        state.cart.splice(Number(del.dataset.cartDel), 1);
        renderCart();
      }
    });
    $('posCartItems').addEventListener('change', (e) => {
      const inp = e.target.closest('[data-cart-qty]');
      if (!inp) return;
      const idx = Number(inp.dataset.cartQty);
      const val = parseFloat(inp.value) || 1;
      state.cart[idx].quantity = Math.max(0.1, Math.min(state.cart[idx].maxStock, val));
      renderCart();
    });
    $('posDiscountInput').addEventListener('input', updateCartTotals);
    $('clearCartBtn').addEventListener('click', () => { state.cart = []; renderCart(); });
    $('posPaymentPills').addEventListener('click', (e) => {
      const pill = e.target.closest('[data-method]');
      if (!pill) return;
      state.posPayment = pill.dataset.method;
      $('posPaymentPills').querySelectorAll('.pay-pill').forEach((p) => p.classList.toggle('active', p === pill));
      $('posPaidRow').hidden = state.posPayment !== 'CREDIT';
    });
    $('checkoutBtn').addEventListener('click', checkoutPos);

    // Inventory
    $('invSearchInput').addEventListener('input', renderInventory);
    $('invCategoryFilter').addEventListener('change', renderInventory);
    $('invStockFilter').addEventListener('change', renderInventory);
    $('addProductBtn').addEventListener('click', () => openProductModal(null));

    $('productForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const id = $('prodId').value;
      const payload = {
        sku: $('prodSku').value.trim(), category: $('prodCategory').value, name: $('prodName').value.trim(),
        unit: $('prodUnit').value.trim(), location: $('prodLocation').value.trim(),
        costPrice: parseFloat($('prodCost').value) || 0, sellPrice: parseFloat($('prodSell').value) || 0,
        quantity: parseFloat($('prodQty').value) || 0, minStock: parseFloat($('prodMinStock').value) || 0,
        supplier: $('prodSupplier').value.trim(), notes: $('prodNotes').value.trim()
      };
      try {
        if (id) {
          await api(`/api/products/${id}`, { method: 'PUT', body: JSON.stringify(payload) });
          toast('تم تحديث بيانات الصنف');
        } else {
          await api('/api/products', { method: 'POST', body: JSON.stringify(payload) });
          toast('تمت إضافة الصنف للمخزون');
        }
        closeModal('productModal');
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    $('adjustForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await api('/api/products/adjust', {
          method: 'POST',
          body: JSON.stringify({ id: $('adjProdId').value, delta: parseFloat($('adjDelta').value) || 0 })
        });
        closeModal('adjustModal');
        toast('تم تعديل رصيد المخزون وتسجيل الحركة');
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    // Reports filter & archive save
    $('applyReportFilterBtn').addEventListener('click', async () => {
      state.reportFrom = $('repFromDate').value;
      state.reportTo = $('repToDate').value;
      await refreshAll();
      toast('تم تحديث التقرير حسب الفترة المحددة');
    });
    $('resetReportFilterBtn').addEventListener('click', async () => {
      $('repFromDate').value = '';
      $('repToDate').value = '';
      state.reportFrom = '';
      state.reportTo = '';
      await refreshAll();
    });
    $('saveReportBtn').addEventListener('click', async () => {
      const title = prompt('أدخل عنواناً للتقرير المحفوظ في الأرشيف:', `تقرير مبيعات ${new Date().toISOString().slice(0, 10)}`);
      if (title === null) return;
      try {
        await api('/api/reports/save', {
          method: 'POST',
          body: JSON.stringify({ title, from: state.reportFrom, to: state.reportTo })
        });
        toast('تم حفظ التقرير في أرشيف قاعدة البيانات');
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    // Users add/edit
    $('addUserBtn').addEventListener('click', () => {
      $('userModalTitle').textContent = 'إضافة مستخدم جديد';
      $('userForm').reset();
      $('usrId').value = '';
      $('usrUsername').disabled = false;
      $('usrPassword').required = true;
      $('usrPasswordHint').textContent = '(مطلوبة)';
      openModal('userModal');
    });
    $('userForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const id = $('usrId').value;
      const payload = {
        fullName: $('usrFullName').value.trim(),
        username: $('usrUsername').value.trim(),
        role: $('usrRole').value,
        phone: $('usrPhone').value.trim(),
        active: $('usrActive').value === 'true',
        password: $('usrPassword').value
      };
      try {
        if (id) {
          await api(`/api/users/${id}`, { method: 'PUT', body: JSON.stringify(payload) });
          toast('تم تحديث بيانات المستخدم');
        } else {
          await api('/api/users', { method: 'POST', body: JSON.stringify(payload) });
          toast('تمت إضافة المستخدم بنجاح');
        }
        closeModal('userModal');
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    // Global delegated actions
    document.body.addEventListener('click', async (e) => {
      const quickRestock = e.target.closest('[data-quick-restock]');
      if (quickRestock) { openPurchaseModal(quickRestock.dataset.quickRestock); return; }

      const viewInv = e.target.closest('[data-view-invoice]');
      if (viewInv) {
        const inv = state.invoices.find((x) => x.id === viewInv.dataset.viewInvoice);
        if (inv) openInvoicePreview(inv);
        return;
      }

      const payInv = e.target.closest('[data-pay-invoice]');
      if (payInv) {
        const inv = state.invoices.find((x) => x.id === payInv.dataset.payInvoice);
        if (!inv) return;
        $('paymentModalTitle').textContent = `تحصيل فاتورة ${inv.invoiceNumber}`;
        $('payTargetType').value = 'invoice';
        $('payTargetId').value = inv.id;
        $('paySummaryLabel').textContent = `العميل: ${inv.customerName} — المتبقي: ${fmtMoney(inv.remainingAmount)}`;
        $('payAmountInput').value = inv.remainingAmount;
        openModal('paymentModal');
        return;
      }

      const voidInv = e.target.closest('[data-void-invoice]');
      if (voidInv) {
        if (!confirm('هل تريد إلغاء هذه الفاتورة وإعادة الأصناف إلى المخزون؟')) return;
        try {
          await api(`/api/invoices/${voidInv.dataset.voidInvoice}/void`, { method: 'POST' });
          toast('تم إلغاء الفاتورة وإرجاع الكميات للمخزون');
          await refreshAll();
        } catch (err) { toast(err.message, 'error'); }
        return;
      }

      const editProd = e.target.closest('[data-edit-prod]');
      if (editProd) {
        const p = state.products.find((x) => x.id === editProd.dataset.editProd);
        if (p) openProductModal(p);
        return;
      }

      const adjProd = e.target.closest('[data-adjust-prod]');
      if (adjProd) {
        const p = state.products.find((x) => x.id === adjProd.dataset.adjustProd);
        if (!p) return;
        $('adjProdId').value = p.id;
        $('adjProdLabel').textContent = `${p.name} — الرصيد الحالي: ${fmtQty(p.quantity)} ${p.unit}`;
        $('adjDelta').value = '';
        openModal('adjustModal');
        return;
      }

      const delProd = e.target.closest('[data-del-prod]');
      if (delProd) {
        if (!confirm('تأكيد حذف هذا الصنف من المخزون؟')) return;
        try {
          await api(`/api/products/${delProd.dataset.delProd}`, { method: 'DELETE' });
          toast('تم حذف الصنف');
          await refreshAll();
        } catch (err) { toast(err.message, 'error'); }
        return;
      }

      const payCust = e.target.closest('[data-pay-cust]');
      if (payCust) {
        const c = state.customers.find((x) => x.id === payCust.dataset.payCust);
        if (!c) return;
        $('paymentModalTitle').textContent = `تسديد دفعة — ${c.name}`;
        $('payTargetType').value = 'customer';
        $('payTargetId').value = c.id;
        $('paySummaryLabel').textContent = `الرصيد الآجل الحالي: ${fmtMoney(c.balance)}`;
        $('payAmountInput').value = c.balance;
        openModal('paymentModal');
        return;
      }

      const editCust = e.target.closest('[data-edit-cust]');
      if (editCust) {
        const c = state.customers.find((x) => x.id === editCust.dataset.editCust);
        if (!c) return;
        $('customerModalTitle').textContent = 'تعديل بيانات العميل';
        $('custId').value = c.id; $('custName').value = c.name; $('custType').value = c.type;
        $('custPhone').value = c.phone; $('custAddress').value = c.address; $('custNotes').value = c.notes;
        openModal('customerModal');
        return;
      }

      const delCust = e.target.closest('[data-del-cust]');
      if (delCust) {
        if (!confirm('تأكيد حذف العميل؟')) return;
        try { await api(`/api/customers/${delCust.dataset.delCust}`, { method: 'DELETE' }); toast('تم حذف العميل'); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const editSup = e.target.closest('[data-edit-sup]');
      if (editSup) {
        const s = state.suppliers.find((x) => x.id === editSup.dataset.editSup);
        if (!s) return;
        $('supplierModalTitle').textContent = 'تعديل بيانات المورد';
        $('supId').value = s.id; $('supName').value = s.name; $('supSpecialty').value = s.specialty;
        $('supPhone').value = s.phone; $('supAddress').value = s.address; $('supNotes').value = s.notes;
        openModal('supplierModal');
        return;
      }

      const delSup = e.target.closest('[data-del-sup]');
      if (delSup) {
        if (!confirm('تأكيد حذف المورد؟')) return;
        try { await api(`/api/suppliers/${delSup.dataset.delSup}`, { method: 'DELETE' }); toast('تم حذف المورد'); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const editUsr = e.target.closest('[data-edit-user]');
      if (editUsr) {
        const u = state.users.find((x) => x.id === editUsr.dataset.editUser);
        if (!u) return;
        $('userModalTitle').textContent = 'تعديل بيانات المستخدم';
        $('usrId').value = u.id;
        $('usrFullName').value = u.fullName;
        $('usrUsername').value = u.username;
        $('usrUsername').disabled = true;
        $('usrRole').value = u.role;
        $('usrPhone').value = u.phone;
        $('usrActive').value = String(u.active);
        $('usrPassword').value = '';
        $('usrPassword').required = false;
        $('usrPasswordHint').textContent = '(اتركها فارغة لعدم التغيير)';
        openModal('userModal');
        return;
      }

      const delUsr = e.target.closest('[data-del-user]');
      if (delUsr) {
        if (!confirm('تأكيد حذف حساب المستخدم؟')) return;
        try { await api(`/api/users/${delUsr.dataset.delUser}`, { method: 'DELETE' }); toast('تم حذف المستخدم'); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const delRep = e.target.closest('[data-del-saved-rep]');
      if (delRep) {
        if (!confirm('حذف هذا التقرير من الأرشيف؟')) return;
        try { await api(`/api/reports/saved/${delRep.dataset.delSavedRep}`, { method: 'DELETE' }); toast('تم حذف التقرير'); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const poDel = e.target.closest('[data-po-del]');
      if (poDel) { state.poDraftItems.splice(Number(poDel.dataset.poDel), 1); renderPoDraftItems(); }
    });

    $('invoicesSearchInput').addEventListener('input', renderInvoices);
    $('invoicesStatusFilter').addEventListener('change', renderInvoices);
    $('doPrintInvoiceBtn').addEventListener('click', () => window.print());
    $('printReportBtn').addEventListener('click', () => window.print());

    $('customersSearchInput').addEventListener('input', renderCustomers);
    $('customersTypeFilter').addEventListener('change', renderCustomers);
    $('addCustomerBtn').addEventListener('click', () => {
      $('customerModalTitle').textContent = 'إضافة عميل / مقاول';
      $('customerForm').reset(); $('custId').value = ''; openModal('customerModal');
    });
    $('customerForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const id = $('custId').value;
      const payload = {
        name: $('custName').value.trim(), type: $('custType').value,
        phone: $('custPhone').value.trim(), address: $('custAddress').value.trim(), notes: $('custNotes').value.trim()
      };
      try {
        if (id) { await api(`/api/customers/${id}`, { method: 'PUT', body: JSON.stringify(payload) }); toast('تم تحديث بيانات العميل'); }
        else { await api('/api/customers', { method: 'POST', body: JSON.stringify(payload) }); toast('تمت إضافة العميل بنجاح'); }
        closeModal('customerModal'); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    $('paymentForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const type = $('payTargetType').value;
      const id = $('payTargetId').value;
      const amount = parseFloat($('payAmountInput').value) || 0;
      const url = type === 'invoice' ? '/api/invoices/pay' : '/api/customers/pay';
      try {
        await api(url, { method: 'POST', body: JSON.stringify({ id, amount }) });
        closeModal('paymentModal'); toast('تم تسجيل الدفعة بنجاح'); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    $('supSubTabs').addEventListener('click', (e) => {
      const chip = e.target.closest('[data-sub]');
      if (!chip) return;
      const sub = chip.dataset.sub;
      $('supSubTabs').querySelectorAll('.chip').forEach((c) => c.classList.toggle('active', c === chip));
      $('purchasesPanel').hidden = sub !== 'purchases';
      $('suppliersPanel').hidden = sub !== 'suppliers';
    });
    $('addSupplierBtn').addEventListener('click', () => {
      $('supplierModalTitle').textContent = 'إضافة مورد جديد';
      $('supplierForm').reset(); $('supId').value = ''; openModal('supplierModal');
    });
    $('supplierForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const id = $('supId').value;
      const payload = {
        name: $('supName').value.trim(), specialty: $('supSpecialty').value,
        phone: $('supPhone').value.trim(), address: $('supAddress').value.trim(), notes: $('supNotes').value.trim()
      };
      try {
        if (id) { await api(`/api/suppliers/${id}`, { method: 'PUT', body: JSON.stringify(payload) }); toast('تم تحديث بيانات المورد'); }
        else { await api('/api/suppliers', { method: 'POST', body: JSON.stringify(payload) }); toast('تمت إضافة المورد'); }
        closeModal('supplierModal'); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    $('newPurchaseBtn').addEventListener('click', () => openPurchaseModal(null));
    $('poProductSelect').addEventListener('change', () => {
      const p = state.products.find((x) => x.id === $('poProductSelect').value);
      if (p) $('poCostInput').value = p.costPrice;
    });
    $('poAddItemBtn').addEventListener('click', () => {
      const p = state.products.find((x) => x.id === $('poProductSelect').value);
      if (!p) return;
      const qty = parseFloat($('poQtyInput').value) || 0;
      const cost = parseFloat($('poCostInput').value) || p.costPrice;
      if (qty <= 0) return;
      state.poDraftItems.push({ productId: p.id, productName: p.name, unit: p.unit, quantity: qty, unitPrice: cost });
      renderPoDraftItems();
    });
    $('purchaseForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      if (state.poDraftItems.length === 0) { toast('أضف صنفاً واحداً على الأقل لأمر التوريد', 'error'); return; }
      try {
        const po = await api('/api/purchases', {
          method: 'POST',
          body: JSON.stringify({ supplierId: $('poSupplierSelect').value, notes: $('poNotesInput').value.trim(), items: state.poDraftItems })
        });
        closeModal('purchaseModal'); toast(`تم استلام أمر الشراء ${po.poNumber} وتحديث المخزون`); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    $('settingsForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await api('/api/settings', {
          method: 'PUT',
          body: JSON.stringify({
            shopName: $('setShopName').value.trim(), commercialReg: $('setCommercialReg').value.trim(),
            taxNumber: $('setTaxNumber').value.trim(), phone: $('setPhone').value.trim(),
            address: $('setAddress').value.trim(), currency: $('setCurrency').value.trim() || 'ر.ع.',
            vatRate: parseFloat($('setVatRate').value) || 0, invoiceFooter: $('setInvoiceFooter').value.trim()
          })
        });
        toast('تم حفظ إعدادات المحل'); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });
  }

  bindEvents();
  refreshAll().catch((err) => {
    console.error(err);
    toast(err.message || 'تعذر تحميل البيانات من الخادم', 'error');
  });
})();
