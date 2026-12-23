/**
 * Vé xe nhanh — Real Scannable QR Renderer & Payment Badge Helper
 * Uses local offline qrcode-generator (ISO/IEC 18004, Reed-Solomon EC level M).
 */
(function (global) {
  function utf8Bytes(str) {
    if (typeof TextEncoder !== 'undefined') return Array.from(new TextEncoder().encode(str));
    return unescape(encodeURIComponent(str)).split('').map(c => c.charCodeAt(0));
  }

  global.buildQrDataUrl = function (text, sizePx) {
    const size = sizePx || 200;
    const payload = String(text || 'VXN-TICKET');
    const qr = global.qrcode(0, 'M');
    // Support UTF-8 strings safely
    qr.addData(payload, 'Byte');
    qr.make();

    const count = qr.getModuleCount();
    const quiet = 4; // standard quiet zone (4 modules)
    const totalModules = count + quiet * 2;
    const cell = Math.max(2, Math.floor(size / totalModules));
    const dim = totalModules * cell;

    const canvas = document.createElement('canvas');
    canvas.width = dim;
    canvas.height = dim;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(0, 0, dim, dim);
    ctx.fillStyle = '#0C2D48'; // Deep Ocean Navy (high contrast, camera-scannable)
    for (let r = 0; r < count; r++) {
      for (let c = 0; c < count; c++) {
        if (qr.isDark(r, c)) {
          ctx.fillRect((c + quiet) * cell, (r + quiet) * cell, cell, cell);
        }
      }
    }
    return canvas.toDataURL('image/png');
  };

  global.renderQrCode = function (target, text, sizePx, altText) {
    const el = typeof target === 'string' ? document.getElementById(target) : target;
    if (!el) return;
    try {
      const url = global.buildQrDataUrl(text, sizePx || 196);
      const px = sizePx || 196;
      el.innerHTML = `<img src="${url}" width="${px}" height="${px}" alt="${(altText || 'Mã QR Vé xe nhanh').replace(/"/g, '&quot;')}" style="display:block;margin:0 auto;border-radius:10px;border:1px solid #e2e8f0;background:#fff;padding:6px;image-rendering:pixelated;" />`;
    } catch (e) {
      el.innerHTML = `<div style="color:#dc2626;font-size:.82rem;">Không tạo được mã QR: ${e.message}</div>`;
    }
  };

  global.buildQrSvgFallback = function (text, sizePx) {
    const qr = global.qrcode(0, 'M');
    qr.addData(String(text || 'VXN'), 'Byte');
    qr.make();
    return qr.createSvgTag({ cellSize: 4, margin: 4 });
  };

  global.isPaidOnBoard = function (b) {
    return b && b.paymentProvider === 'PAY_ON_BOARD' && b.paymentStatus === 'SUCCESS';
  };

  global.isPendingPayOnBoard = function (b) {
    return b && b.status === 'CONFIRMED' && b.paymentProvider === 'PAY_ON_BOARD' && b.paymentStatus !== 'SUCCESS' && b.paymentStatus !== 'FAILED';
  };

  global.paymentBadgeHtml = function (b) {
    if (!b) return '';
    if (b.status === 'CANCELLED') return '<span class="badge badge-danger">Đã hủy</span>';
    if (b.status === 'EXPIRED') return '<span class="badge badge-danger">Hết hạn</span>';
    if (b.paymentStatus === 'SUCCESS') {
      if (b.paymentProvider === 'PAY_ON_BOARD') {
        return '<span class="badge badge-success">✓ Đã thu khi lên xe</span>';
      }
      return '<span class="badge badge-success">✓ Đã thanh toán QR</span>';
    }
    if (b.paymentProvider === 'PAY_ON_BOARD' && b.status === 'CONFIRMED') {
      return '<span class="badge badge-warning">💵 Thanh toán khi lên xe (Chưa thu)</span>';
    }
    if (b.status === 'PENDING') {
      return '<span class="badge badge-warning">⏱ Chờ thanh toán QR (30p)</span>';
    }
    return '<span class="badge badge-warning">⏳ Chờ thanh toán</span>';
  };

  global.paymentMethodLabel = function (b) {
    if (!b) return '—';
    const cancelledSuffix = b.status === 'CANCELLED' ? ' — Vé đã hủy' : (b.status === 'EXPIRED' ? ' — Hết hạn' : '');
    if (b.paymentProvider === 'PAY_ON_BOARD') {
      return (b.paymentStatus === 'SUCCESS' ? 'Thanh toán khi lên xe (Đã thu tiền)' : 'Thanh toán khi lên xe (Chưa thu tiền)') + cancelledSuffix;
    }
    if (b.paymentStatus === 'SUCCESS') return 'Thanh toán trực tiếp QR (Đã thanh toán)' + cancelledSuffix;
    if (b.status === 'CANCELLED') return 'Đã hủy';
    return 'Thanh toán trực tiếp QR (Chờ thanh toán)' + cancelledSuffix;
  };
})(window);
