import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { Alert, Button, Field, Icon, inputClass, Modal } from '../../components/ui';
import { MoonGauge } from '../../components/ui/MoonGauge';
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
  const [forgotOpen, setForgotOpen] = useState(false);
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
      <section className="relative hidden overflow-hidden bg-midnight p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div className="flex items-center gap-3">
          <span className="flex size-11 items-center justify-center rounded-full bg-moon text-midnight"><Icon name="building" /></span>
          <span>
            <b className="block text-xl">BlueMoon</b>
            <small className="text-slate-400">Quản lý chung cư</small>
          </span>
        </div>
        <div className="pointer-events-none absolute -right-24 top-[28%] opacity-90"><MoonGauge value={62} size={300} label="Hình minh họa tiến độ thu phí" /></div>
        <div className="relative max-w-lg">
          <h1 className="text-5xl leading-tight font-bold">Quản lý khoản thu minh bạch, rõ ràng.</h1>
          <p className="mt-5 max-w-md text-lg leading-8 text-slate-300">
            Một không gian làm việc thống nhất cho ban quản trị và cư dân chung cư.
          </p>
        </div>
        <p className="text-sm text-slate-400">© 2026 BlueMoon Apartment Management</p>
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
                placeholder="Ví dụ: bqt.khanh"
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
            <button
              type="button"
              onClick={() => setForgotOpen(true)}
              className="w-full text-center text-sm font-semibold text-primary hover:underline"
            >
              Quên mật khẩu?
            </button>
          </div>
        </form>
      </section>
      {forgotOpen && <ForgotPasswordModal initialUsername={user} onClose={() => setForgotOpen(false)} />}
    </main>
  );
}

/** Quên mật khẩu: nhập tên đăng nhập → nhận OTP qua email → đặt mật khẩu mới. */
function ForgotPasswordModal({ initialUsername, onClose }) {
  const [step, setStep] = useState('request'); // request | reset | done
  const [username, setUsername] = useState(initialUsername || '');
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [info, setInfo] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const requestOtp = async (e) => {
    e?.preventDefault();
    if (!username.trim()) return setError('Vui lòng nhập tên đăng nhập.');
    setSaving(true);
    setError('');
    try {
      const res = await authService.forgotPassword(username.trim());
      setInfo(res?.message || 'Nếu tài khoản có email đã đăng ký, mã OTP đã được gửi tới email đó.');
      setStep('reset');
    } catch (err) {
      setError(err.message || 'Không thể gửi mã OTP.');
    } finally {
      setSaving(false);
    }
  };

  const resetPassword = async (e) => {
    e?.preventDefault();
    if (!/^\d{6}$/.test(otp.trim())) return setError('Mã OTP gồm 6 chữ số.');
    if (newPassword.length < 6) return setError('Mật khẩu mới phải có ít nhất 6 ký tự.');
    if (newPassword !== confirmPassword) return setError('Xác nhận mật khẩu không khớp.');
    setSaving(true);
    setError('');
    try {
      await authService.resetPasswordWithOtp(username.trim(), otp.trim(), newPassword);
      setStep('done');
    } catch (err) {
      setError(err.message || 'Không thể đặt lại mật khẩu.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      title="Quên mật khẩu"
      onClose={onClose}
      footer={
        step === 'done' ? (
          <Button onClick={onClose}>Về trang đăng nhập</Button>
        ) : (
          <>
            <Button variant="secondary" onClick={onClose} disabled={saving}>
              Hủy
            </Button>
            <Button onClick={step === 'request' ? requestOtp : resetPassword} disabled={saving}>
              {saving ? 'Đang xử lý...' : step === 'request' ? 'Gửi mã OTP' : 'Đặt lại mật khẩu'}
            </Button>
          </>
        )
      }
    >
      <form onSubmit={step === 'request' ? requestOtp : resetPassword} className="space-y-4">
        {error && <Alert tone="bad" title="Lỗi">{error}</Alert>}
        {step === 'done' && <Alert tone="ok" title="Thành công">Đã đặt lại mật khẩu. Hãy đăng nhập bằng mật khẩu mới.</Alert>}
        {step === 'request' && (
          <>
            <p className="text-sm text-mute">Mã OTP 6 số sẽ được gửi tới email trong hồ sơ cư dân của tài khoản.</p>
            <Field label="Tên đăng nhập">
              <input value={username} onChange={(e) => setUsername(e.target.value)} className={inputClass} autoComplete="username" />
            </Field>
          </>
        )}
        {step === 'reset' && (
          <>
            {info && <Alert tone="info" title="Đã yêu cầu mã OTP">{info} Mã có hiệu lực 10 phút.</Alert>}
            <Field label="Mã OTP">
              <input value={otp} onChange={(e) => setOtp(e.target.value)} className={inputClass} inputMode="numeric" maxLength={6} placeholder="6 chữ số" />
            </Field>
            <Field label="Mật khẩu mới">
              <input type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className={inputClass} placeholder="Tối thiểu 6 ký tự" />
            </Field>
            <Field label="Nhập lại mật khẩu mới">
              <input type="password" value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} className={inputClass} />
            </Field>
          </>
        )}
      </form>
    </Modal>
  );
}

export default LoginPage;
