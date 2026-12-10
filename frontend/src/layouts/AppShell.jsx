import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Alert, Button, Field, Icon, inputClass, Modal, Toast, useToast } from '../components/ui';
import { authService } from '../services/authService';
import { NotificationBell } from '../components/layout/NotificationBell';
import { notificationService } from '../services/notificationService';

const contactGroup = ['Liên lạc', [['notices', 'Thông báo', 'bell'], ['issues', 'Phản ánh', 'message']]];

const staffNavigation = [
  ['', [['dashboard', 'Trang chủ', 'home']]],
  ['Cư dân', [['apartments', 'Căn hộ', 'building'], ['residents', 'Hộ gia đình & cư dân', 'users'], ['residency', 'Biến động cư trú', 'move']]],
  ['Thu phí', [['fees', 'Khoản thu', 'receipt'], ['payments', 'Thanh toán', 'wallet'], ['reports', 'Thống kê', 'chart']]],
  contactGroup,
];

const residentNavigation = [
  ['', [['resident-portal', 'Hồ sơ của tôi', 'home'], ['apartments', 'Căn hộ', 'building']]],
  ['Thu phí', [['fees', 'Khoản thu', 'receipt'], ['payments', 'Thanh toán', 'wallet']]],
  contactGroup,
];

const roleLabels = { BQT: 'Ban quản trị', NV: 'Nhân viên', RESIDENT: 'Cư dân' };

const initialsOf = (name) =>
  name
    .trim()
    .split(/\s+/)
    .slice(-2)
    .map((w) => w[0])
    .join('')
    .toUpperCase() || '?';

const labels = {
  dashboard: 'Tổng quan',
  'resident-portal': 'Hồ sơ của tôi',
  apartments: 'Căn hộ',
  residents: 'Hộ gia đình & cư dân',
  residency: 'Biến động cư trú',
  fees: 'Khoản thu',
  payments: 'Thanh toán',
  reports: 'Thống kê',
  notices: 'Thông báo',
  issues: 'Phản ánh',
  accounts: 'Tài khoản',
};

