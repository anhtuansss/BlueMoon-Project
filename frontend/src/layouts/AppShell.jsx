import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Alert, Button, Field, Icon, inputClass, Modal, Toast, useToast } from '../components/ui';
import { authService } from '../services/authService';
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
  const [profile, setProfile] = useState(false);
  const [changePwOpen, setChangePwOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);

  const navigate = useNavigate();
  const location = useLocation();
  const user = authService.getUser();
  const role = user?.role;
  const displayName = user?.fullName || user?.username || 'Người dùng';
  const initials = initialsOf(displayName);
  const segment = location.pathname.split('/')[1] || (role === 'RESIDENT' ? 'resident-portal' : 'dashboard');
  const { message, show } = useToast();

  const navigation =
    role === 'RESIDENT'
      ? residentNavigation
      : role === 'BQT'
        ? [...staffNavigation, ['Hệ thống', [['accounts', 'Tài khoản', 'users']]]]
        : staffNavigation;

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
    return () => {
      active = false;
    };
  }, [location.pathname]);

  const item = (path, text, icon) => (
    <NavLink
      key={path}
      to={`/${path}`}
      onClick={() => setOpen(false)}
      className={({ isActive }) =>
        `flex h-10 items-center gap-3 rounded-ui px-3 text-sm font-semibold transition ${
          isActive ? 'bg-soft text-soft-ink' : 'text-mute hover:bg-soft/60'
        }`
      }
    >
      <Icon name={icon} className="w-5 text-lg" />
      <span className="flex-1">{text}</span>
      {path === 'notices' && unreadCount > 0 && (
        <span className="rounded-full bg-primary px-2 py-0.5 text-[11px] font-bold text-white">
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
          className="fixed inset-0 z-30 bg-slate-950/30 lg:hidden"
          aria-label="Đóng menu"
          onClick={() => setOpen(false)}
        />
      )}
      <aside
        className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col border-r border-line bg-surface transition-transform lg:translate-x-0 ${
          open ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex h-[72px] items-center gap-3 px-5">
          <span className="flex size-10 items-center justify-center rounded-ui bg-primary text-xl text-white">
            <Icon name="building" />
          </span>
          <span>
            <b className="block text-lg tracking-tight">BlueMoon</b>
            <small className="text-[11px] text-mute">Quản lý chung cư</small>
          </span>
        </div>
        <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-2" aria-label="Điều hướng chính">
          {navigation.map(([group, items]) => (
            <div key={group} className="space-y-1">
              {group && <p className="px-3 pt-4 pb-1 text-[11px] font-bold tracking-wider text-mute uppercase">{group}</p>}
              {items.map(([path, text, icon]) => item(path, text, icon))}
            </div>
          ))}
        </nav>
        <div className="border-t border-line p-3">
          <div className="flex items-center gap-3 p-2">
            <span className="flex size-9 items-center justify-center rounded-full bg-soft text-xs font-bold text-soft-ink">
              {initials}
            </span>
            <span className="min-w-0">
              <b className="block truncate text-sm">{displayName}</b>
              <small className="text-xs text-mute">{roleLabels[role] || ''}</small>
            </span>
          </div>
          <button
            onClick={handleLogout}
            className="flex h-10 w-full items-center gap-3 rounded-ui px-3 text-sm font-semibold text-mute hover:bg-soft"
          >
            <Icon name="logout" className="text-lg" />
            Đăng xuất
          </button>
        </div>
      </aside>

      <div className="lg:pl-64">
        <header className="sticky top-0 z-20 flex h-[72px] items-center justify-between border-b border-line bg-surface/95 px-4 backdrop-blur sm:px-6">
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
            <button
              type="button"
              onClick={() => navigate('/notices')}
              aria-label="Thông báo"
              className="relative flex size-10 items-center justify-center rounded-ui border border-line text-mute hover:bg-soft"
            >
              <Icon name="bell" />
              {unreadCount > 0 && (
                <span className="absolute top-1.5 right-1.5 flex min-w-4 items-center justify-center rounded-full bg-accent px-1 text-[10px] font-bold text-white">
                  {unreadCount > 99 ? '99+' : unreadCount}
                </span>
              )}
            </button>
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
        <main className="p-4 sm:p-6">
          <Outlet />
        </main>
      </div>

      {changePwOpen && (
        <ChangePasswordModal
          onClose={() => setChangePwOpen(false)}
          onChanged={() => {
            setChangePwOpen(false);
            show('Đổi mật khẩu thành công.');
          }}
        />
      )}
      <Toast message={message} />
    </div>
  );
}

function ChangePasswordModal({ onClose, onChanged }) {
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
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Hủy
          </Button>
          <Button onClick={submit} disabled={saving}>
            {saving ? 'Đang lưu...' : 'Đổi mật khẩu'}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4">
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
