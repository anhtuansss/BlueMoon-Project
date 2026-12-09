import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { Alert, Button, Field, Icon, inputClass } from '../../components/ui';
import { authService } from '../../services/authService';

/**
 * Trang Đăng nhập (Thành viên 1 - Nguyên - F01).
 * Hỗ trợ ghi nhớ phiên và chuyển hướng theo vai trò (BQT/NV -> /dashboard, RESIDENT -> /resident-portal).
 */
export function LoginPage() {
  const [user, setUser] = useState(() => authService.getRememberedUsername());
  const [password, setPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(true);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();

  if (authService.isAuthenticated()) {
    return <Navigate to={authService.getHomeRoute()} replace />;
  }

  const submit = async (e) => {
    e.preventDefault();
    if (!user.trim() || !password.trim()) {
      return setError('Vui lòng nhập tên đăng nhập và mật khẩu.');
    }
    if (password.length < 6) {
      return setError('Mật khẩu cần có ít nhất 6 ký tự.');
    }

    try {
      setLoading(true);
      setError('');
      const data = await authService.login(user.trim(), password, rememberMe);
      navigate(authService.getHomeRoute(data?.role), { replace: true });
    } catch (err) {
      setError(err.message || 'Đăng nhập không thành công. Vui lòng kiểm tra lại thông tin.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <main className="grid min-h-screen bg-canvas lg:grid-cols-2">
      <section className="hidden bg-primary p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div className="flex items-center gap-3">
          <span className="flex size-11 items-center justify-center rounded-ui bg-white/15 text-2xl"><Icon name="building" /></span>
          <span>
            <b className="block text-xl">BlueMoon</b>
            <small className="text-white/75">Quản lý chung cư</small>
          </span>
        </div>
        <div className="max-w-lg">
          <p className="mb-4 text-sm font-semibold text-white/70">BLUE MOON APARTMENT</p>
          <h1 className="text-5xl leading-tight font-extrabold tracking-tight">Quản lý khoản thu minh bạch, rõ ràng.</h1>
          <p className="mt-5 max-w-md text-lg leading-8 text-white/80">
            Một không gian làm việc thống nhất cho ban quản trị và cư dân chung cư.
          </p>
        </div>
        <p className="text-sm text-white/60">© 2026 BlueMoon Apartment Management</p>
      </section>

      <section className="flex items-center justify-center p-5 sm:p-10">
        <form onSubmit={submit} className="w-full max-w-md rounded-ui border border-line bg-surface p-6 shadow-sm sm:p-8">
          <div className="mb-8 lg:hidden">
            <b className="text-xl">BlueMoon</b>
            <p className="text-sm text-mute">Quản lý chung cư</p>
          </div>
          <h2 className="text-3xl font-extrabold tracking-tight">Đăng nhập</h2>
          <p className="mt-2 text-sm text-mute">Đăng nhập để tiếp tục quản lý chung cư BlueMoon.</p>
          <div className="mt-7 space-y-4">
            {error && <Alert tone="bad" title="Không thể đăng nhập">{error}</Alert>}
            <Field label="Tên đăng nhập">
              <input
                value={user}
                onChange={(e) => setUser(e.target.value)}
                className={inputClass}
                placeholder="Ví dụ: bqt.nguyenvan"
                autoComplete="username"
                disabled={loading}
              />
            </Field>
            <Field label="Mật khẩu">
              <input
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                type="password"
                className={inputClass}
                placeholder="Nhập mật khẩu"
                autoComplete="current-password"
                disabled={loading}
              />
            </Field>
            <label className="flex cursor-pointer items-center gap-2 text-sm text-mute">
              <input
                type="checkbox"
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
                className="accent-primary"
                disabled={loading}
              />
              Ghi nhớ đăng nhập
            </label>
            <Button type="submit" className="w-full" disabled={loading}>
              {loading ? 'Đang đăng nhập...' : 'Đăng nhập'}
            </Button>
          </div>
        </form>
      </section>
    </main>
  );
}

export default LoginPage;
