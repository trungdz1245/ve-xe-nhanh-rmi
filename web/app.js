// Vé xe nhanh | Client Web Application Logic

const API_BASE = '';

function formatVND(amount) {
  if (amount == null) return '0 ₫';
  return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(amount);
}

function getUser() {
  try {
    const u = localStorage.getItem('bus_user');
    return u ? JSON.parse(u) : null;
  } catch (e) {
    console.warn('[app.js] Lỗi đọc user từ localStorage:', e);
    return null;
  }
}

function setUser(user) {
  try {
    if (user) localStorage.setItem('bus_user', JSON.stringify(user));
    else localStorage.removeItem('bus_user');
  } catch (e) {
    console.warn('[app.js] Lỗi lưu user vào localStorage:', e);
  }
}

function logout() {
  setUser(null);
  window.location.href = 'index.html';
}

function showToast(msg, type = 'info') {
  let toast = document.getElementById('toast');
  if (!toast) {
    toast = document.createElement('div');
    toast.id = 'toast';
    toast.style.cssText = 'position:fixed;bottom:20px;right:20px;padding:12px 20px;border-radius:8px;'
      + 'color:white;font-weight:600;font-size:14px;box-shadow:0 4px 12px rgba(0,0,0,.15);'
      + 'z-index:9999;transition:all .3s ease;font-family:inherit;max-width:320px;';
    document.body.appendChild(toast);
  }
  if (type === 'error')   toast.style.background = '#dc2626';
  else if (type === 'success') toast.style.background = '#059669';
  else if (type === 'warning') toast.style.background = '#d97706';
  else                         toast.style.background = '#2b4eff';
  toast.textContent = msg;
  toast.style.display = 'block';
  toast.style.opacity = '1';
  setTimeout(() => {
    toast.style.opacity = '0';
    setTimeout(() => { toast.style.display = 'none'; }, 300);
  }, 3500);
}

// ══════════════════════════════════════════════════════════════════
// VOICE CALL — HTTP Signaling + WebRTC getUserMedia
// ══════════════════════════════════════════════════════════════════
let callTimer    = null;
let callSeconds  = 0;
let localStream  = null;
let callPeerUser = null;
let callPeerName = null;
let callPeerRole = null;

/**
 * Khởi tạo cuộc gọi từ web:
 *  1. Gửi signal RINGING lên server (server lưu vào CallSignalStore)
 *  2. Hiển thị modal "Đang đổ chuông..."
 *  3. Xin quyền microphone
 */
function initiateVoiceCall(targetUsername, targetName, targetRole) {
  const me = getUser();
  if (!me) return;

  callPeerUser = targetUsername;
  callPeerName = targetName;
  callPeerRole = targetRole;

  fetch('/api/call/signal', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      from:       me.username,
      callerName: me.fullName || me.username,
      callerRole: me.role,
      to:         targetUsername,
      calleeName: targetName,
      status:     'RINGING'
    })
  });

  showCallModal(targetName, targetRole, '📲 Đang đổ chuông...', false);

  if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {
    navigator.mediaDevices.getUserMedia({ audio: true })
      .then(stream => { localStream = stream; })
      .catch(e => console.log('[Call] Mic denied:', e));
  }
}