export function AppShell() {
  const [open, setOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem('bm-sidebar-collapsed') === '1');
  const toggleCollapsed = () => setCollapsed((value) => { localStorage.setItem('bm-sidebar-collapsed', value ? '0' : '1'); return !value; });
  const [profile, setProfile] = useState(false);
  const user = authService.getUser();
  // Tài khoản mới/đã được cấp mật khẩu tạm phải tự đổi mật khẩu ngay lần đầu đăng nhập
  const [forcePwChange, setForcePwChange] = useState(!!user?.mustChangePassword);
  const [changePwOpen, setChangePwOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);

  const navigate = useNavigate();
  const location = useLocation();
  const role = user?.role;
  const displayName = user?.fullName || user?.username || 'Người dùng';
  const initials = initialsOf(displayName);
  const segment = location.pathname.split('/')[1] || (role === 'RESIDENT' ? 'resident-portal' : 'dashboard');
  const { message, show } = useToast();

  const navigation =
    role === 'RESIDENT'
      ? residentNavigation
      : [...staffNavigation, ['Hệ thống', [['accounts', role === 'NV' ? 'Tài khoản cư dân' : 'Tài khoản', 'users']]]];

  useEffect(() => {
    let active = true;
    const loadUnread = async () => {
      if (!authService.isAuthenticated()) return;
      try {
        const res = await notificationService.getUnreadCount();
        if (active) setUnreadCount(res?.unreadCount ?? 0);
      } catch {
        // Giữ 0 nếu chưa lấy được
      }
    };
    loadUnread();
    window.addEventListener('notifications-changed', loadUnread);
    return () => {
      active = false;
      window.removeEventListener('notifications-changed', loadUnread);
    };
  }, [location.pathname]);

  const item = (path, text, icon) => (
    <NavLink
      key={path}
      to={`/${path}`}
      onClick={() => setOpen(false)}
      title={collapsed ? text : undefined}
      aria-label={collapsed ? text : undefined}
      className={({ isActive }) =>
        `relative flex h-9 items-center gap-3 rounded-lg border border-l-[3px] border-transparent pr-3 pl-2.5 text-sm font-medium transition duration-150 ${collapsed ? 'lg:justify-center lg:px-0' : ''} ${
          isActive
            ? 'border-white/10 border-l-moon bg-midnight-2 font-semibold text-white'
            : 'text-slate-300 hover:bg-white/5 hover:text-white'
        }`
      }
    >
      <Icon name={icon} className="w-5 text-lg" />
      <span className={`flex-1 ${collapsed ? 'lg:hidden' : ''}`}>{text}</span>
      {path === 'notices' && unreadCount > 0 && (
        <span className={`rounded-full bg-moon px-2 py-0.5 text-xs font-bold text-midnight ${collapsed ? 'lg:absolute lg:top-0 lg:right-1 lg:px-1.5 lg:py-0' : ''}`}>
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </NavLink>
  );

  const handleLogout = async () => {
    await authService.logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="min-h-screen bg-canvas">
      {open && (
        <button
          className="fixed inset-0 z-30 bg-midnight/40 lg:hidden"
          aria-label="Đóng menu"
          onClick={() => setOpen(false)}
        />
      )}
      <aside
        className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col bg-midnight text-white transition-[transform,width] duration-200 lg:translate-x-0 ${collapsed ? 'lg:w-[72px]' : ''} ${
          open ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className={`flex h-14 shrink-0 items-center gap-3 px-5 ${collapsed ? 'lg:justify-center lg:px-0' : ''}`}>
          <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-moon text-lg text-midnight shadow-[0_0_0_4px_rgba(227,176,75,0.18)]">
            <Icon name="building" />
          </span>
          <span className={`min-w-0 leading-tight ${collapsed ? 'lg:hidden' : ''}`}>
            <b className="block text-base tracking-tight">BlueMoon</b>
            <small className="text-xs text-slate-400">Quản lý chung cư</small>
          </span>
        </div>
        <nav className={`bm-hide-scrollbar min-h-0 flex-1 space-y-0.5 overflow-y-auto px-3 py-1 ${collapsed ? 'lg:px-2' : ''}`} aria-label="Điều hướng chính">
          {navigation.map(([group, items]) => (
            <div key={group} className="space-y-0.5">
              {group && <p className={`px-3 pt-3 pb-0.5 text-xs font-medium text-slate-400 ${collapsed ? 'lg:hidden' : ''}`}>{group}</p>}
              {group && collapsed && <div className="mx-3 mt-2 hidden border-t border-white/10 lg:block" />}
              {items.map(([path, text, icon]) => item(path, text, icon))}
            </div>
          ))}
        </nav>
        <div className="shrink-0 border-t border-white/10 p-2">
          <div className={`flex items-center gap-2 px-1 py-1 ${collapsed ? 'lg:flex-col' : ''}`}>
            <span title={displayName} className="flex size-8 shrink-0 items-center justify-center rounded-full bg-midnight-2 text-xs font-bold text-moon ring-1 ring-white/15">
              {initials}
            </span>
            <span className={`min-w-0 flex-1 leading-tight ${collapsed ? 'lg:hidden' : ''}`}>
              <b className="block truncate text-sm">{displayName}</b>
              <small className="text-xs text-slate-400">{roleLabels[role] || ''}</small>
            </span>
            <button
              onClick={handleLogout}
              title="Đăng xuất"
              aria-label="Đăng xuất"
              className="flex size-8 shrink-0 items-center justify-center rounded-ui text-lg text-slate-300 transition hover:bg-white/10 hover:text-white"
            >
              <Icon name="logout" />
            </button>
          </div>
          <button
            type="button"
            onClick={toggleCollapsed}
            aria-label={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'}
            aria-pressed={collapsed}
            title={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'}
            className={`mt-1 hidden h-8 w-full items-center gap-3 rounded-ui px-3 text-sm text-slate-400 transition hover:bg-white/5 hover:text-white lg:flex ${collapsed ? 'lg:justify-center lg:px-0' : ''}`}
          >
            <Icon name={collapsed ? 'expand' : 'collapse'} className="w-5 text-lg" />
            <span className={collapsed ? 'lg:hidden' : ''}>Thu gọn</span>
          </button>
        </div>
      </aside>

      <div className={`transition-[padding] duration-200 ${collapsed ? 'lg:pl-[72px]' : 'lg:pl-64'}`}>
        <header className="sticky top-0 z-20 flex h-[72px] items-center justify-between border-b border-line bg-canvas/85 px-4 backdrop-blur sm:px-8">
          <div className="flex items-center gap-3">
            <button className="text-xl lg:hidden" onClick={() => setOpen(true)} aria-label="Mở menu">
              <Icon name="menu" />
            </button>
            <div className="text-sm">
              <span className="text-mute">Trang chủ</span>
              <span className="mx-2 text-line">/</span>
              <b>{labels[segment] || 'BlueMoon'}</b>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <NotificationBell unreadCount={unreadCount} />
            <div className="relative">
              <button
                type="button"
                onClick={() => setProfile(!profile)}
                className="flex size-10 items-center justify-center rounded-full bg-soft text-xs font-bold text-soft-ink"
              >
                {initials}
              </button>
              {profile && (
                <div className="absolute top-12 right-0 w-56 rounded-ui border border-line bg-surface p-2 shadow-lg">
                  <div className="border-b border-line px-2 py-1.5">
                    <p className="truncate text-sm font-semibold">{displayName}</p>
                    <p className="text-xs text-mute">{roleLabels[role] || ''}</p>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      setProfile(false);
                      setChangePwOpen(true);
                    }}
                    className="mt-1 w-full rounded-ui px-2 py-2 text-left text-sm hover:bg-soft"
                  >
                    Đổi mật khẩu
                  </button>
                  <button
                    type="button"
                    onClick={handleLogout}
                    className="w-full rounded-ui px-2 py-2 text-left text-sm text-bad hover:bg-bad-soft"
                  >
                    Đăng xuất
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>
        <main className="mx-auto max-w-[1400px] p-4 sm:p-8">
          <div key={location.pathname} className="bm-page">
            <Outlet />
          </div>
        </main>
      </div>

      {(changePwOpen || forcePwChange) && (
        <ChangePasswordModal
          forced={forcePwChange}
          onClose={() => {
            if (!forcePwChange) setChangePwOpen(false);
          }}
          onChanged={() => {
            setChangePwOpen(false);
            setForcePwChange(false);
            show('Đổi mật khẩu thành công.');
          }}
        />
      )}
      <Toast message={message} />
    </div>
  );
}

function ChangePasswordModal({ onClose, onChanged, forced = false }) {
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    if (!currentPassword) {
      return setError('Vui lòng nhập mật khẩu hiện tại.');
    }
    if (!newPassword || newPassword.length < 6) {
      return setError('Mật khẩu mới phải có ít nhất 6 ký tự.');
    }
    if (newPassword !== confirmPassword) {
      return setError('Xác nhận mật khẩu mới không khớp.');
    }

    setSaving(true);
    setError('');
    try {
      await authService.changePassword(currentPassword, newPassword);
      onChanged();
    } catch (err) {
      setError(err.message || 'Không thể đổi mật khẩu.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      title="Đổi mật khẩu"
      onClose={onClose}
      footer={
        <>
          {!forced && (
            <Button variant="secondary" onClick={onClose} disabled={saving}>
              Hủy
            </Button>
          )}
          <Button onClick={submit} disabled={saving}>
            {saving ? 'Đang lưu...' : 'Đổi mật khẩu'}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4">
        {forced && (
          <Alert tone="warn" title="Cần đổi mật khẩu">
            Đây là lần đăng nhập đầu tiên. Vui lòng tự đặt mật khẩu mới để tiếp tục.
          </Alert>
        )}
        {error && <Alert tone="bad" title="Không thể đổi mật khẩu">{error}</Alert>}
        <Field label="Mật khẩu hiện tại">
          <input
            type="password"
            value={currentPassword}
            onChange={(e) => setCurrentPassword(e.target.value)}
            className={inputClass}
          />
        </Field>
        <Field label="Mật khẩu mới">
          <input
            type="password"
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            className={inputClass}
            placeholder="Tối thiểu 6 ký tự"
          />
        </Field>
        <Field label="Nhập lại mật khẩu mới">
          <input
            type="password"
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            className={inputClass}
          />
        </Field>
      </form>
    </Modal>
  );
}

export default AppShell;
