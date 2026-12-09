import { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Button,
  Card,
  Drawer,
  EmptyState,
  Field,
  inputClass,
  Modal,
  PageHeader,
  Toast,
  useToast,
} from '../../components/ui';
import { accountService } from '../../services/accountService';
import { apartmentService } from '../../services/apartmentService';
import { authService } from '../../services/authService';
import { DetailRows, ErrorState, LoadingState } from '../apartments/ListParts';

const ROLE_OPTIONS = [
  { value: 'BQT', label: 'Ban quản trị (BQT)' },
  { value: 'NV', label: 'Nhân viên (NV)' },
  { value: 'RESIDENT', label: 'Cư dân (RESIDENT)' },
];

const ROLE_LABEL = {
  BQT: 'Ban quản trị',
  NV: 'Nhân viên',
  RESIDENT: 'Cư dân',
};

function StatusChip({ active }) {
  return (
    <span
      className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${
        active ? 'bg-ok-soft text-ok' : 'bg-bad-soft text-bad'
      }`}
    >
      {active ? 'Đang hoạt động' : 'Đã khóa'}
    </span>
  );
}

function RoleChip({ role }) {
  const tone =
    role === 'BQT'
      ? 'bg-soft text-soft-ink'
      : role === 'NV'
        ? 'bg-warn-soft text-warn'
        : 'bg-slate-100 text-slate-700';
  return (
    <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${tone}`}>
      {ROLE_LABEL[role] || role}
    </span>
  );
}

function formatDateTime(value) {
  if (!value) return '—';
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return value;
  return d.toLocaleString('vi-VN');
}

/**
 * Trang quản lý tài khoản (Thành viên 1 - Nguyên - F01). Chỉ dành cho BQT.
 */