function showCallModal(name, role, statusText, isIncoming) {
  let modal = document.getElementById('callModal');
  if (!modal) {
    modal = document.createElement('div');
    modal.id = 'callModal';
    modal.className = 'modal-overlay';
    modal.style.zIndex = '2000';
    modal.innerHTML = `
      <div class="modal-content" style="max-width:320px;text-align:center;padding:28px 24px;border-radius:18px;">
        <div style="font-size:2.8rem;margin-bottom:8px;">📞</div>
        <div id="callName"   style="font-size:1.1rem;font-weight:800;color:#0f172a;margin-bottom:3px;"></div>
        <div id="callRole"   style="color:#64748b;font-size:12px;margin-bottom:12px;"></div>
        <div id="callStatus" style="font-weight:700;color:#2563eb;margin-bottom:10px;font-size:.9rem;"></div>
        <div id="callTimer"  style="display:none;font-size:1.5rem;font-weight:800;color:#16a34a;margin-bottom:6px;">00:00</div>
        <div id="callWave"   style="display:none;justify-content:center;gap:4px;height:28px;align-items:flex-end;margin-bottom:14px;">
          ${[1,2,3,4,5,6].map((_, i) => `<span style="display:inline-block;width:5px;border-radius:3px;background:#22c55e;animation:wv .8s ${i*.12}s ease-in-out infinite alternate;"></span>`).join('')}
          <style>@keyframes wv{from{height:4px}to{height:22px}}</style>
        </div>
        <div id="callActions" style="display:flex;justify-content:center;gap:12px;"></div>
      </div>`;
    document.body.appendChild(modal);
  }

  document.getElementById('callName').textContent   = name || 'Người dùng';
  document.getElementById('callRole').textContent   = role ? `(${role})` : '';
  document.getElementById('callStatus').textContent = statusText;
  document.getElementById('callTimer').style.display = 'none';
  document.getElementById('callWave').style.display  = 'none';

  const actions = document.getElementById('callActions');
  if (isIncoming) {
    actions.innerHTML = `
      <button class="btn btn-success btn-round" onclick="acceptCall()" style="padding:10px 20px;">📞 Nhấc Máy</button>
      <button class="btn btn-danger btn-round"  onclick="rejectCall()" style="padding:10px 20px;">❌ Từ Chối</button>`;
  } else {
    actions.innerHTML = `
      <button class="btn btn-danger btn-round" onclick="endCall()" style="padding:10px 24px;">📵 Hủy</button>`;
  }

  modal.style.display = 'flex';
}

/** Người nhận chấp nhận cuộc gọi */
function acceptCall() {
  const me = getUser();
  if (!me || !callPeerUser) return;

  // Báo cho người gọi biết đã được nhấc máy
  fetch('/api/call/signal', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ from: me.username, to: callPeerUser, status: 'ACCEPTED' })
  });

  _startCallUI();

  if (!localStream && navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {
    navigator.mediaDevices.getUserMedia({ audio: true })
      .then(s => { localStream = s; })
      .catch(e => console.log('[Call] Mic denied:', e));
  }
}

/** Người nhận từ chối */
function rejectCall() {
  const me = getUser();
  if (me && callPeerUser) {
    fetch('/api/call/signal', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ from: me.username, to: callPeerUser, status: 'REJECTED' })
    });
  }
  _resetCallState();
  showToast('Đã từ chối cuộc gọi', 'info');
}

/** Kết thúc / hủy cuộc gọi từ cả hai phía */
function endCall() {
  const me = getUser();
  if (me && callPeerUser) {
    fetch('/api/call/signal', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ from: me.username, to: callPeerUser, status: 'ENDED' })
    });
  }
  _resetCallState();
  showToast('Cuộc gọi đã kết thúc', 'info');
}

function _startCallUI() {
  document.getElementById('callStatus').textContent = '🎙️ Đang đàm thoại...';
  document.getElementById('callStatus').style.color = '#16a34a';
  document.getElementById('callTimer').style.display = 'block';
  document.getElementById('callWave').style.display  = 'flex';
  document.getElementById('callActions').innerHTML   =
    `<button class="btn btn-danger btn-round" onclick="endCall()" style="padding:10px 24px;">📵 Kết Thúc</button>`;

  callSeconds = 0;
  if (callTimer) clearInterval(callTimer);
  callTimer = setInterval(() => {
    callSeconds++;
    const m = String(Math.floor(callSeconds / 60)).padStart(2, '0');
    const s = String(callSeconds % 60).padStart(2, '0');
    document.getElementById('callTimer').textContent = `${m}:${s}`;
  }, 1000);
}

function _resetCallState() {
  if (callTimer) { clearInterval(callTimer); callTimer = null; }
  if (localStream) { localStream.getTracks().forEach(t => t.stop()); localStream = null; }
  const modal = document.getElementById('callModal');
  if (modal) modal.style.display = 'none';
  callPeerUser = callPeerName = callPeerRole = null;
}

/**
 * Polling mỗi 3 giây để kiểm tra cuộc gọi đến / trạng thái cuộc gọi.
 * Server dùng CallSignalStore để lưu và lấy signal.
 */
