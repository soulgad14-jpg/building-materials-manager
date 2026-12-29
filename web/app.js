(() => {
  'use strict';

  const t = (key, vars) => (window.I18N ? window.I18N.t(key, vars) : key);

  const MOVEMENT_CLS = {
    SALE_OUT: 'badge-danger',
    PURCHASE_IN: 'badge-success',
    ADJUST: 'badge-warning',
    RETURN_IN: 'badge-sanitary'
  };

  const state = {
    activeView: 'dashboard',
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

  const L = (text) => (window.I18N ? window.I18N.localizeText(text) : (text || ''));
  const U = (unit) => (window.I18N ? window.I18N.localizeUnit(unit) : (unit || ''));

  function fmtMoney(val) {
    const n = Number(val || 0);
    const cur = window.I18N ? window.I18N.localizeCurrency(state.settings.currency) : (state.settings.currency || 'OMR');
    return `${n.toFixed(3)} ${cur}`;
  }

  function fmtQty(val) {
    const n = Number(val || 0);
    return Number.isInteger(n) ? String(n) : n.toFixed(2).replace(/\.?0+$/, '');
  }

  function catLabel(cat) {
    if (cat === 'ALL') return t('cat_ALL_SUP');
    return t(`cat_${cat}`);
  }

  function payLabel(method) { return t(`pay_${method}`); }
  function statusLabel(status) { return t(`status_${status}`); }
  function custTypeLabel(type) { return t(`cust_${type}`); }
  function roleLabel(role) { return t(`role_${role}`); }
  function movLabel(type) { return t(`mov_${type}`); }

  function catBadge(cat) {
    const cls = cat === 'SANITARY' ? 'badge-sanitary' : cat === 'ELECTRICAL' ? 'badge-electrical' : 'badge-building';
    return `<span class="badge ${cls}">${esc(catLabel(cat))}</span>`;
  }

  function statusBadge(status) {
    const cls = status === 'PAID' ? 'badge-success'
      : status === 'PARTIAL' ? 'badge-warning'
      : status === 'CREDIT' ? 'badge-danger'
      : 'badge-muted';
    return `<span class="badge ${cls}">${esc(statusLabel(status))}</span>`;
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
      throw new Error(data.error || t('err_generic'));
    }
    return data;
  }

  function updateHeaderAndDate() {
    $('todayDateLabel').textContent = new Date().toLocaleDateString(window.I18N.getLocale(), {
      weekday: 'long', year: 'numeric', month: 'long', day: 'numeric'
    });
    $('pageTitle').textContent = t(`view_${state.activeView}_title`);
    $('pageSubtitle').textContent = t(`view_${state.activeView}_sub`);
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
    window.I18N.applyDomTranslations();
    updateHeaderAndDate();

    $('sidebarShopName').textContent = L(state.settings.shopName) || t('default_shop_name');
    $('cartVatRateLabel').textContent = state.settings.vatRate ?? 5;

    if (state.currentUser) {
      $('currentUserLabel').textContent = `${L(state.currentUser.fullName)} (${roleLabel(state.currentUser.role)})`;
      $('logoutBtn').hidden = false;
    } else {
      $('currentUserLabel').textContent = t('btn_login');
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
    state.activeView = viewName;
    document.querySelectorAll('.nav-item').forEach((b) => {
      b.classList.toggle('active', b.dataset.view === viewName);
    });
    document.querySelectorAll('.view').forEach((s) => {
      s.classList.toggle('active', s.id === `view-${viewName}`);
    });
    updateHeaderAndDate();
    $('sidebar').classList.remove('open');
  }

  function openModal(id) { $(id).hidden = false; }
  function closeModal(id) { $(id).hidden = true; }

  const KPI_ICONS = {
    sales: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M12 2v20M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6"/></svg>',
    revenue: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2"><polyline points="23 6 13.5 15.5 8.5 10.5 1 18"/><polyline points="17 6 23 6 23 12"/></svg>',
    credit: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="2" y="5" width="20" height="14" rx="2"/><line x1="2" y1="10" x2="22" y2="10"/></svg>',
    stock: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"/></svg>',
    cash: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="2" y="6" width="20" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6 12h.01M18 12h.01"/></svg>',
    bank: '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M3 10h18M5 10v8M9 10v8M15 10v8M19 10v8M2 18h20M12 2L2 7v3h20V7l-10-5z"/></svg>'
  };

  // --- Dashboard ---
  function renderDashboard() {
    const d = state.dashboard;
    $('dashboardKpis').innerHTML = `
      <div class="kpi-card" data-tilt data-nav-action="invoices-all" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_today_sales'))}</span>
          <span class="kpi-icon-3d">${KPI_ICONS.sales}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.todaySales)}</span>
        <span class="kpi-foot">${esc(t('kpi_today_count', { n: d.todayInvoicesCount || 0 }))}</span>
      </div>
      <div class="kpi-card success" data-tilt data-nav-action="reports" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_total_rev'))}</span>
          <span class="kpi-icon-3d success">${KPI_ICONS.revenue}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.totalRevenue)}</span>
        <span class="kpi-foot">${esc(t('kpi_est_profit'))} <span class="num">${fmtMoney(d.estimatedProfit)}</span></span>
      </div>
      <div class="kpi-card ${d.totalReceivables > 0 ? 'warn' : ''}" data-tilt data-nav-action="customers-debt" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_receivables'))}</span>
          <span class="kpi-icon-3d warn">${KPI_ICONS.credit}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.totalReceivables)}</span>
        <span class="kpi-foot">${esc(t('kpi_receivables_sub'))}</span>
      </div>
      <div class="kpi-card ${d.lowStockCount > 0 ? 'danger' : ''}" data-tilt data-nav-action="inventory-low" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_low_stock'))}</span>
          <span class="kpi-icon-3d ${d.lowStockCount > 0 ? 'danger' : 'sanitary'}">${KPI_ICONS.stock}</span>
        </div>
        <span class="kpi-value num">${d.lowStockCount || 0}</span>
        <span class="kpi-foot">${esc(t('kpi_of_total_items', { n: d.totalProducts || 0 }))}</span>
      </div>
    `;

    const rev = d.revenueByCategory || {};
    const maxRev = Math.max(1, rev.BUILDING || 0, rev.SANITARY || 0, rev.ELECTRICAL || 0);
    const cats = [
      { key: 'BUILDING', cls: 'building' },
      { key: 'SANITARY', cls: 'sanitary' },
      { key: 'ELECTRICAL', cls: 'electrical' }
    ];
    $('categoryBars').innerHTML = cats.map((c) => {
      const amount = rev[c.key] || 0;
      const pct = Math.round((amount / maxRev) * 100);
      return `
        <div class="bar-item" data-nav-action="inventory-cat-${c.key}" role="button" tabindex="0">
          <div class="bar-meta">
            <span>${esc(catLabel(c.key))}</span>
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
      ? `<div class="empty-state">${esc(t('low_stock_safe'))}</div>`
      : low.map((p) => `
        <div class="alert-row">
          <div class="alert-info">
            <span class="alert-title">${esc(L(p.name))}</span>
            <span class="alert-sub">${esc(p.sku)} · ${esc(t('remaining_label'))} <strong>${fmtQty(p.quantity)} ${esc(U(p.unit))}</strong> (${esc(t('min_label'))} ${fmtQty(p.minStock)})</span>
          </div>
          <button class="btn btn-sm btn-outline" data-quick-restock="${esc(p.id)}">${esc(t('btn_quick_restock'))}</button>
        </div>
      `).join('');

    const recent = d.recentInvoices || [];
    $('recentInvoicesBody').innerHTML = recent.length === 0
      ? `<tr><td colspan="7" class="empty-state">${esc(t('empty_invoices'))}</td></tr>`
      : recent.map((inv) => `
        <tr>
          <td><strong class="num">${esc(inv.invoiceNumber)}</strong></td>
          <td class="num muted">${esc(inv.createdAt)}</td>
          <td>${esc(L(inv.customerName))}</td>
          <td>${esc(payLabel(inv.paymentMethod))}</td>
          <td class="num"><strong>${fmtMoney(inv.total)}</strong></td>
          <td>${statusBadge(inv.status)}</td>
          <td><button class="btn btn-sm btn-outline" data-view-invoice="${esc(inv.id)}">${esc(t('btn_view_print'))}</button></td>
        </tr>
      `).join('');
  }

  // --- POS ---
  function renderPosCatalog() {
    const q = ($('posSearchInput').value || '').trim().toLowerCase();
    const list = state.products.filter((p) => {
      if (state.posCategory !== 'ALL' && p.category !== state.posCategory) return false;
      if (q && !`${p.name} ${L(p.name)} ${p.sku}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('posProductsGrid').innerHTML = list.length === 0
      ? `<div class="empty-state">${esc(t('pos_no_match'))}</div>`
      : list.map((p) => `
        <button type="button" class="pos-item-card" data-tilt data-add-cart="${esc(p.id)}" ${p.quantity <= 0 ? 'disabled' : ''}>
          <div class="pos-item-top">
            ${catBadge(p.category)}
            <span class="muted num">${esc(p.sku)}</span>
          </div>
          <div class="pos-item-name">${esc(L(p.name))}</div>
          <div class="pos-item-foot">
            <span class="pos-price num">${fmtMoney(p.sellPrice)}</span>
            <span class="pos-stock">${p.quantity <= 0 ? esc(t('stock_out')) : `${fmtQty(p.quantity)} ${esc(U(p.unit))}`}</span>
          </div>
        </button>
      `).join('');
  }

  function renderPosCustomers() {
    const sel = $('posCustomerSelect');
    const prev = sel.value;
    sel.innerHTML = `<option value="">${esc(t('pos_walkin'))}</option>` + state.customers.map((c) => {
      const bal = c.balance > 0 ? ` — ${t('th_credit')}: ${fmtMoney(c.balance)}` : '';
      return `<option value="${esc(c.id)}">${esc(L(c.name))} (${esc(custTypeLabel(c.type))})${esc(bal)}</option>`;
    }).join('');
    if (prev) sel.value = prev;
  }

  function addToCart(productId) {
    const p = state.products.find((x) => x.id === productId);
    if (!p || p.quantity <= 0) return;
    const existing = state.cart.find((c) => c.productId === productId);
    if (existing) {
      if (existing.quantity + 1 > p.quantity) {
        toast(t('err_max_stock', { q: fmtQty(p.quantity), u: U(p.unit) }), 'error');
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
      box.innerHTML = `<div class="empty-state">${esc(t('pos_cart_empty'))}</div>`;
    } else {
      box.innerHTML = state.cart.map((item, idx) => `
        <div class="cart-line">
          <div>
            <div class="cart-line-title">${esc(L(item.productName))}</div>
            <div class="muted">${fmtMoney(item.unitPrice)} / ${esc(U(item.unit))}</div>
            <div class="cart-line-controls">
              <button type="button" class="qty-btn" data-cart-dec="${idx}">-</button>
              <input type="number" class="qty-input" data-cart-qty="${idx}" min="0.1" step="0.5" max="${item.maxStock}" value="${item.quantity}">
              <button type="button" class="qty-btn" data-cart-inc="${idx}">+</button>
              <button type="button" class="btn btn-sm btn-ghost danger-text" data-cart-del="${idx}">${esc(t('act_delete'))}</button>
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
      toast(t('err_empty_cart'), 'error');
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
      toast(t('msg_inv_created', { n: created.invoiceNumber }));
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
      if (q && !`${p.name} ${L(p.name)} ${p.sku} ${p.supplier} ${L(p.supplier)} ${p.location}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('inventoryTableBody').innerHTML = list.length === 0
      ? `<tr><td colspan="9" class="empty-state">${esc(t('empty_products'))}</td></tr>`
      : list.map((p) => {
        const stockBadge = p.quantity <= 0
          ? `<span class="badge badge-danger">${esc(t('stock_out'))}</span>`
          : p.quantity <= p.minStock
          ? `<span class="badge badge-warning">${esc(t('stock_low'))}</span>`
          : `<span class="badge badge-success">${esc(t('stock_in'))}</span>`;
        return `
          <tr>
            <td class="num"><strong>${esc(p.sku)}</strong></td>
            <td>
              <div><strong>${esc(L(p.name))}</strong></div>
              <div class="muted">${esc(L(p.location) || '—')} ${p.supplier ? `· ${esc(L(p.supplier))}` : ''}</div>
            </td>
            <td>${catBadge(p.category)}</td>
            <td>${esc(U(p.unit))}</td>
            <td class="num muted">${fmtMoney(p.costPrice)}</td>
            <td class="num"><strong>${fmtMoney(p.sellPrice)}</strong></td>
            <td class="num"><strong>${fmtQty(p.quantity)}</strong> <span class="muted">/ ${esc(t('min_label'))} ${fmtQty(p.minStock)}</span></td>
            <td>${stockBadge}</td>
            <td>
              <div class="row-actions">
                <button class="btn btn-sm btn-outline" data-adjust-prod="${esc(p.id)}">${esc(t('act_adjust'))}</button>
                <button class="btn btn-sm btn-ghost" data-edit-prod="${esc(p.id)}">${esc(t('act_edit'))}</button>
                <button class="btn btn-sm btn-ghost danger-text" data-del-prod="${esc(p.id)}">${esc(t('act_delete'))}</button>
              </div>
            </td>
          </tr>
        `;
      }).join('');

    $('supplierSuggestions').innerHTML = state.suppliers
      .map((s) => `<option value="${esc(L(s.name))}">`)
      .join('');
  }

  function renderStockMovements() {
    $('stockMovementsBody').innerHTML = state.stockMovements.length === 0
      ? `<tr><td colspan="8" class="empty-state">${esc(t('empty_movements'))}</td></tr>`
      : state.stockMovements.map((m) => {
        const cls = MOVEMENT_CLS[m.movementType] || 'badge-muted';
        const sign = m.quantityChange > 0 ? '+' : '';
        return `
          <tr>
            <td class="num muted">${esc(m.createdAt)}</td>
            <td><strong>${esc(L(m.productName))}</strong></td>
            <td><span class="badge ${cls}">${esc(movLabel(m.movementType))}</span></td>
            <td class="num ${m.quantityChange < 0 ? 'danger-text' : ''}"><strong>${sign}${fmtQty(m.quantityChange)}</strong></td>
            <td class="num">${fmtQty(m.quantityAfter)}</td>
            <td class="num muted">${esc(m.referenceId || '—')}</td>
            <td>${esc(L(m.userName) || '—')}</td>
            <td class="muted">${esc(L(m.notes) || '—')}</td>
          </tr>
        `;
      }).join('');
  }

  function openProductModal(product = null) {
    $('productModalTitle').textContent = product ? t('modal_prod_edit') : t('modal_prod_add');
    $('prodId').value = product ? product.id : '';
    $('prodSku').value = product ? product.sku : '';
    $('prodCategory').value = product ? product.category : 'BUILDING';
    $('prodName').value = product ? product.name : '';
    $('prodUnit').value = product ? product.unit : t('unit_default');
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
      if (q && !`${inv.invoiceNumber} ${inv.customerName} ${L(inv.customerName)} ${inv.customerPhone} ${inv.createdBy} ${L(inv.createdBy)}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('invoicesTableBody').innerHTML = list.length === 0
      ? `<tr><td colspan="10" class="empty-state">${esc(t('empty_invoices'))}</td></tr>`
      : list.map((inv) => `
        <tr>
          <td class="num"><strong>${esc(inv.invoiceNumber)}</strong></td>
          <td class="num muted">${esc(inv.createdAt)}</td>
          <td>${esc(L(inv.customerName))}</td>
          <td class="muted">${esc(L(inv.createdBy) || '—')}</td>
          <td>${esc(payLabel(inv.paymentMethod))}</td>
          <td class="num"><strong>${fmtMoney(inv.total)}</strong></td>
          <td class="num">${fmtMoney(inv.paidAmount)}</td>
          <td class="num ${inv.remainingAmount > 0 ? 'danger-text' : 'muted'}">${fmtMoney(inv.remainingAmount)}</td>
          <td>${statusBadge(inv.status)}</td>
          <td>
            <div class="row-actions">
              <button class="btn btn-sm btn-outline" data-view-invoice="${esc(inv.id)}">${esc(t('act_print'))}</button>
              ${inv.remainingAmount > 0 && inv.status !== 'VOIDED'
                ? `<button class="btn btn-sm btn-primary" data-pay-invoice="${esc(inv.id)}">${esc(t('act_collect'))}</button>` : ''}
              ${inv.status !== 'VOIDED'
                ? `<button class="btn btn-sm btn-ghost danger-text" data-void-invoice="${esc(inv.id)}">${esc(t('act_void'))}</button>` : ''}
            </div>
          </td>
        </tr>
      `).join('');
  }

  function renderPayments() {
    $('paymentsTableBody').innerHTML = state.payments.length === 0
      ? `<tr><td colspan="7" class="empty-state">${esc(t('empty_payments'))}</td></tr>`
      : state.payments.map((p) => `
        <tr>
          <td class="num muted">${esc(p.createdAt)}</td>
          <td class="num"><strong>${esc(p.invoiceNumber)}</strong></td>
          <td>${esc(L(p.customerName))}</td>
          <td class="num"><strong>${fmtMoney(p.amount)}</strong></td>
          <td>${esc(payLabel(p.paymentMethod))}</td>
          <td>${esc(L(p.receivedBy) || '—')}</td>
          <td class="muted">${esc(L(p.notes) || '—')}</td>
        </tr>
      `).join('');
  }

  function openInvoicePreview(inv) {
    const s = state.settings;
    const rows = (inv.items || []).map((it, idx) => `
      <tr>
        <td class="num">${idx + 1}</td>
        <td>${esc(L(it.productName))} <span style="color:#66707a;font-size:0.8em">(${esc(it.sku)})</span></td>
        <td>${esc(catLabel(it.category))}</td>
        <td class="num">${fmtQty(it.quantity)} ${esc(U(it.unit))}</td>
        <td class="num">${fmtMoney(it.unitPrice)}</td>
        <td class="num"><strong>${fmtMoney(it.lineTotal)}</strong></td>
      </tr>
    `).join('');

    $('printableInvoiceArea').innerHTML = `
      <div class="inv-head">
        <div>
          <h2 class="inv-shop-title">${esc(L(s.shopName))}</h2>
          <div>${esc(t('lbl_cr'))}: <span class="num">${esc(s.commercialReg || '—')}</span> · ${esc(t('lbl_tax_no'))}: <span class="num">${esc(s.taxNumber || '—')}</span></div>
          <div>${esc(L(s.address) || '')} · ${esc(t('th_phone'))}: <span class="num">${esc(s.phone || '')}</span></div>
        </div>
        <div class="inv-meta-box">
          <div><strong>${esc(t('inv_tax_heading'))}</strong></div>
          <div>${esc(t('th_inv_no'))}: <strong class="num">${esc(inv.invoiceNumber)}</strong></div>
          <div>${esc(t('th_date'))}: <span class="num">${esc(inv.createdAt)}</span></div>
          <div>${esc(t('th_cashier'))}: ${esc(L(inv.createdBy) || '—')}</div>
        </div>
      </div>

      <div class="inv-customer-strip">
        <div><strong>${esc(t('th_customer'))}:</strong> ${esc(L(inv.customerName))}</div>
        <div><strong>${esc(t('th_phone'))}:</strong> <span class="num">${esc(inv.customerPhone || '—')}</span></div>
        <div><strong>${esc(t('th_pay_method'))}:</strong> ${esc(payLabel(inv.paymentMethod))}</div>
      </div>

      <table class="inv-table">
        <thead>
          <tr>
            <th>#</th>
            <th>${esc(t('th_product'))}</th>
            <th>${esc(t('th_dept'))}</th>
            <th>${esc(t('th_qty'))}</th>
            <th>${esc(t('th_unit_price'))}</th>
            <th>${esc(t('th_total'))}</th>
          </tr>
        </thead>
        <tbody>${rows}</tbody>
      </table>

      <div class="inv-totals">
        <div class="inv-totals-row"><span>${esc(t('pos_subtotal'))}:</span><span class="num">${fmtMoney(inv.subtotal)}</span></div>
        ${inv.discount > 0 ? `<div class="inv-totals-row"><span>${esc(t('pos_discount'))}:</span><span class="num">-${fmtMoney(inv.discount)}</span></div>` : ''}
        <div class="inv-totals-row"><span>${esc(t('pos_vat'))} (${inv.taxRate}%):</span><span class="num">${fmtMoney(inv.taxAmount)}</span></div>
        <div class="inv-totals-row inv-totals-grand"><span>${esc(t('inv_final_total'))}</span><span class="num">${fmtMoney(inv.total)}</span></div>
        <div class="inv-totals-row"><span>${esc(t('th_paid'))}:</span><span class="num">${fmtMoney(inv.paidAmount)}</span></div>
        ${inv.remainingAmount > 0 ? `<div class="inv-totals-row" style="color:#b82d25;font-weight:700"><span>${esc(t('inv_remaining_credit'))}</span><span class="num">${fmtMoney(inv.remainingAmount)}</span></div>` : ''}
      </div>

      ${inv.notes ? `<div style="margin-top:14px;font-size:0.88rem"><strong>${esc(t('th_notes'))}:</strong> ${esc(L(inv.notes))}</div>` : ''}
      <div class="inv-footer">${esc(L(s.invoiceFooter) || '')}</div>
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
      if (q && !`${c.name} ${L(c.name)} ${c.phone} ${c.address} ${L(c.address)}`.toLowerCase().includes(q)) return false;
      return true;
    });

    $('customersTableBody').innerHTML = list.length === 0
      ? `<tr><td colspan="7" class="empty-state">${esc(t('empty_customers'))}</td></tr>`
      : list.map((c) => `
        <tr>
          <td><strong>${esc(L(c.name))}</strong>${c.notes ? `<div class="muted">${esc(L(c.notes))}</div>` : ''}</td>
          <td><span class="badge badge-muted">${esc(custTypeLabel(c.type))}</span></td>
          <td class="num">${esc(c.phone || '—')}</td>
          <td>${esc(L(c.address) || '—')}</td>
          <td class="num">${fmtMoney(c.totalPurchases)}</td>
          <td class="num ${c.balance > 0 ? 'danger-text' : ''}"><strong>${fmtMoney(c.balance)}</strong></td>
          <td>
            <div class="row-actions">
              ${c.balance > 0 ? `<button class="btn btn-sm btn-primary" data-pay-cust="${esc(c.id)}">${esc(t('act_pay_debt'))}</button>` : ''}
              <button class="btn btn-sm btn-ghost" data-edit-cust="${esc(c.id)}">${esc(t('act_edit'))}</button>
              <button class="btn btn-sm btn-ghost danger-text" data-del-cust="${esc(c.id)}">${esc(t('act_delete'))}</button>
            </div>
          </td>
        </tr>
      `).join('');
  }

  // --- Suppliers & Purchases ---
  function renderSuppliersAndPurchases() {
    $('purchasesTableBody').innerHTML = state.purchases.length === 0
      ? `<tr><td colspan="6" class="empty-state">${esc(t('empty_purchases'))}</td></tr>`
      : state.purchases.map((po) => {
        const summary = (po.items || []).map((it) => `${L(it.productName)} (${fmtQty(it.quantity)} ${U(it.unit)})`).join(t('list_sep'));
        return `
          <tr>
            <td class="num"><strong>${esc(po.poNumber)}</strong></td>
            <td class="num muted">${esc(po.createdAt)}</td>
            <td>${esc(L(po.supplierName))}</td>
            <td>${esc(summary)}</td>
            <td class="num"><strong>${fmtMoney(po.total)}</strong></td>
            <td class="muted">${esc(L(po.notes) || '—')}</td>
          </tr>
        `;
      }).join('');

    $('suppliersTableBody').innerHTML = state.suppliers.length === 0
      ? `<tr><td colspan="6" class="empty-state">${esc(t('empty_suppliers'))}</td></tr>`
      : state.suppliers.map((s) => `
        <tr>
          <td><strong>${esc(L(s.name))}</strong></td>
          <td>${catBadge(s.specialty)}</td>
          <td class="num">${esc(s.phone || '—')}</td>
          <td>${esc(L(s.address) || '—')}</td>
          <td class="muted">${esc(L(s.notes) || '—')}</td>
          <td>
            <div class="row-actions">
              <button class="btn btn-sm btn-ghost" data-edit-sup="${esc(s.id)}">${esc(t('act_edit'))}</button>
              <button class="btn btn-sm btn-ghost danger-text" data-del-sup="${esc(s.id)}">${esc(t('act_delete'))}</button>
            </div>
          </td>
        </tr>
      `).join('');
  }

  function openPurchaseModal(preselectProductId = null) {
    state.poDraftItems = [];
    $('poSupplierSelect').innerHTML = `<option value="">${esc(t('opt_general_supplier'))}</option>` + state.suppliers
      .map((s) => `<option value="${esc(s.id)}">${esc(L(s.name))}</option>`).join('');
    $('poProductSelect').innerHTML = state.products
      .map((p) => `<option value="${esc(p.id)}">${esc(L(p.name))} (${esc(p.sku)})</option>`).join('');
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
      box.innerHTML = `<div class="muted" style="text-align:center;padding:8px">${esc(t('po_add_hint'))}</div>`;
      return;
    }
    box.innerHTML = state.poDraftItems.map((it, idx) => `
      <div class="po-item-row">
        <span><strong>${esc(L(it.productName))}</strong> — ${fmtQty(it.quantity)} ${esc(U(it.unit))} × ${fmtMoney(it.unitPrice)}</span>
        <button type="button" class="btn btn-sm btn-ghost danger-text" data-po-del="${idx}">${esc(t('act_delete'))}</button>
      </div>
    `).join('');
  }

  // --- Reports ---
  function renderReports() {
    const d = state.dashboard;
    $('reportKpis').innerHTML = `
      <div class="kpi-card" data-tilt data-nav-action="invoices-all" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_total_sales'))}</span>
          <span class="kpi-icon-3d">${KPI_ICONS.sales}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.totalRevenue)}</span>
        <span class="kpi-foot">${esc(t('kpi_active_invs', { n: d.activeInvoicesCount || 0 }))}</span>
      </div>
      <div class="kpi-card success" data-tilt data-nav-action="reports-depts" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_est_profit_title'))}</span>
          <span class="kpi-icon-3d success">${KPI_ICONS.revenue}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.estimatedProfit)}</span>
        <span class="kpi-foot">${esc(t('kpi_after_cost'))}</span>
      </div>
      <div class="kpi-card" data-tilt data-nav-action="inventory-all" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_inv_cost_val'))}</span>
          <span class="kpi-icon-3d sanitary">${KPI_ICONS.stock}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.inventoryCostValue)}</span>
        <span class="kpi-foot">${esc(t('kpi_retail_val'))} <span class="num">${fmtMoney(d.inventoryRetailValue)}</span></span>
      </div>
      <div class="kpi-card ${d.totalReceivables > 0 ? 'warn' : ''}" data-tilt data-nav-action="customers-debt" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_credit_due'))}</span>
          <span class="kpi-icon-3d warn">${KPI_ICONS.credit}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(d.totalReceivables)}</span>
        <span class="kpi-foot">${esc(t('kpi_pending_collect'))}</span>
      </div>
    `;

    const cashRev = Number(d.cashRevenue || 0);
    const bankRev = Number(d.bankRevenue || 0);
    const totalCashBank = cashRev + bankRev;
    const cashPct = totalCashBank > 0 ? Math.round((cashRev / totalCashBank) * 100) : 0;
    $('reportCashBankKpis').innerHTML = `
      <div class="kpi-card success" data-tilt data-nav-action="invoices-payments" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_cash_rev'))}</span>
          <span class="kpi-icon-3d success">${KPI_ICONS.cash}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(cashRev)}</span>
        <span class="kpi-foot">${esc(t('kpi_cash_sub', { n: d.cashPaymentsCount || 0, p: cashPct }))}</span>
      </div>
      <div class="kpi-card" data-tilt data-nav-action="invoices-payments" role="button" tabindex="0">
        <div class="kpi-top">
          <span class="kpi-label">${esc(t('kpi_bank_rev'))}</span>
          <span class="kpi-icon-3d sanitary">${KPI_ICONS.bank}</span>
        </div>
        <span class="kpi-value num">${fmtMoney(bankRev)}</span>
        <span class="kpi-foot">${esc(t('kpi_bank_sub', { c: fmtMoney(d.bankCardRevenue), t: fmtMoney(d.bankTransferRevenue) }))}</span>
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
    $('paymentBars').innerHTML = ['CASH', 'CARD', 'TRANSFER', 'CREDIT'].map((k) => {
      const amt = pay[k] || 0;
      const pct = Math.round((amt / maxPay) * 100);
      return `
        <div class="bar-item">
          <div class="bar-meta">
            <span>${esc(payLabel(k))}</span>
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
      ? `<tr><td colspan="7" class="empty-state">${esc(t('empty_daily'))}</td></tr>`
      : daily.map((r) => `
        <tr>
          <td class="num"><strong>${esc(r.date)}</strong></td>
          <td class="num">${r.invoicesCount}</td>
          <td class="num"><strong>${fmtMoney(r.totalSales)}</strong></td>
          <td class="num">${fmtMoney(r.cashCollected)}</td>
          <td class="num">${fmtMoney(r.bankCollected)}</td>
          <td class="num">${fmtMoney(r.collected)}</td>
          <td class="num ${r.credit > 0 ? 'danger-text' : 'muted'}">${fmtMoney(r.credit)}</td>
        </tr>
      `).join('');

    const cashiers = d.cashierSales || [];
    $('cashierSalesBody').innerHTML = cashiers.length === 0
      ? `<tr><td colspan="4" class="empty-state">${esc(t('empty_data'))}</td></tr>`
      : cashiers.map((c) => `
        <tr>
          <td><strong>${esc(L(c.cashier))}</strong></td>
          <td class="num">${c.invoicesCount}</td>
          <td class="num"><strong>${fmtMoney(c.totalSales)}</strong></td>
          <td class="num">${fmtMoney(c.collected)}</td>
        </tr>
      `).join('');

    const top = d.topProducts || [];
    $('topProductsBody').innerHTML = top.length === 0
      ? `<tr><td colspan="4" class="empty-state">${esc(t('empty_data'))}</td></tr>`
      : top.map((p) => `
        <tr>
          <td><strong>${esc(L(p.productName))}</strong></td>
          <td>${catBadge(p.category)}</td>
          <td class="num">${fmtQty(p.quantitySold)}</td>
          <td class="num"><strong>${fmtMoney(p.revenue)}</strong></td>
        </tr>
      `).join('');

    const saved = d.savedReports || [];
    $('savedReportsBody').innerHTML = saved.length === 0
      ? `<tr><td colspan="8" class="empty-state">${esc(t('empty_saved_reps'))}</td></tr>`
      : saved.map((r) => `
        <tr>
          <td><strong>${esc(r.title)}</strong></td>
          <td class="num muted">${r.fromDate || esc(t('period_start'))} → ${r.toDate || esc(t('period_now'))}</td>
          <td class="num">${r.invoiceCount}</td>
          <td class="num"><strong>${fmtMoney(r.totalRevenue)}</strong></td>
          <td class="num">${fmtMoney(r.estimatedProfit)}</td>
          <td>${esc(L(r.createdBy))}</td>
          <td class="num muted">${esc(r.createdAt)}</td>
          <td><button class="btn btn-sm btn-ghost danger-text" data-del-saved-rep="${esc(r.id)}">${esc(t('act_delete'))}</button></td>
        </tr>
      `).join('');
  }

  // --- Users & Activity Logs ---
  function renderUsersAndLogs() {
    $('usersTableBody').innerHTML = state.users.length === 0
      ? `<tr><td colspan="7" class="empty-state">${esc(t('empty_users'))}</td></tr>`
      : state.users.map((u) => `
        <tr>
          <td><strong>${esc(L(u.fullName))}</strong></td>
          <td class="num">${esc(u.username)}</td>
          <td><span class="badge ${u.role === 'ADMIN' ? 'badge-building' : u.role === 'STOREKEEPER' ? 'badge-sanitary' : 'badge-electrical'}">${esc(roleLabel(u.role))}</span></td>
          <td class="num">${esc(u.phone || '—')}</td>
          <td>${u.active ? `<span class="badge badge-success">${esc(t('opt_active'))}</span>` : `<span class="badge badge-danger">${esc(t('opt_disabled'))}</span>`}</td>
          <td class="num muted">${esc(u.lastLogin || t('never_logged_in'))}</td>
          <td>
            <div class="row-actions">
              <button class="btn btn-sm btn-ghost" data-edit-user="${esc(u.id)}">${esc(t('act_edit'))}</button>
              <button class="btn btn-sm btn-ghost danger-text" data-del-user="${esc(u.id)}">${esc(t('act_delete'))}</button>
            </div>
          </td>
        </tr>
      `).join('');

    $('activityLogsBody').innerHTML = state.activityLogs.length === 0
      ? `<tr><td colspan="5" class="empty-state">${esc(t('empty_logs'))}</td></tr>`
      : state.activityLogs.map((l) => `
        <tr>
          <td class="num muted">${esc(l.createdAt)}</td>
          <td class="num"><strong>${esc(l.username)}</strong></td>
          <td><span class="badge badge-muted">${esc(window.I18N.localizeAction(l.action))}</span></td>
          <td class="muted">${esc(window.I18N.localizeEntity(l.entityType))}</td>
          <td>${esc(L(l.details))}</td>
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
    const langSelect = $('langSelect');
    langSelect.value = window.I18N.getLang();
    langSelect.addEventListener('change', () => {
      window.I18N.setLang(langSelect.value);
      renderAll();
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
        toast(t('msg_welcome', { n: res.user.fullName }));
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
      toast(t('msg_logged_out'));
    });

    function handleNavAction(action) {
      if (action === 'dashboard') {
        switchView('dashboard');
      } else if (action === 'invoices-all') {
        $('invoicesStatusFilter').value = 'ALL';
        $('invoicesSearchInput').value = '';
        $('invoicesSubTabs').querySelector('[data-sub="list"]').click();
        switchView('invoices');
        renderInvoices();
      } else if (action === 'invoices-payments') {
        $('invoicesSubTabs').querySelector('[data-sub="payments"]').click();
        switchView('invoices');
        renderPayments();
      } else if (action === 'reports') {
        switchView('reports');
      } else if (action === 'reports-depts') {
        switchView('reports');
        $('reportDeptTableBody').scrollIntoView({ behavior: 'smooth', block: 'center' });
      } else if (action === 'customers-debt') {
        $('customersTypeFilter').value = 'DEBT';
        $('customersSearchInput').value = '';
        switchView('customers');
        renderCustomers();
      } else if (action === 'inventory-low') {
        $('invCategoryFilter').value = 'ALL';
        $('invStockFilter').value = 'LOW';
        $('invSearchInput').value = '';
        $('invSubTabs').querySelector('[data-sub="products"]').click();
        switchView('inventory');
        renderInventory();
      } else if (action === 'inventory-all') {
        $('invCategoryFilter').value = 'ALL';
        $('invStockFilter').value = 'ALL';
        $('invSearchInput').value = '';
        $('invSubTabs').querySelector('[data-sub="products"]').click();
        switchView('inventory');
        renderInventory();
      } else if (action.startsWith('inventory-cat-')) {
        const cat = action.replace('inventory-cat-', '');
        $('invCategoryFilter').value = cat;
        $('invStockFilter').value = 'ALL';
        $('invSearchInput').value = '';
        $('invSubTabs').querySelector('[data-sub="products"]').click();
        switchView('inventory');
        renderInventory();
      }
    }

    const brandEl = document.querySelector('.brand');
    if (brandEl) brandEl.addEventListener('click', () => switchView('dashboard'));

    document.body.addEventListener('click', (e) => {
      const navEl = e.target.closest('[data-nav-action]');
      if (navEl) handleNavAction(navEl.dataset.navAction);
    });

    document.body.addEventListener('keydown', (e) => {
      if (e.key !== 'Enter' && e.key !== ' ') return;
      const navEl = e.target.closest('[data-nav-action]');
      if (navEl) {
        e.preventDefault();
        handleNavAction(navEl.dataset.navAction);
      }
    });

    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.addEventListener('click', () => switchView(btn.dataset.view));
    });
    $('quickNewSaleBtn').addEventListener('click', () => switchView('pos'));
    $('invoicesNewSaleBtn').addEventListener('click', () => switchView('pos'));
    $('dashGoInventoryBtn').addEventListener('click', () => handleNavAction('inventory-all'));
    $('dashGoInvoicesBtn').addEventListener('click', () => handleNavAction('invoices-all'));

    document.querySelectorAll('[data-close]').forEach((btn) => {
      btn.addEventListener('click', () => closeModal(btn.dataset.close));
    });
    document.querySelectorAll('.modal-backdrop').forEach((bg) => {
      bg.addEventListener('click', (e) => { if (e.target === bg) bg.hidden = true; });
    });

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
        } else toast(t('err_over_stock'), 'error');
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
          toast(t('msg_prod_updated'));
        } else {
          await api('/api/products', { method: 'POST', body: JSON.stringify(payload) });
          toast(t('msg_prod_added'));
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
        toast(t('msg_stock_adjusted'));
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    // Reports
    $('applyReportFilterBtn').addEventListener('click', async () => {
      state.reportFrom = $('repFromDate').value;
      state.reportTo = $('repToDate').value;
      await refreshAll();
      toast(t('msg_filter_applied'));
    });
    $('resetReportFilterBtn').addEventListener('click', async () => {
      $('repFromDate').value = '';
      $('repToDate').value = '';
      state.reportFrom = '';
      state.reportTo = '';
      await refreshAll();
    });
    $('saveReportBtn').addEventListener('click', async () => {
      const title = prompt(t('prompt_rep_title'), t('default_rep_title', { d: new Date().toISOString().slice(0, 10) }));
      if (title === null) return;
      try {
        await api('/api/reports/save', {
          method: 'POST',
          body: JSON.stringify({ title, from: state.reportFrom, to: state.reportTo })
        });
        toast(t('msg_rep_saved'));
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    // Users
    $('addUserBtn').addEventListener('click', () => {
      $('userModalTitle').textContent = t('modal_user_add');
      $('userForm').reset();
      $('usrId').value = '';
      $('usrUsername').disabled = false;
      $('usrPassword').required = true;
      $('usrPasswordHint').textContent = t('pass_required');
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
          toast(t('msg_user_updated'));
        } else {
          await api('/api/users', { method: 'POST', body: JSON.stringify(payload) });
          toast(t('msg_user_added'));
        }
        closeModal('userModal');
        await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    // Delegated actions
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
        $('paymentModalTitle').textContent = `${t('act_collect')} ${inv.invoiceNumber}`;
        $('payTargetType').value = 'invoice';
        $('payTargetId').value = inv.id;
        $('paySummaryLabel').textContent = `${L(inv.customerName)} — ${t('th_remaining')}: ${fmtMoney(inv.remainingAmount)}`;
        $('payAmountInput').value = inv.remainingAmount;
        $('payMethodSelect').value = 'CASH';
        openModal('paymentModal');
        return;
      }

      const voidInv = e.target.closest('[data-void-invoice]');
      if (voidInv) {
        if (!confirm(t('cfm_void_inv'))) return;
        try {
          await api(`/api/invoices/${voidInv.dataset.voidInvoice}/void`, { method: 'POST' });
          toast(t('msg_inv_voided'));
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
        $('adjProdLabel').textContent = `${L(p.name)} — ${fmtQty(p.quantity)} ${U(p.unit)}`;
        $('adjDelta').value = '';
        openModal('adjustModal');
        return;
      }

      const delProd = e.target.closest('[data-del-prod]');
      if (delProd) {
        if (!confirm(t('cfm_del_prod'))) return;
        try {
          await api(`/api/products/${delProd.dataset.delProd}`, { method: 'DELETE' });
          toast(t('msg_prod_deleted'));
          await refreshAll();
        } catch (err) { toast(err.message, 'error'); }
        return;
      }

      const payCust = e.target.closest('[data-pay-cust]');
      if (payCust) {
        const c = state.customers.find((x) => x.id === payCust.dataset.payCust);
        if (!c) return;
        $('paymentModalTitle').textContent = `${t('act_pay_debt')} — ${L(c.name)}`;
        $('payTargetType').value = 'customer';
        $('payTargetId').value = c.id;
        $('paySummaryLabel').textContent = `${t('th_credit_bal')}: ${fmtMoney(c.balance)}`;
        $('payAmountInput').value = c.balance;
        $('payMethodSelect').value = 'CASH';
        openModal('paymentModal');
        return;
      }

      const editCust = e.target.closest('[data-edit-cust]');
      if (editCust) {
        const c = state.customers.find((x) => x.id === editCust.dataset.editCust);
        if (!c) return;
        $('customerModalTitle').textContent = t('modal_cust_edit');
        $('custId').value = c.id; $('custName').value = c.name; $('custType').value = c.type;
        $('custPhone').value = c.phone; $('custAddress').value = c.address; $('custNotes').value = c.notes;
        openModal('customerModal');
        return;
      }

      const delCust = e.target.closest('[data-del-cust]');
      if (delCust) {
        if (!confirm(t('cfm_del_cust'))) return;
        try { await api(`/api/customers/${delCust.dataset.delCust}`, { method: 'DELETE' }); toast(t('msg_cust_deleted')); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const editSup = e.target.closest('[data-edit-sup]');
      if (editSup) {
        const s = state.suppliers.find((x) => x.id === editSup.dataset.editSup);
        if (!s) return;
        $('supplierModalTitle').textContent = t('modal_sup_edit');
        $('supId').value = s.id; $('supName').value = s.name; $('supSpecialty').value = s.specialty;
        $('supPhone').value = s.phone; $('supAddress').value = s.address; $('supNotes').value = s.notes;
        openModal('supplierModal');
        return;
      }

      const delSup = e.target.closest('[data-del-sup]');
      if (delSup) {
        if (!confirm(t('cfm_del_sup'))) return;
        try { await api(`/api/suppliers/${delSup.dataset.delSup}`, { method: 'DELETE' }); toast(t('msg_sup_deleted')); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const editUsr = e.target.closest('[data-edit-user]');
      if (editUsr) {
        const u = state.users.find((x) => x.id === editUsr.dataset.editUser);
        if (!u) return;
        $('userModalTitle').textContent = t('modal_user_edit');
        $('usrId').value = u.id;
        $('usrFullName').value = u.fullName;
        $('usrUsername').value = u.username;
        $('usrUsername').disabled = true;
        $('usrRole').value = u.role;
        $('usrPhone').value = u.phone;
        $('usrActive').value = String(u.active);
        $('usrPassword').value = '';
        $('usrPassword').required = false;
        $('usrPasswordHint').textContent = t('pass_optional');
        openModal('userModal');
        return;
      }

      const delUsr = e.target.closest('[data-del-user]');
      if (delUsr) {
        if (!confirm(t('cfm_del_user'))) return;
        try { await api(`/api/users/${delUsr.dataset.delUser}`, { method: 'DELETE' }); toast(t('msg_user_deleted')); await refreshAll(); }
        catch (err) { toast(err.message, 'error'); }
        return;
      }

      const delRep = e.target.closest('[data-del-saved-rep]');
      if (delRep) {
        if (!confirm(t('cfm_del_rep'))) return;
        try { await api(`/api/reports/saved/${delRep.dataset.delSavedRep}`, { method: 'DELETE' }); toast(t('msg_rep_deleted')); await refreshAll(); }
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
      $('customerModalTitle').textContent = t('modal_cust_add');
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
        if (id) { await api(`/api/customers/${id}`, { method: 'PUT', body: JSON.stringify(payload) }); toast(t('msg_cust_updated')); }
        else { await api('/api/customers', { method: 'POST', body: JSON.stringify(payload) }); toast(t('msg_cust_added')); }
        closeModal('customerModal'); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });

    $('paymentForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const type = $('payTargetType').value;
      const id = $('payTargetId').value;
      const amount = parseFloat($('payAmountInput').value) || 0;
      const paymentMethod = $('payMethodSelect').value || 'CASH';
      const url = type === 'invoice' ? '/api/invoices/pay' : '/api/customers/pay';
      try {
        await api(url, { method: 'POST', body: JSON.stringify({ id, amount, paymentMethod }) });
        closeModal('paymentModal'); toast(t('msg_pay_recorded')); await refreshAll();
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
      $('supplierModalTitle').textContent = t('modal_sup_add');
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
        if (id) { await api(`/api/suppliers/${id}`, { method: 'PUT', body: JSON.stringify(payload) }); toast(t('msg_sup_updated')); }
        else { await api('/api/suppliers', { method: 'POST', body: JSON.stringify(payload) }); toast(t('msg_sup_added')); }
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
      if (state.poDraftItems.length === 0) { toast(t('err_empty_po'), 'error'); return; }
      try {
        const po = await api('/api/purchases', {
          method: 'POST',
          body: JSON.stringify({ supplierId: $('poSupplierSelect').value, notes: $('poNotesInput').value.trim(), items: state.poDraftItems })
        });
        closeModal('purchaseModal'); toast(t('msg_po_created', { n: po.poNumber })); await refreshAll();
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
        toast(t('msg_settings_saved')); await refreshAll();
      } catch (err) { toast(err.message, 'error'); }
    });
  }

  function init3DTilt() {
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    let activeCard = null;
    document.addEventListener('pointermove', (e) => {
      const card = e.target.closest('[data-tilt]');
      if (activeCard && activeCard !== card) {
        activeCard.style.transform = '';
        activeCard = null;
      }
      if (!card || card.disabled) return;
      activeCard = card;
      const rect = card.getBoundingClientRect();
      const x = (e.clientX - rect.left) / rect.width;
      const y = (e.clientY - rect.top) / rect.height;
      const rotY = (x - 0.5) * 9;
      const rotX = (0.5 - y) * 9;
      card.style.setProperty('--mx', `${(x * 100).toFixed(1)}%`);
      card.style.setProperty('--my', `${(y * 100).toFixed(1)}%`);
      card.style.transform = `perspective(900px) rotateX(${rotX.toFixed(2)}deg) rotateY(${rotY.toFixed(2)}deg) translateY(-4px)`;
    });
    document.addEventListener('pointerout', (e) => {
      if (activeCard && !activeCard.contains(e.relatedTarget)) {
        activeCard.style.transform = '';
        activeCard = null;
      }
    });
  }

  window.I18N.applyDomTranslations();
  bindEvents();
  init3DTilt();
  refreshAll().catch((err) => {
    console.error(err);
    toast(err.message || t('err_generic'), 'error');
  });
})();
