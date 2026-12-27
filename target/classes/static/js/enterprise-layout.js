/* Shared Enterprise Layout Controller & Utilities */
(function () {
  const SIDEBAR_KEY = 'rms-sidebar-collapsed';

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
    const contentType = response.headers.get('content-type') || '';
    if (contentType.includes('application/json')) {
      data = await response.json().catch(() => null);
    }
    if (!response.ok) {
      const msg = (data && data.message) ? data.message : `Yêu cầu thất bại (HTTP ${response.status}).`;
      const error = new Error(msg);
      error.status = response.status;
      error.data = data;
      throw error;
    }
    return data;
  }

  function showToast(message, type = 'info') {
    let stack = document.getElementById('rmsToastStack');
    if (!stack) {
      stack = document.createElement('div');
      stack.id = 'rmsToastStack';
      stack.className = 'toast-stack';
      document.body.appendChild(stack);
    }
    const item = document.createElement('div');
    item.className = `toast-item ${type}`;
    item.textContent = message;
    stack.appendChild(item);
    window.setTimeout(() => {
      item.remove();
    }, 4000);
  }

  function confirmAction({ title = 'Xác nhận thao tác', message = 'Bạn có chắc chắn muốn tiếp tục?', confirmText = 'Xác nhận', danger = false }) {
    return new Promise(resolve => {
      const backdrop = document.createElement('div');
      backdrop.className = 'modal-backdrop';
      backdrop.setAttribute('role', 'dialog');
      backdrop.setAttribute('aria-modal', 'true');
      backdrop.innerHTML = `
        <div class="modal-box" style="width:min(420px,100%);">
          <div class="modal-head">
            <h3>${escapeHtml(title)}</h3>
          </div>
          <div class="modal-body">${escapeHtml(message)}</div>
          <div class="modal-foot">
            <button type="button" class="btn" data-confirm-cancel>Hủy</button>
            <button type="button" class="btn ${danger ? 'btn-danger' : 'btn-primary'}" data-confirm-ok>${escapeHtml(confirmText)}</button>
          </div>
        </div>
      `;
      const cleanup = (result) => {
        backdrop.remove();
        resolve(result);
      };
      backdrop.querySelector('[data-confirm-cancel]').addEventListener('click', () => cleanup(false));
      backdrop.querySelector('[data-confirm-ok]').addEventListener('click', () => cleanup(true));
      backdrop.addEventListener('click', (e) => { if (e.target === backdrop) cleanup(false); });
      document.body.appendChild(backdrop);
    });
  }

  function initSidebar() {
    const toggleBtn = document.getElementById('sidebarToggleBtn');
    const backdrop = document.getElementById('sidebarBackdrop');
    if (localStorage.getItem(SIDEBAR_KEY) === '1' && window.innerWidth > 780) {
      document.body.classList.add('sidebar-collapsed');
    }
    if (toggleBtn) {
      toggleBtn.addEventListener('click', () => {
        if (window.innerWidth <= 780) {
          document.body.classList.toggle('sidebar-mobile-open');
        } else {
          const collapsed = document.body.classList.toggle('sidebar-collapsed');
          localStorage.setItem(SIDEBAR_KEY, collapsed ? '1' : '0');
        }
      });
    }
    if (backdrop) {
      backdrop.addEventListener('click', () => {
        document.body.classList.remove('sidebar-mobile-open');
      });
    }
    window.addEventListener('resize', () => {
      if (window.innerWidth > 780) {
        document.body.classList.remove('sidebar-mobile-open');
      }
    });
  }

  function initDropdowns() {
    document.querySelectorAll('[data-dropdown-toggle]').forEach(btn => {
      const targetId = btn.getAttribute('data-dropdown-toggle');
      const menu = document.getElementById(targetId);
      if (!menu) return;
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        const willOpen = !menu.classList.contains('open');
        document.querySelectorAll('.dropdown-menu.open').forEach(m => m.classList.remove('open'));
        if (willOpen) menu.classList.add('open');
      });
    });
    document.addEventListener('click', () => {
      document.querySelectorAll('.dropdown-menu.open').forEach(m => m.classList.remove('open'));
    });
    document.querySelectorAll('.dropdown-menu').forEach(menu => {
      menu.addEventListener('click', (e) => e.stopPropagation());
    });
  }

  function setTopbarKitchenStatus(data) {
    const dot = document.getElementById('topbarKitchenDot');
    const text = document.getElementById('topbarKitchenText');
    if (!dot || !text || !data) return;
    const running = !!data.isRunning;
    const finished = !!data.isFinished;
    if (running) {
      dot.className = 'status-dot warning';
      text.textContent = `Bếp đang nấu (${data.chefCount || 3} đầu bếp)`;
    } else if (finished) {
      dot.className = 'status-dot';
      text.textContent = `Bếp sẵn sàng · Đã hoàn tất`;
    } else {
      dot.className = 'status-dot';
      text.textContent = `Bếp sẵn sàng (${data.chefCount || 3} đầu bếp)`;
    }
  }

  async function refreshNotifications(isAdmin) {
    if (!isAdmin) return;
    const bellBadge = document.getElementById('topbarNotifBadge');
    const navBadge = document.getElementById('sidebarTablesBadge');
    const list = document.getElementById('topbarNotifList');
    if (!bellBadge && !list && !navBadge) return;
    try {
      const data = await apiFetch('/api/admin/tables');
      const requests = Array.isArray(data && data.unlockRequests) ? data.unlockRequests : [];
      if (bellBadge) {
        bellBadge.textContent = String(requests.length);
        bellBadge.classList.toggle('hidden', requests.length === 0);
      }
      if (navBadge) {
        navBadge.textContent = String(requests.length);
        navBadge.classList.toggle('hidden', requests.length === 0);
      }
      if (list) {
        if (requests.length === 0) {
          list.innerHTML = '<div class="dropdown-empty">Không có yêu cầu trả bàn nào đang chờ.</div>';
        } else {
          list.innerHTML = requests.map(req => `
            <a class="dropdown-item" href="/admin/tables">
              <div>
                <div style="font-weight:600;">Yêu cầu trả Bàn ${escapeHtml(req.tableId)}</div>
                <div style="font-size:11px;color:var(--text-muted);">${escapeHtml(formatDateTime(req.requestedAtMillis))}</div>
              </div>
              <span class="badge badge-warning">Chờ duyệt</span>
            </a>
          `).join('');
        }
      }
    } catch (err) {
      // Non-blocking notification refresh
    }
  }

  async function hydrateHeader() {
    let isAdmin = document.body.dataset.isAdmin === 'true';
    try {
      const me = await apiFetch('/api/me');
      if (me && me.authenticated) {
        isAdmin = !!me.isAdmin;
        document.body.dataset.isAdmin = String(isAdmin);
        const nameEl = document.getElementById('topbarUserName');
        const roleEl = document.getElementById('topbarUserRole');
        const avatarEl = document.getElementById('topbarUserAvatar');
        if (nameEl) nameEl.textContent = me.username || 'Tài khoản';
        if (roleEl) roleEl.textContent = me.roleLabel || (isAdmin ? 'Quản trị viên' : 'Nhân viên');
        if (avatarEl && me.username) avatarEl.textContent = me.username.slice(0, 1).toUpperCase();
        document.querySelectorAll('[data-admin-only]').forEach(el => {
          el.classList.toggle('hidden', !isAdmin);
        });
      }
    } catch (err) {
      // Ignore if unauthenticated or temporarily unavailable
    }

    try {
      const status = await apiFetch('/api/status');
      setTopbarKitchenStatus(status);
    } catch (err) {
      // Ignore
    }

    await refreshNotifications(isAdmin);
    window.setInterval(() => refreshNotifications(isAdmin), 10000);
  }

  window.RMS = {
    getCsrf,
    escapeHtml,
    formatVND,
    formatDateTime,
    apiFetch,
    showToast,
    confirmAction,
    setTopbarKitchenStatus,
    refreshNotifications
  };

  document.addEventListener('DOMContentLoaded', () => {
    initSidebar();
    initDropdowns();
    hydrateHeader();
  });
})();