function startCallSignalPolling() {
  const me = getUser();
  if (!me) return;

  setInterval(() => {
    fetch(`/api/call/signal?user=${encodeURIComponent(me.username)}`)
      .then(r => r.json())
      .then(res => {
        if (!res || !res.data) return;
        const sig    = res.data;
        const status = sig.status || res.status || '';

        if (status === 'RINGING' && sig.from !== me.username) {
          // Có cuộc gọi đến
          callPeerUser = sig.from;
          callPeerName = sig.callerName || sig.from;
          callPeerRole = sig.callerRole || '';
          showCallModal(callPeerName, callPeerRole, '📲 Cuộc gọi đến...', true);

        } else if (status === 'ACCEPTED') {
          // Người kia đã nhấc máy
          const modal = document.getElementById('callModal');
          if (modal && modal.style.display === 'flex') _startCallUI();

        } else if (status === 'REJECTED') {
          const modal = document.getElementById('callModal');
          if (modal && modal.style.display === 'flex') {
            _resetCallState();
            showToast('📵 Cuộc gọi bị từ chối', 'warning');
          }
        } else if (status === 'ENDED') {
          const modal = document.getElementById('callModal');
          if (modal && modal.style.display === 'flex') {
            _resetCallState();
            showToast('📵 Cuộc gọi đã kết thúc', 'info');
          }
        }
      }).catch(() => {});
  }, 3000);
}

// ══════════════════════════════════════════════════════════════════
// NOTIFICATION WIDGET — FAB Button + Drawer
// ══════════════════════════════════════════════════════════════════
let _notifList = [];
let _notifSeenIds = new Set();
let _notifFirstLoad = true;
let _notifOpen = false;

function escapeNotifHtml(str) {
  return String(str == null ? '' : str)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;')
    .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function isNotifRead(n) { return Boolean(n && (n.read === true || n.isRead === true)); }

function injectNotificationStyles() {
  if (document.getElementById('notifWidgetStyles')) return;
  const style = document.createElement('style');
  style.id = 'notifWidgetStyles';
  style.textContent = `
    .notif-fab{position:fixed;right:18px;bottom:18px;z-index:9990;width:44px;height:44px;border-radius:50%;border:none;
      background:linear-gradient(135deg,#2b4eff,#4f6fff);color:#fff;font-size:1.1rem;cursor:pointer;
      box-shadow:0 8px 22px rgba(43,78,255,.38);display:flex;align-items:center;justify-content:center;
      transition:transform .18s,box-shadow .18s;}
    .notif-fab:hover{transform:translateY(-2px);box-shadow:0 12px 26px rgba(43,78,255,.48);}
    .notif-badge{position:absolute;top:-3px;right:-3px;min-width:19px;height:19px;padding:0 5px;
      border-radius:99px;background:#ff5a36;color:#fff;font-size:.66rem;font-weight:800;line-height:19px;
      text-align:center;border:2px solid #fff;display:none;}
    .notif-drawer{position:fixed;right:18px;bottom:72px;z-index:9990;width:340px;max-width:calc(100vw - 32px);
      max-height:420px;background:#fff;border:1px solid #e2e8f2;border-radius:16px;
      box-shadow:0 18px 44px rgba(11,27,63,.2);display:none;flex-direction:column;overflow:hidden;font-family:inherit;}
    .notif-drawer.open{display:flex;}
    .notif-drawer-head{padding:12px 14px;background:#f5f7fc;border-bottom:1px solid #e2e8f2;
      display:flex;align-items:center;justify-content:space-between;}
    .notif-read-all{background:transparent;border:none;color:#2b4eff;font-size:.74rem;font-weight:700;cursor:pointer;padding:2px 6px;}
    .notif-list{overflow-y:auto;max-height:350px;}
    .notif-item{padding:11px 14px;border-bottom:1px solid #edf1f9;cursor:pointer;transition:background .15s;}
    .notif-item:hover{background:#f5f7fc;}.notif-item.unread{background:#eef2ff;}
    .notif-item-top{display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:3px;}
    .notif-item-title{font-size:.82rem;font-weight:800;color:#0f1b33;}
    .notif-dot{width:8px;height:8px;border-radius:50%;background:#2b4eff;flex-shrink:0;}
    .notif-item-content{font-size:.78rem;color:#3b4863;line-height:1.4;}
    .notif-item-time{font-size:.68rem;color:#6b7893;margin-top:4px;}
    .notif-empty{padding:28px 16px;text-align:center;color:#6b7893;font-size:.82rem;}`;
  document.head.appendChild(style);
}

function renderNotificationWidget() {
  const badge  = document.getElementById('notifUnreadBadge');
  const listEl = document.getElementById('notifListBox');
  if (!badge || !listEl) return;

  const unreadCount = _notifList.filter(n => !isNotifRead(n)).length;
  badge.textContent = unreadCount > 99 ? '99+' : String(unreadCount);
  badge.style.display = unreadCount > 0 ? 'block' : 'none';

  if (!_notifList.length) {
    listEl.innerHTML = '<div class="notif-empty">🔔 Chưa có thông báo nào</div>';
    return;
  }

  listEl.innerHTML = _notifList.map(n => {
    const read = isNotifRead(n);
    return `<div class="notif-item ${read ? '' : 'unread'}" onclick="markNotifRead(${n.notificationId})">
      <div class="notif-item-top">
        <span class="notif-item-title">${escapeNotifHtml(n.title || 'Thông báo')}</span>
        ${read ? '' : '<span class="notif-dot"></span>'}
      </div>
      <div class="notif-item-content">${escapeNotifHtml(n.content || '')}</div>
      <div class="notif-item-time">${escapeNotifHtml(n.createdAt || '')}</div>
    </div>`;
  }).join('');
}

function fetchNotifications() {
  const me = getUser();
  if (!me || !me.userId) return;
  fetch(`/api/notifications?userId=${encodeURIComponent(me.userId)}`)
    .then(r => r.json())
    .then(res => {
      if (!res || res.status !== 'SUCCESS' || !Array.isArray(res.data)) return;
      _notifList = res.data;
      if (_notifFirstLoad) {
        _notifList.forEach(n => _notifSeenIds.add(n.notificationId));
        _notifFirstLoad = false;
      } else {
        _notifList.forEach(n => {
          if (!_notifSeenIds.has(n.notificationId)) {
            _notifSeenIds.add(n.notificationId);
            if (!isNotifRead(n)) showToast(`🔔 ${n.title || 'Thông báo'}: ${n.content || ''}`, 'info');
          }
        });
      }
      renderNotificationWidget();
    }).catch(() => {});
}

function toggleNotifDrawer() {
  _notifOpen = !_notifOpen;
  const drawer = document.getElementById('notifDrawer');
  if (drawer) drawer.classList.toggle('open', _notifOpen);
  if (_notifOpen) fetchNotifications();
}

function markNotifRead(notificationId) {
  const target = _notifList.find(n => n.notificationId === notificationId);
  if (!target || isNotifRead(target)) return;
  target.read = target.isRead = true;
  renderNotificationWidget();
  fetch('/api/notifications/read', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ notificationId })
  }).catch(() => {});
}

