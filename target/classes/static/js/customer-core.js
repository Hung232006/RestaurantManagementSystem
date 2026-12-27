/* Shared Customer Storefront Utilities & Live State Sync */
(function () {
  const CART_KEY = 'restoos-customer-cart-v1';
  const TABLE_CTX_KEY = 'restoos-active-table-ctx-v1';
  const FALLBACK_IMG = 'https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&w=900&q=82';
  const MAX_QTY_PER_DISH = 4;

  let cachedMenu = null;

  function getCsrf() {
    const tokenMeta = document.querySelector('meta[name="_csrf"]');
    const headerMeta = document.querySelector('meta[name="_csrf_header"]');
    return {
      token: tokenMeta ? tokenMeta.content : '',
      header: headerMeta ? headerMeta.content : 'X-CSRF-TOKEN'
    };
  }

  function escapeHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatVND(amount) {
    return new Intl.NumberFormat('vi-VN').format(Number(amount) || 0) + ' ₫';
  }

  function formatDateTime(value) {
    if (!value) return '—';
    const date = typeof value === 'number' ? new Date(value) : new Date(value);
    if (Number.isNaN(date.getTime())) return '—';
    return new Intl.DateTimeFormat('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      timeZone: 'Asia/Ho_Chi_Minh'
    }).format(date);
  }

  async function apiFetch(url, options = {}) {
    const csrf = getCsrf();
    const method = (options.method || 'GET').toUpperCase();
    const headers = Object.assign({}, options.headers || {});
    if (method !== 'GET' && method !== 'HEAD' && csrf.token) {
      headers[csrf.header] = csrf.token;
    }
    const response = await fetch(url, Object.assign({ cache: 'no-store' }, options, { headers }));
    let data = null;
    const ct = response.headers.get('content-type') || '';
    if (ct.includes('application/json')) {
      data = await response.json().catch(() => null);
    }
    if (!response.ok) {
      const msg = (data && data.message) ? data.message : `Yêu cầu thất bại (HTTP ${response.status}).`;
      const err = new Error(msg);
      err.status = response.status;
      err.data = data;
      throw err;
    }
    return data;
  }

  function showToast(message, type = 'info') {
    let stack = document.getElementById('custToastStack');
    if (!stack) {
      stack = document.createElement('div');
      stack.id = 'custToastStack';
      stack.className = 'toast-stack';
      document.body.appendChild(stack);
    }
    const item = document.createElement('div');
    item.className = `toast-item ${type}`;
    item.textContent = message;
    stack.appendChild(item);
    window.setTimeout(() => item.remove(), 3800);
  }

  async function loadMenuCatalog(force = false) {
    if (cachedMenu && !force) return cachedMenu;
    const items = await apiFetch('/api/customer/menu');
    cachedMenu = Array.isArray(items) ? items : [];
    return cachedMenu;
  }

  function getCart() {
    try {
      const raw = JSON.parse(localStorage.getItem(CART_KEY) || '{}');
      return raw && typeof raw === 'object' ? raw : {};
    } catch (e) {
      return {};
    }
  }

  function saveCart(cart) {
    localStorage.setItem(CART_KEY, JSON.stringify(cart || {}));
    updateHeaderCartCount();
    window.dispatchEvent(new CustomEvent('restoos:cart-updated', { detail: cart }));
  }

  function setCartItem(dishId, qty, note) {
    const key = String(dishId);
    const cart = getCart();
    const safeQty = Math.max(0, Math.min(MAX_QTY_PER_DISH, Number(qty) || 0));
    if (safeQty === 0) {
      delete cart[key];
    } else {
      const prev = cart[key] || {};
      cart[key] = {
        id: Number(dishId),
        qty: safeQty,
        note: note !== undefined ? String(note).slice(0, 200) : (prev.note || '')
      };
    }
    saveCart(cart);
    return cart;
  }

  function updateCartDelta(dishId, delta) {
    const cart = getCart();
    const current = Number(cart[String(dishId)]?.qty || 0);
    return setCartItem(dishId, current + delta);
  }

  function getCartTotalQty() {
    return Object.values(getCart()).reduce((sum, entry) => sum + (Number(entry?.qty) || 0), 0);
  }

  function clearCart() {
    saveCart({});
  }

  function getActiveTableContext() {
    try {
      const raw = JSON.parse(sessionStorage.getItem(TABLE_CTX_KEY) || 'null');
      if (raw && raw.tableId && raw.sessionId) return raw;
      // Fallback: inspect localStorage active table sessions
      for (let id = 1; id <= 10; id++) {
        const sid = localStorage.getItem(`restaurant-active-table-session-v1:${id}`);
        if (sid) return { tableId: id, sessionId: sid, accessCode: '' };
      }
      return null;
    } catch (e) {
      return null;
    }
  }

  function saveActiveTableContext(ctx) {
    if (!ctx || !ctx.tableId || !ctx.sessionId) {
      sessionStorage.removeItem(TABLE_CTX_KEY);
      return;
    }
    sessionStorage.setItem(TABLE_CTX_KEY, JSON.stringify({
      tableId: Number(ctx.tableId),
      sessionId: String(ctx.sessionId),
      accessCode: ctx.accessCode ? String(ctx.accessCode) : ''
    }));
    localStorage.setItem(`restaurant-active-table-session-v1:${ctx.tableId}`, String(ctx.sessionId));
  }

  function updateHeaderCartCount() {
    const count = getCartTotalQty();
    document.querySelectorAll('[data-cart-count]').forEach(el => {
      el.textContent = String(count);
      el.classList.toggle('hidden', count === 0);
    });
  }

  function initMobileMenu() {
    const btn = document.getElementById('custMobileToggle');
    const menu = document.getElementById('custMobileMenu');
    if (!btn || !menu) return;
    btn.addEventListener('click', () => {
      const open = menu.classList.toggle('open');
      btn.setAttribute('aria-expanded', String(open));
      btn.textContent = open ? 'Đóng' : 'Menu';
    });
  }

  async function hydrateAuthLinks() {
    try {
      const res = await fetch('/api/me', { cache: 'no-store' });
      if (!res.ok) return;
      const me = await res.json().catch(() => null);
      if (me && me.authenticated) {
        document.querySelectorAll('[data-auth-label]').forEach(el => {
          el.textContent = me.username || 'Tài khoản';
          el.setAttribute('href', '/account');
        });
        document.querySelectorAll('[data-admin-link]').forEach(el => {
          el.classList.toggle('hidden', !me.isAdmin);
        });
      }
    } catch (e) {
      // Ignore if offline or endpoint unavailable
    }
  }

  function openDishDetailModal(dish, onAdd) {
    if (!dish) return;
    let backdrop = document.getElementById('custDishDetailBackdrop');
    if (!backdrop) {
      backdrop = document.createElement('div');
      backdrop.id = 'custDishDetailBackdrop';
      backdrop.className = 'modal-backdrop';
      backdrop.setAttribute('role', 'dialog');
      backdrop.setAttribute('aria-modal', 'true');
      document.body.appendChild(backdrop);
    }
    const cartEntry = getCart()[String(dish.id)] || { qty: 0, note: '' };
    let qty = Math.max(1, cartEntry.qty || 1);
    const available = dish.available !== false;
    const imgUrl = dish.imageUrl || FALLBACK_IMG;

    backdrop.innerHTML = `
      <div class="modal-box dish-detail-modal">
        <div class="modal-head">
          <h3>Chi tiết món ăn</h3>
          <button type="button" class="btn btn-sm" data-close-modal>Đóng</button>
        </div>
        <div class="modal-body">
          <div class="dish-detail-grid">
            <div class="dish-detail-img-wrap">
              <img class="dish-detail-img" src="${escapeHtml(imgUrl)}" alt="${escapeHtml(dish.name)}"
                   onerror="this.src='${FALLBACK_IMG}'" />
            </div>
            <div>
              <div style="font-size:10px;font-weight:600;letter-spacing:0.14em;text-transform:uppercase;color:var(--olive);margin-bottom:6px;">
                ${escapeHtml(dish.category || 'Thực đơn')}${dish.people ? ` · ${dish.people} người` : ''}
              </div>
              <h2 style="font-family:var(--font-serif);font-size:24px;font-weight:600;color:var(--text-main);line-height:1.25;">
                ${escapeHtml(dish.name)}
              </h2>
              <div style="margin:10px 0 12px;display:flex;align-items:center;gap:12px;flex-wrap:wrap;">
                <span style="font-family:var(--font-serif);font-size:22px;font-weight:600;color:var(--accent);" class="tabular">
                  ${escapeHtml(formatVND(dish.priceVnd))}
                </span>
                <span class="badge ${available ? 'badge-success' : 'badge-danger'}">
                  ${available ? 'Đang phục vụ' : 'Tạm hết món'}
                </span>
              </div>
              <p style="font-size:13px;line-height:1.65;color:var(--text-muted);margin-bottom:14px;">
                ${escapeHtml(dish.description || 'Món ăn được chế biến tươi mới mỗi ngày từ nguyên liệu chọn lọc tại bếp An Yên Dining.')}
              </p>
              ${dish.ingredients ? `
                <div style="padding:10px 12px;background:var(--bg-main);border:1px solid var(--border);margin-bottom:14px;">
                  <div style="font-size:10px;font-weight:600;letter-spacing:0.12em;text-transform:uppercase;color:var(--gold);margin-bottom:4px;">Thành phần chính</div>
                  <div style="font-size:12.5px;color:var(--text-main);line-height:1.5;">${escapeHtml(dish.ingredients)}</div>
                </div>` : ''}
              <div class="form-field" style="margin-bottom:12px;">
                <label for="detailKitchenNote">Ghi chú cho nhà bếp</label>
                <input id="detailKitchenNote" type="text" maxlength="200"
                       placeholder="Ví dụ: Ít cay, không hành, ít đá..."
                       value="${escapeHtml(cartEntry.note || '')}" />
              </div>
              <div style="display:flex;align-items:center;gap:12px;flex-wrap:wrap;">
                <div class="qty-stepper" aria-label="Chọn số lượng">
                  <button type="button" data-qty-minus>-</button>
                  <span data-qty-val>${qty}</span>
                  <button type="button" data-qty-plus>+</button>
                </div>
                <button type="button" class="btn btn-primary" style="flex:1;" data-add-cart ${available ? '' : 'disabled'}>
                  ${available ? `Thêm vào giỏ · ${escapeHtml(formatVND(dish.priceVnd * qty))}` : 'Tạm hết món'}
                </button>
              </div>
              <div style="font-size:11px;color:var(--text-muted);margin-top:8px;">
                Tối đa ${MAX_QTY_PER_DISH} phần mỗi món trong một lượt. Đơn giá được xác thực tại máy chủ khi đặt hàng.
              </div>
            </div>
          </div>
        </div>
      </div>
    `;
    backdrop.classList.remove('hidden');

    const close = () => backdrop.classList.add('hidden');
    const qtyEl = backdrop.querySelector('[data-qty-val]');
    const addBtn = backdrop.querySelector('[data-add-cart]');
    const refreshBtn = () => {
      qtyEl.textContent = String(qty);
      if (available) addBtn.textContent = `Thêm vào giỏ · ${formatVND(dish.priceVnd * qty)}`;
    };

    backdrop.querySelector('[data-close-modal]').addEventListener('click', close);
    backdrop.onclick = (e) => { if (e.target === backdrop) close(); };
    backdrop.querySelector('[data-qty-minus]').addEventListener('click', () => {
      qty = Math.max(1, qty - 1);
      refreshBtn();
    });
    backdrop.querySelector('[data-qty-plus]').addEventListener('click', () => {
      qty = Math.min(MAX_QTY_PER_DISH, qty + 1);
      refreshBtn();
    });
    addBtn.addEventListener('click', () => {
      const note = backdrop.querySelector('#detailKitchenNote').value.trim();
      setCartItem(dish.id, qty, note);
      showToast(`Đã thêm ${qty} × ${dish.name} vào giỏ hàng.`, 'success');
      if (typeof onAdd === 'function') onAdd(dish, qty, note);
      close();
    });
  }

  window.CustomerApp = {
    MAX_QTY_PER_DISH,
    FALLBACK_IMG,
    getCsrf,
    escapeHtml,
    formatVND,
    formatDateTime,
    apiFetch,
    showToast,
    loadMenuCatalog,
    getCart,
    saveCart,
    setCartItem,
    updateCartDelta,
    getCartTotalQty,
    clearCart,
    getActiveTableContext,
    saveActiveTableContext,
    updateHeaderCartCount,
    openDishDetailModal
  };

  function initScrollReveal() {
    const items = document.querySelectorAll('.reveal');
    if (!items.length) return;
    const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (reduced || !('IntersectionObserver' in window)) {
      items.forEach(el => el.classList.add('is-visible'));
      return;
    }
    const observer = new IntersectionObserver((entries, obs) => {
      entries.forEach(entry => {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          obs.unobserve(entry.target);
        }
      });
    }, { threshold: 0.12, rootMargin: '0px 0px -30px 0px' });
    items.forEach(el => observer.observe(el));
  }

  document.addEventListener('DOMContentLoaded', () => {
    initMobileMenu();
    updateHeaderCartCount();
    hydrateAuthLinks();
    initScrollReveal();
  });
})();
