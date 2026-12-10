import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Icon } from '../ui';
import { authService } from '../../services/authService';
import { notificationService } from '../../services/notificationService';

const TYPE_DOT = {
  FEE_REMINDER: 'bg-warn',
  PAYMENT_CONFIRMED: 'bg-ok',
  DONATION_RECEIVED: 'bg-ok',
  PAYMENT_FAILED: 'bg-bad',
};

/** "5 phút trước", "Hôm qua", hoặc ngày đầy đủ khi đã lâu. */
function relativeTime(value) {
  const date = new Date(value);
  if (!value || Number.isNaN(date.getTime())) return '';
  const minutes = Math.round((Date.now() - date.getTime()) / 60000);
  if (minutes < 1) return 'Vừa xong';
  if (minutes < 60) return `${minutes} phút trước`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `${hours} giờ trước`;
  const days = Math.round(hours / 24);
  if (days === 1) return 'Hôm qua';
  if (days < 7) return `${days} ngày trước`;
  return date.toLocaleDateString('vi-VN');
}

/**
 * Nút chuông ở thanh trên: bấm để xem vài thông báo mới nhất của chính người dùng,
 * "Xem tất cả" mở trang Thông báo đầy đủ. Dùng đúng API thông báo hiện có.
 */
export function NotificationBell({ unreadCount }) {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const rootRef = useRef(null);
  const navigate = useNavigate();
  const accountId = authService.getUser()?.accountId;

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await notificationService.getNotifications({ page: 0, size: 20 });
      const rows = Array.isArray(res?.items) ? res.items : Array.isArray(res) ? res : [];
      setItems(rows.filter((row) => String(row.accountId) === String(accountId)).slice(0, 5));
    } catch (err) {
      setError(err.message || 'Không tải được thông báo.');
    } finally {
      setLoading(false);
    }
  }, [accountId]);

  useEffect(() => {
    if (!open) return undefined;
    const onPointer = (event) => {
      if (rootRef.current && !rootRef.current.contains(event.target)) setOpen(false);
    };
    const onKey = (event) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', onPointer);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onPointer);
      document.removeEventListener('keydown', onKey);
    };
  }, [open]);

  const toggle = () => {
    if (!open) load();
    setOpen((value) => !value);
  };

  const openItem = async (row) => {
    setOpen(false);
    if (!row.isRead) {
      try {
        await notificationService.markAsRead(row.id);
      } catch {
        // Không chặn việc chuyển trang nếu chưa đánh dấu được
      }
    }
    navigate('/notices');
  };

  const markAll = async () => {
    try {
      await notificationService.markAllAsRead();
      setItems((rows) => rows.map((row) => ({ ...row, isRead: true })));
    } catch (err) {
      setError(err.message || 'Không đánh dấu được.');
    }
  };

  return (
    <div className="relative" ref={rootRef}>
      <button
        type="button"
        onClick={toggle}
        aria-label={unreadCount > 0 ? `Thông báo, ${unreadCount} chưa đọc` : 'Thông báo'}
        aria-haspopup="dialog"
        aria-expanded={open}
        className="relative flex size-10 items-center justify-center rounded-full border border-line text-mute hover:bg-soft"
      >
        <Icon name="bell" />
        {unreadCount > 0 && (
          <span className="absolute -top-0.5 -right-0.5 flex min-w-4 items-center justify-center rounded-full bg-primary px-1 text-xs font-bold text-white">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div
          role="dialog"
          aria-label="Thông báo mới nhất"
          className="bm-pop absolute top-12 right-0 z-30 w-[min(380px,calc(100vw-2rem))] overflow-hidden rounded-[10px] border border-line bg-surface shadow-xl"
        >
          <div className="flex items-center justify-between px-4 pt-3.5 pb-2">
            <h2 className="font-bold">Thông báo</h2>
            {items.some((row) => !row.isRead) && (
              <button type="button" onClick={markAll} className="text-sm font-medium text-primary hover:underline">
                Đánh dấu đã đọc
              </button>
            )}
          </div>

          {loading && (
            <div className="space-y-3 px-4 pb-4" role="status" aria-label="Đang tải thông báo">
              {[0, 1, 2].map((i) => (
                <div key={i} className="space-y-1.5">
                  <div className="h-3.5 w-3/4 animate-pulse rounded-sm bg-slate-200" />
                  <div className="h-3 w-1/2 animate-pulse rounded-sm bg-slate-100" />
                </div>
              ))}
            </div>
          )}
          {!loading && error && <p className="px-4 pb-4 text-sm text-bad">{error}</p>}
          {!loading && !error && items.length === 0 && (
            <p className="px-4 pb-6 pt-2 text-sm text-mute">Bạn chưa có thông báo nào.</p>
          )}
          {!loading && !error && items.length > 0 && (
            <ul className="max-h-[360px] divide-y divide-line overflow-y-auto border-t border-line">
              {items.map((row) => (
                <li key={row.id}>
                  <button
                    type="button"
                    onClick={() => openItem(row)}
                    className="flex w-full gap-3 px-4 py-3 text-left hover:bg-canvas"
                  >
                    <span
                      aria-hidden
                      className={`mt-1.5 size-2 shrink-0 rounded-full ${row.isRead ? 'bg-transparent' : TYPE_DOT[row.notificationType] || 'bg-primary'}`}
                    />
                    <span className="min-w-0 flex-1">
                      <span className={`block truncate text-sm ${row.isRead ? 'text-mute' : 'font-semibold text-ink'}`}>{row.title}</span>
                      <span className="mt-0.5 block line-clamp-1 text-xs text-mute">{row.content}</span>
                      <span className="mt-1 block text-xs text-mute">{relativeTime(row.sentAt)}</span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}

          <button
            type="button"
            onClick={() => {
              setOpen(false);
              navigate('/notices');
            }}
            className="block w-full border-t border-line bg-canvas/60 px-4 py-3 text-center text-sm font-semibold text-primary hover:bg-soft"
          >
            Xem tất cả thông báo
          </button>
        </div>
      )}
    </div>
  );
}