function markAllNotifsRead() {
  const me = getUser();
  if (!me || !me.userId) return;
  _notifList.forEach(n => { n.read = n.isRead = true; });
  renderNotificationWidget();
  fetch('/api/notifications/read', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ userId: me.userId, markAll: true })
  }).catch(() => {});
}

function initNotificationWidget() {
  const me = getUser();
  if (!me || !me.userId || document.getElementById('notifFabBtn')) return;
  injectNotificationStyles();

  const btn = document.createElement('button');
  btn.id = 'notifFabBtn';
  btn.className = 'notif-fab';
  btn.title = 'Thông báo hệ thống';
  btn.innerHTML = '🔔<span id="notifUnreadBadge" class="notif-badge">0</span>';
  btn.onclick = toggleNotifDrawer;

  const drawer = document.createElement('div');
  drawer.id = 'notifDrawer';
  drawer.className = 'notif-drawer';
  drawer.innerHTML = `
    <div class="notif-drawer-head">
      <b>🔔 Thông báo</b>
      <button class="notif-read-all" onclick="markAllNotifsRead()">Đánh dấu đã đọc hết</button>
    </div>
    <div id="notifListBox" class="notif-list">
      <div class="notif-empty">Đang tải thông báo...</div>
    </div>`;

  document.body.appendChild(btn);
  document.body.appendChild(drawer);

  fetchNotifications();
  setInterval(fetchNotifications, 5000);
}

document.addEventListener('DOMContentLoaded', () => {
  if (getUser()) {
    startCallSignalPolling();
    initNotificationWidget();
  }
});