export function AccountsPage() {
  const currentUser = authService.getUser();
  const [items, setItems] = useState([]);
  const [pageInfo, setPageInfo] = useState({ page: 0, size: 20, totalElements: 0, totalPages: 0 });
  const [keyword, setKeyword] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [selected, setSelected] = useState(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [resetTarget, setResetTarget] = useState(null);
  const [roleDraft, setRoleDraft] = useState('RESIDENT');
  const [actionError, setActionError] = useState('');
  const [savingAction, setSavingAction] = useState(false);

  const { message, show } = useToast();

  const loadAccounts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await accountService.getAccounts({
        keyword: keyword.trim() || undefined,
        role: roleFilter || undefined,
        isActive: statusFilter !== '' ? statusFilter : undefined,
        page,
        size: 20,
      });
      const rows = Array.isArray(res?.items) ? res.items : Array.isArray(res) ? res : [];
      setItems(rows);
      setPageInfo({
        page: res?.page ?? page,
        size: res?.size ?? 20,
        totalElements: res?.totalElements ?? rows.length,
        totalPages: res?.totalPages ?? 1,
      });
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách tài khoản.');
    } finally {
      setLoading(false);
    }
  }, [keyword, roleFilter, statusFilter, page]);

  useEffect(() => {
    loadAccounts();
  }, [loadAccounts]);

  const openDetail = (account) => {
    setSelected(account);
    setRoleDraft(account.role);
    setActionError('');
  };

  const toggleStatus = async (account) => {
    setSavingAction(true);
    setActionError('');
    try {
      const nextActive = !account.isActive;
      const updated = await accountService.updateAccountStatus(account.id, nextActive);
      setSelected(updated);
      show(nextActive ? 'Đã mở khóa tài khoản.' : 'Đã khóa tài khoản.');
      loadAccounts();
    } catch (err) {
      setActionError(err.message || 'Không thể cập nhật trạng thái tài khoản.');
    } finally {
      setSavingAction(false);
    }
  };

  const saveRole = async () => {
    if (!selected || roleDraft === selected.role) return;
    setSavingAction(true);
    setActionError('');
    try {
      const updated = await accountService.updateAccountRole(selected.id, roleDraft);
      setSelected(updated);
      show('Đã cập nhật vai trò tài khoản.');
      loadAccounts();
    } catch (err) {
      setActionError(err.message || 'Không thể cập nhật vai trò.');
    } finally {
      setSavingAction(false);
    }
  };

  return (
    <div className="space-y-5">
      <PageHeader
        title="Quản lý tài khoản"
        description="Cấp tài khoản đăng nhập cho cư dân, nhân viên và phân quyền hệ thống."
        actions={<Button onClick={() => setCreateOpen(true)}>+ Tạo tài khoản</Button>}
      />

      <Card>
        <div className="flex flex-col gap-3 p-4 sm:flex-row">
          <input
            aria-label="Tìm tài khoản"
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value);
              setPage(0);
            }}
            className={inputClass}
            placeholder="Tìm theo tên đăng nhập, họ tên, SĐT, email..."
          />
          <select
            aria-label="Lọc theo vai trò"
            value={roleFilter}
            onChange={(e) => {
              setRoleFilter(e.target.value);
              setPage(0);
            }}
            className={`${inputClass} sm:w-52`}
          >
            <option value="">Tất cả vai trò</option>
            {ROLE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
          <select
            aria-label="Lọc theo trạng thái"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            className={`${inputClass} sm:w-48`}
          >
            <option value="">Tất cả trạng thái</option>
            <option value="true">Đang hoạt động</option>
            <option value="false">Đã khóa</option>
          </select>
        </div>
      </Card>

      <Card title={`Danh sách tài khoản (${pageInfo.totalElements})`}>
        {loading && <LoadingState />}
        {!loading && error && <ErrorState message={error} onRetry={loadAccounts} />}
        {!loading && !error && items.length === 0 && (
          <EmptyState
            title="Chưa có tài khoản phù hợp"
            text={
              keyword || roleFilter || statusFilter
                ? 'Thử thay đổi từ khóa tìm kiếm hoặc bộ lọc.'
                : 'Nhấn "Tạo tài khoản" để cấp tài khoản mới.'
            }
          />
        )}
        {!loading && !error && items.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-canvas text-xs text-mute">
                  <tr>
                    <th className="px-4 py-3 font-semibold">Tên đăng nhập</th>
                    <th className="px-4 py-3 font-semibold">Họ và tên</th>
                    <th className="px-4 py-3 font-semibold">Vai trò</th>
                    <th className="px-4 py-3 font-semibold">Trạng thái</th>
                    <th className="px-4 py-3 font-semibold">Ngày tạo</th>
                    <th className="px-4 py-3 text-right font-semibold">Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((row) => (
                    <tr className="border-t border-line hover:bg-canvas/60" key={row.id}>
                      <td className="px-4 py-3 font-semibold">{row.username}</td>
                      <td className="px-4 py-3">
                        <div>{row.fullName || '—'}</div>
                        {row.phone && <div className="text-xs text-mute">{row.phone}</div>}
                      </td>
                      <td className="px-4 py-3">
                        <RoleChip role={row.role} />
                      </td>
                      <td className="px-4 py-3">
                        <StatusChip active={row.isActive} />
                      </td>
                      <td className="px-4 py-3 text-mute">{formatDateTime(row.createdAt)}</td>
                      <td className="px-4 py-3 text-right">
                        <Button size="sm" variant="secondary" onClick={() => openDetail(row)}>
                          Chi tiết
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {pageInfo.totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-line px-4 py-3 text-sm">
                <span className="text-mute">
                  Trang {pageInfo.page + 1} / {pageInfo.totalPages}
                </span>
                <div className="flex gap-2">
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={pageInfo.page <= 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                  >
                    Trước
                  </Button>
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={pageInfo.page + 1 >= pageInfo.totalPages}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Sau
                  </Button>
                </div>
              </div>
            )}
          </>
        )}
      </Card>

      <Drawer open={!!selected} title="Chi tiết tài khoản" onClose={() => setSelected(null)}>
        {selected && (
          <div className="space-y-5">
            {actionError && <Alert tone="bad" title="Thao tác thất bại">{actionError}</Alert>}
            <DetailRows
              rows={[
                ['Mã tài khoản', selected.id],
                ['Tên đăng nhập', selected.username],
                ['Mã hồ sơ (Person)', selected.personId],
                ['Họ và tên', selected.fullName],
                ['Số điện thoại', selected.phone],
                ['Email', selected.email],
                ['Vai trò', <RoleChip key="role" role={selected.role} />],
                ['Trạng thái', <StatusChip key="status" active={selected.isActive} />],
                ['Ngày tạo', formatDateTime(selected.createdAt)],
                ['Cập nhật lần cuối', formatDateTime(selected.updatedAt)],
              ]}
            />

            <div className="space-y-3 border-t border-line pt-4">
              <h3 className="text-sm font-bold text-ink">Phân quyền vai trò</h3>
              <div className="flex gap-2">
                <select
                  aria-label="Chọn vai trò mới"
                  value={roleDraft}
                  onChange={(e) => setRoleDraft(e.target.value)}
                  className={inputClass}
                  disabled={savingAction}
                >
                  {ROLE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
                <Button
                  disabled={savingAction || roleDraft === selected.role}
                  onClick={saveRole}
                >
                  Lưu vai trò
                </Button>
              </div>
              {String(currentUser?.accountId) === String(selected.id) && (
                <p className="text-xs text-mute">Bạn đang đăng nhập bằng tài khoản này.</p>
              )}
            </div>

            <div className="flex flex-wrap gap-2 border-t border-line pt-4">
              <Button
                variant={selected.isActive ? 'danger' : 'primary'}
                disabled={savingAction}
                onClick={() => toggleStatus(selected)}
              >
                {selected.isActive ? 'Khóa tài khoản' : 'Mở khóa tài khoản'}
              </Button>
              <Button
                variant="secondary"
                disabled={savingAction}
                onClick={() => setResetTarget(selected)}
              >
                Đặt lại mật khẩu
              </Button>
            </div>
          </div>
        )}
      </Drawer>

      {createOpen && (
        <CreateAccountModal
          onClose={() => setCreateOpen(false)}
          onCreated={() => {
            setCreateOpen(false);
            show('Đã tạo tài khoản mới.');
            loadAccounts();
          }}
        />
      )}

      {resetTarget && (
        <ResetPasswordModal
          account={resetTarget}
          onClose={() => setResetTarget(null)}
          onSaved={() => {
            setResetTarget(null);
            show('Đã đặt lại mật khẩu thành công.');
          }}
        />
      )}

      <Toast message={message} />
    </div>
  );
}

function CreateAccountModal({ onClose, onCreated }) {
  const [personSearch, setPersonSearch] = useState('');
  const [persons, setPersons] = useState([]);
  const [loadingPersons, setLoadingPersons] = useState(false);
  const [personLoadError, setPersonLoadError] = useState('');

  const [personId, setPersonId] = useState('');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState('RESIDENT');
  const [errors, setErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let active = true;
    const fetchPersons = async () => {
      setLoadingPersons(true);
      setPersonLoadError('');
      try {
        const res = await apartmentService.getResidents({
          keyword: personSearch.trim() || undefined,
          page: 0,
          size: 30,
        });
        if (!active) return;
        const rows = Array.isArray(res?.items) ? res.items : Array.isArray(res) ? res : [];
        setPersons(rows);
      } catch (err) {
        if (active) setPersonLoadError(err.message || 'Không thể tải danh sách hồ sơ cư dân.');
      } finally {
        if (active) setLoadingPersons(false);
      }
    };
    fetchPersons();
    return () => {
      active = false;
    };
  }, [personSearch]);

  const submit = async (e) => {
    e.preventDefault();
    const next = {};
    if (!personId) next.personId = 'Vui lòng chọn hồ sơ người dùng.';
    if (!username.trim()) next.username = 'Vui lòng nhập tên đăng nhập.';
    else if (!/^[a-zA-Z0-9._-]{3,50}$/.test(username.trim())) {
      next.username = 'Tên đăng nhập từ 3–50 ký tự, chỉ gồm chữ, số và . _ -';
    }
    if (!password || password.length < 6) next.password = 'Mật khẩu tối thiểu 6 ký tự.';
    setErrors(next);
    if (Object.keys(next).length > 0) return;

    setSaving(true);
    setSubmitError('');
    try {
      await accountService.createAccount({
        personId: Number(personId),
        username: username.trim(),
        password,
        role,
      });
      onCreated();
    } catch (err) {
      setSubmitError(err.message || 'Không thể tạo tài khoản.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      title="Tạo tài khoản mới"
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Hủy
          </Button>
          <Button onClick={submit} disabled={saving}>
            {saving ? 'Đang tạo...' : 'Tạo tài khoản'}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4">
        {submitError && <Alert tone="bad" title="Không thể tạo tài khoản">{submitError}</Alert>}
        <Field label="Tìm hồ sơ (Cư dân / Nhân sự)">
          <input
            value={personSearch}
            onChange={(e) => setPersonSearch(e.target.value)}
            className={inputClass}
            placeholder="Nhập tên, SĐT hoặc CCCD để tìm..."
          />
        </Field>
        <Field label="Chọn hồ sơ liên kết" error={errors.personId}>
          <select
            value={personId}
            onChange={(e) => setPersonId(e.target.value)}
            className={inputClass}
            disabled={loadingPersons}
          >
            <option value="">
              {loadingPersons ? 'Đang tải danh sách hồ sơ...' : '-- Chọn hồ sơ --'}
            </option>
            {persons.map((p) => (
              <option key={p.personId} value={p.personId}>
                #{p.personId} — {p.fullName}
                {p.phone ? ` (${p.phone})` : ''}
                {p.identityNumber ? ` - ${p.identityNumber}` : ''}
              </option>
            ))}
          </select>
          {personLoadError && <span className="mt-1 block text-xs text-bad">{personLoadError}</span>}
        </Field>
        <Field label="Tên đăng nhập" error={errors.username}>
          <input
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            className={inputClass}
            placeholder="Ví dụ: resident.nguyenan"
          />
        </Field>
        <Field label="Mật khẩu khởi tạo" error={errors.password}>
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className={inputClass}
            placeholder="Tối thiểu 6 ký tự"
          />
        </Field>
        <Field label="Vai trò">
          <select value={role} onChange={(e) => setRole(e.target.value)} className={inputClass}>
            {ROLE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </Field>
      </form>
    </Modal>
  );
}

function ResetPasswordModal({ account, onClose, onSaved }) {
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    if (!newPassword || newPassword.length < 6) {
      return setError('Mật khẩu mới phải có ít nhất 6 ký tự.');
    }
    if (newPassword !== confirmPassword) {
      return setError('Xác nhận mật khẩu không khớp.');
    }

    setSaving(true);
    setError('');
    try {
      await accountService.resetPassword(account.id, newPassword);
      onSaved();
    } catch (err) {
      setError(err.message || 'Không thể đặt lại mật khẩu.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      title={`Đặt lại mật khẩu — ${account.username}`}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Hủy
          </Button>
          <Button onClick={submit} disabled={saving}>
            {saving ? 'Đang lưu...' : 'Xác nhận'}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4">
        {error && <Alert tone="bad" title="Lỗi">{error}</Alert>}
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
            placeholder="Nhập lại mật khẩu mới"
          />
        </Field>
      </form>
    </Modal>
  );
}

export default AccountsPage;
