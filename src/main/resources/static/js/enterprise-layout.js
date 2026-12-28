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
    } else if (data.hasPendingOrders) {
      dot.className = 'status-dot warning';
      text.textContent = 'Bếp có món đang chờ nấu';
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

  const FALLBACK_DISH_IMAGE = 'https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&w=600&q=80';

  const DISH_IMAGE_MAP = {
    'Phở Bò Tái Lăn': 'https://images.unsplash.com/photo-1582878826629-29b7ad1cdc43?auto=format&fit=crop&w=600&q=80',
    'Bún Chả Hà Nội': 'https://images.unsplash.com/photo-1529042410759-befb1204b468?auto=format&fit=crop&w=600&q=80',
    'Cơm Tấm Sườn Bì': 'https://images.unsplash.com/photo-1512058564366-18510be2db19?auto=format&fit=crop&w=600&q=80',
    'Bánh Mì Thịt Nướng': 'https://images.unsplash.com/photo-1600454309261-3dc9b7597637?auto=format&fit=crop&w=600&q=80',
    'Gỏi Cuốn Tôm Thịt': 'https://images.unsplash.com/photo-1553621042-f6e147245754?auto=format&fit=crop&w=600&q=80',
    'Bún Bò Huế': 'https://images.unsplash.com/photo-1569718212165-3a8278d5f624?auto=format&fit=crop&w=600&q=80',
    'Mì Xào Hải Sản': 'https://images.unsplash.com/photo-1612929633738-8fe44f7ec841?auto=format&fit=crop&w=600&q=80',
    'Cơm Chiên Dương Châu': 'https://images.unsplash.com/photo-1603133872878-684f208fb84b?auto=format&fit=crop&w=600&q=80',
    'Cà Ri Gà Nước Cốt Dừa': 'https://images.unsplash.com/photo-1565557623262-b51c2513a641?auto=format&fit=crop&w=600&q=80',
    'Sườn Xào Chua Ngọt': 'https://images.unsplash.com/photo-1544025162-d76694265947?auto=format&fit=crop&w=600&q=80',
    'Combo 2 người - Bún Chả & Gỏi Cuốn': 'https://images.unsplash.com/photo-1529042410759-befb1204b468?auto=format&fit=crop&w=600&q=80',
    'Combo 3 người - Cơm Tấm, Bún Bò & Gỏi Cuốn': 'https://images.unsplash.com/photo-1512058564366-18510be2db19?auto=format&fit=crop&w=600&q=80',
    'Bò Lúc Lắc': 'https://images.unsplash.com/photo-1555939594-58d7cb561ad1?auto=format&fit=crop&w=600&q=80',
    'Gà Nướng Mật Ong': 'https://images.unsplash.com/photo-1532550907401-a500c9a57435?auto=format&fit=crop&w=600&q=80',
    'Hủ Tiếu Nam Vang': 'https://images.unsplash.com/photo-1569718212165-3a8278d5f624?auto=format&fit=crop&w=600&q=80',
    'Bún Riêu Cua': 'https://images.unsplash.com/photo-1582878826629-29b7ad1cdc43?auto=format&fit=crop&w=600&q=80',
    'Cá Kho Tộ': 'https://images.unsplash.com/photo-1519708227418-c8fd9a32b7a2?auto=format&fit=crop&w=600&q=80',
    'Trà Đào Cam Sả': 'https://images.unsplash.com/photo-1544145945-f90425340c7e?auto=format&fit=crop&w=600&q=80',
    'Trà Tắc Mật Ong': 'https://images.unsplash.com/photo-1576092768241-dec231879fc3?auto=format&fit=crop&w=600&q=80',
    'Cà Phê Sữa Đá': 'https://images.unsplash.com/photo-1461023058943-07fcbe16d735?auto=format&fit=crop&w=600&q=80',
    'Nước Ép Cam Tươi': 'https://images.unsplash.com/photo-1600271886742-f049cd451bba?auto=format&fit=crop&w=600&q=80',
    'Nước Ép Dưa Hấu': 'https://images.unsplash.com/photo-1587049352851-8d4e89133924?auto=format&fit=crop&w=600&q=80',
    'Nước Ép Ổi': 'https://images.unsplash.com/photo-1603569283847-aa295f0d016a?auto=format&fit=crop&w=600&q=80',
    'Nước Chanh Dây': 'https://images.unsplash.com/photo-1536935338788-846bb9981813?auto=format&fit=crop&w=600&q=80',
    'Soda Chanh': 'https://images.unsplash.com/photo-1523362628745-0c100150b504?auto=format&fit=crop&w=600&q=80',
    'Coca-Cola': 'https://images.unsplash.com/photo-1554866585-cd94860890b7?auto=format&fit=crop&w=600&q=80',
    'Nước Suối': 'https://images.unsplash.com/photo-1548839140-29a749e1cf4d?auto=format&fit=crop&w=600&q=80',
    'Lẩu Thái Hải Sản': 'https://images.unsplash.com/photo-1455619452474-d2be8b1e70cd?auto=format&fit=crop&w=600&q=80',
    'Lẩu Gà Lá É': 'https://images.unsplash.com/photo-1547592180-85f173990554?auto=format&fit=crop&w=600&q=80',
    'Lẩu Bò Nhúng Dấm': 'https://images.unsplash.com/photo-1552611052-33e04de081de?auto=format&fit=crop&w=600&q=80',
    'Lẩu Riêu Cua Bắp Bò': 'https://images.unsplash.com/photo-1559847844-5315695dadae?auto=format&fit=crop&w=600&q=80',
    'Lẩu Nấm Thập Cẩm': 'https://images.unsplash.com/photo-1512003867696-6d5ce6835040?auto=format&fit=crop&w=600&q=80',
    'Lẩu Cá Kèo Lá Giang': 'https://images.unsplash.com/photo-1519708227418-c8fd9a32b7a2?auto=format&fit=crop&w=600&q=80',
    'Lẩu Mắm Miền Tây': 'https://images.unsplash.com/photo-1565557623262-b51c2513a641?auto=format&fit=crop&w=600&q=80',
    'Lẩu Gà Ớt Hiểm': 'https://images.unsplash.com/photo-1562967914-608f82629710?auto=format&fit=crop&w=600&q=80',
    'Lẩu Hải Sản Chua Cay': 'https://images.unsplash.com/photo-1579871494447-9811cf80d66c?auto=format&fit=crop&w=600&q=80',
    'Lẩu Chay Rau Nấm': 'https://images.unsplash.com/photo-1512621776951-a57141f2eefd?auto=format&fit=crop&w=600&q=80',
    'Rau Muống Xào Tỏi': 'https://images.unsplash.com/photo-1540420773420-3366772f4999?auto=format&fit=crop&w=600&q=80',
    'Cải Thìa Xào Nấm': 'https://images.unsplash.com/photo-1498837167922-ddd27525d352?auto=format&fit=crop&w=600&q=80',
    'Bông Cải Xào Dầu Hào': 'https://images.unsplash.com/photo-1546069901-ba9599a7e63c?auto=format&fit=crop&w=600&q=80',
    'Đậu Que Xào Tỏi': 'https://images.unsplash.com/photo-1543339308-43e59d6b73a6?auto=format&fit=crop&w=600&q=80',
    'Rau Củ Xào Thập Cẩm': 'https://images.unsplash.com/photo-1540189549336-e6e99c3679fe?auto=format&fit=crop&w=600&q=80',
    'Mì Quảng Gà': 'https://images.unsplash.com/photo-1612929633738-8fe44f7ec841?auto=format&fit=crop&w=600&q=80',
    'Chả Giò Hải Sản': 'https://images.unsplash.com/photo-1567620905732-2d1ec7ab7445?auto=format&fit=crop&w=600&q=80',
    'Canh Chua Cá': 'https://images.unsplash.com/photo-1547592180-85f173990554?auto=format&fit=crop&w=600&q=80',
    'Chè Khúc Bạch': 'https://images.unsplash.com/photo-1567620905732-2d1ec7ab7445?auto=format&fit=crop&w=600&q=80'
  };

  function getDishImage(name) {
    if (!name) return FALLBACK_DISH_IMAGE;
    return DISH_IMAGE_MAP[String(name).trim()] || FALLBACK_DISH_IMAGE;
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
    refreshNotifications,
    getDishImage,
    FALLBACK_DISH_IMAGE
  };

  document.addEventListener('DOMContentLoaded', () => {
    initSidebar();
    initDropdowns();
    hydrateHeader();
  });
})();
