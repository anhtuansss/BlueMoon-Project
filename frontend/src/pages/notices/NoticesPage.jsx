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
import { apartmentService } from '../../services/apartmentService';
import { authService } from '../../services/authService';
import { notificationService } from '../../services/notificationService';
import { DetailRows, ErrorState, LoadingState } from '../apartments/ListParts';

const TYPE_OPTIONS = [
  { value: 'SYSTEM', label: 'Thông báo hệ thống' },
  { value: 'FEE_REMINDER', label: 'Nhắc nộp phí' },
  { value: 'PAYMENT_CONFIRMED', label: 'Xác nhận thanh toán' },
  { value: 'PAYMENT_FAILED', label: 'Thanh toán thất bại' },
  { value: 'DONATION_RECEIVED', label: 'Ghi nhận đóng góp' },
];

const TYPE_LABEL = Object.fromEntries(TYPE_OPTIONS.map((t) => [t.value, t.label]));

function TypeChip({ type }) {
  const tone =
    type === 'FEE_REMINDER'
      ? 'bg-warn-soft text-warn'
      : type === 'PAYMENT_CONFIRMED' || type === 'DONATION_RECEIVED'
        ? 'bg-ok-soft text-ok'
        : type === 'PAYMENT_FAILED'
          ? 'bg-bad-soft text-bad'
          : 'bg-soft text-soft-ink';
  return (
    <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${tone}`}>
      {TYPE_LABEL[type] || type}
    </span>
  );
}

function ReadChip({ isRead }) {
  return (
    <span
      className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${
        isRead ? 'bg-slate-100 text-slate-600' : 'bg-soft text-soft-ink'
      }`}
    >
      {isRead ? 'Đã đọc' : 'Chưa đọc'}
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
 * Trang Quản lý thông báo & Cài đặt nhắc phí (Thành viên 1 - Nguyên - F08).
 */
export function NoticesPage() {
  const role = authService.getUserRole();
  const currentUser = authService.getUser();
  const isStaff = role === 'BQT' || role === 'NV';
  const isBqt = role === 'BQT';

  const [activeTab, setActiveTab] = useState('list'); // 'list' | 'settings'
  const [items, setItems] = useState([]);
  const [pageInfo, setPageInfo] = useState({ page: 0, size: 20, totalElements: 0, totalPages: 0 });
  const [unreadCount, setUnreadCount] = useState(0);

  const [keyword, setKeyword] = useState('');
  const [typeFilter, setTypeFilter] = useState('');
  const [readFilter, setReadFilter] = useState('');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const [selected, setSelected] = useState(null);
  const [composeOpen, setComposeOpen] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState('');
  const [runningReminders, setRunningReminders] = useState(false);
  const [markingAll, setMarkingAll] = useState(false);

  const { message, show } = useToast();

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [listRes, unreadRes] = await Promise.all([
        notificationService.getNotifications({
          keyword: keyword.trim() || undefined,
          notificationType: typeFilter || undefined,
          isRead: readFilter !== '' ? readFilter : undefined,
          page,
          size: 20,
        }),
        notificationService.getUnreadCount(),
      ]);
      const rows = Array.isArray(listRes?.items) ? listRes.items : Array.isArray(listRes) ? listRes : [];
      setItems(rows);
      setPageInfo({
        page: listRes?.page ?? page,
        size: listRes?.size ?? 20,
        totalElements: listRes?.totalElements ?? rows.length,
        totalPages: listRes?.totalPages ?? 1,
      });
      setUnreadCount(unreadRes?.unreadCount ?? 0);
    } catch (err) {
      setError(err.message || 'Không thể tải danh sách thông báo.');
    } finally {
      setLoading(false);
    }
  }, [keyword, typeFilter, readFilter, page]);

  useEffect(() => {
    if (activeTab === 'list') {
      loadNotifications();
    }
  }, [activeTab, loadNotifications]);

  const openNotice = async (notice) => {
    setSelected(notice);
    const isOwn = String(notice.accountId) === String(currentUser?.accountId);
    if (isOwn && !notice.isRead) {
      try {
        const updated = await notificationService.markAsRead(notice.id);
        setSelected(updated);
        setItems((prev) => prev.map((it) => (it.id === notice.id ? updated : it)));
        setUnreadCount((c) => Math.max(0, c - 1));
      } catch {
        // Bỏ qua nếu không thể tự động đánh dấu đã đọc
      }
    }
  };

  const handleMarkAllRead = async () => {
    setMarkingAll(true);
    try {
      const res = await notificationService.markAllAsRead();
      show(`Đã đánh dấu ${res?.updatedCount ?? 0} thông báo là đã đọc.`);
      loadNotifications();
    } catch (err) {
      show(err.message || 'Không thể đánh dấu đã đọc.');
    } finally {
      setMarkingAll(false);
    }
  };

  const handleRunReminders = async () => {
    setRunningReminders(true);
    try {
      const res = await notificationService.sendFeeReminders();
      show(res?.message || `Đã gửi ${res?.notificationsSent ?? 0} thông báo nhắc phí.`);
      loadNotifications();
    } catch (err) {
      show(err.message || 'Không thể chạy nhắc phí tự động.');
    } finally {
      setRunningReminders(false);
    }
  };

  const confirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setDeleteError('');
    try {
      await notificationService.deleteNotification(deleteTarget.id);
      setDeleteTarget(null);
      if (selected?.id === deleteTarget.id) setSelected(null);
      show('Đã xóa thông báo.');
      loadNotifications();
    } catch (err) {
      setDeleteError(err.message || 'Không thể xóa thông báo.');
    } finally {
      setDeleting(false);
    }
  };

  const tabClass = (name) =>
    `rounded-ui px-4 py-2 text-sm font-semibold transition ${
      activeTab === name ? 'bg-soft text-soft-ink' : 'text-mute hover:text-ink'
    }`;

  return (
    <div className="space-y-5">
      <PageHeader
        title="Thông báo"
        description={
          isStaff
            ? 'Soạn, gửi thông báo đến cư dân và cấu hình lịch nhắc phí tự động.'
            : 'Theo dõi thông báo và nhắc nộp phí gửi đến căn hộ của bạn.'
        }
        actions={
          <>
            {unreadCount > 0 && (
              <Button variant="secondary" disabled={markingAll} onClick={handleMarkAllRead}>
                {markingAll ? 'Đang xử lý...' : `Đánh dấu tất cả đã đọc (${unreadCount})`}
              </Button>
            )}
            {isStaff && (
              <>
                <Button variant="secondary" disabled={runningReminders} onClick={handleRunReminders}>
                  {runningReminders ? 'Đang gửi nhắc phí...' : 'Gửi nhắc phí đến hạn'}
                </Button>
                <Button onClick={() => setComposeOpen(true)}>+ Soạn thông báo</Button>
              </>
            )}
          </>
        }
      />

      {isStaff && (
        <div className="flex w-fit gap-1 rounded-ui border border-line bg-surface p-1">
          <button type="button" onClick={() => setActiveTab('list')} className={tabClass('list')}>
            Danh sách thông báo
          </button>
          <button type="button" onClick={() => setActiveTab('settings')} className={tabClass('settings')}>
            Cài đặt nhắc phí
          </button>
        </div>
      )}

      {activeTab === 'settings' && isStaff ? (
        <NotificationSettingsPanel isBqt={isBqt} onSaved={show} />
      ) : (
        <>
          <Card>
            <div className="flex flex-col gap-3 p-4 sm:flex-row">
              <input
                aria-label="Tìm thông báo"
                value={keyword}
                onChange={(e) => {
                  setKeyword(e.target.value);
                  setPage(0);
                }}
                className={inputClass}
                placeholder="Tìm theo tiêu đề hoặc nội dung..."
              />
              <select
                aria-label="Lọc theo loại thông báo"
                value={typeFilter}
                onChange={(e) => {
                  setTypeFilter(e.target.value);
                  setPage(0);
                }}
                className={`${inputClass} sm:w-56`}
              >
                <option value="">Tất cả phân loại</option>
                {TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              <select
                aria-label="Lọc theo trạng thái đọc"
                value={readFilter}
                onChange={(e) => {
                  setReadFilter(e.target.value);
                  setPage(0);
                }}
                className={`${inputClass} sm:w-48`}
              >
                <option value="">Tất cả trạng thái</option>
                <option value="false">Chưa đọc</option>
                <option value="true">Đã đọc</option>
              </select>
            </div>
          </Card>

          <Card title={`Thông báo (${pageInfo.totalElements})`}>
            {loading && <LoadingState />}
            {!loading && error && <ErrorState message={error} onRetry={loadNotifications} />}
            {!loading && !error && items.length === 0 && (
              <EmptyState
                title="Chưa có thông báo nào"
                text={
                  keyword || typeFilter || readFilter
                    ? 'Thử thay đổi từ khóa hoặc bộ lọc.'
                    : 'Các thông báo mới sẽ hiển thị tại đây.'
                }
              />
            )}
            {!loading && !error && items.length > 0 && (
              <>
                <div className="overflow-x-auto">
                  <table className="min-w-full text-left text-sm">
                    <thead className="bg-canvas text-xs text-mute">
                      <tr>
                        <th className="px-4 py-3 font-semibold">Tiêu đề</th>
                        <th className="px-4 py-3 font-semibold">Phân loại</th>
                        {isStaff && <th className="px-4 py-3 font-semibold">Người nhận</th>}
                        <th className="px-4 py-3 font-semibold">Thời gian gửi</th>
                        <th className="px-4 py-3 font-semibold">Trạng thái</th>
                        <th className="px-4 py-3 text-right font-semibold">Thao tác</th>
                      </tr>
                    </thead>
                    <tbody>
                      {items.map((row) => (
                        <tr
                          key={row.id}
                          className={`border-t border-line hover:bg-canvas/60 ${
                            !row.isRead ? 'bg-soft/20' : ''
                          }`}
                        >
                          <td className="px-4 py-3">
                            <button
                              type="button"
                              onClick={() => openNotice(row)}
                              className="text-left font-semibold text-ink hover:text-primary"
                            >
                              {row.title}
                            </button>
                            <p className="mt-0.5 line-clamp-1 text-xs text-mute">{row.content}</p>
                          </td>
                          <td className="px-4 py-3">
                            <TypeChip type={row.notificationType} />
                          </td>
                          {isStaff && (
                            <td className="px-4 py-3">
                              <div>{row.recipientName || row.recipientUsername || `#${row.accountId}`}</div>
                              {row.recipientUsername && (
                                <div className="text-xs text-mute">@{row.recipientUsername}</div>
                              )}
                            </td>
                          )}
                          <td className="px-4 py-3 text-mute">{formatDateTime(row.sentAt)}</td>
                          <td className="px-4 py-3">
                            <ReadChip isRead={row.isRead} />
                          </td>
                          <td className="px-4 py-3 text-right">
                            <div className="inline-flex gap-2">
                              <Button size="sm" variant="secondary" onClick={() => openNotice(row)}>
                                Xem
                              </Button>
                              {isBqt && (
                                <Button
                                  size="sm"
                                  variant="danger"
                                  onClick={() => {
                                    setDeleteError('');
                                    setDeleteTarget(row);
                                  }}
                                >
                                  Xóa
                                </Button>
                              )}
                            </div>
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
        </>
      )}

      <Drawer open={!!selected} title="Chi tiết thông báo" onClose={() => setSelected(null)}>
        {selected && (
          <div className="space-y-5">
            <div>
              <div className="mb-2 flex flex-wrap items-center gap-2">
                <TypeChip type={selected.notificationType} />
                <ReadChip isRead={selected.isRead} />
              </div>
              <h3 className="text-lg font-extrabold text-ink">{selected.title}</h3>
            </div>
            <div className="rounded-ui border border-line bg-canvas p-4 text-sm leading-relaxed whitespace-pre-wrap text-ink">
              {selected.content}
            </div>
            <DetailRows
              rows={[
                ['Mã thông báo', selected.id],
                isStaff && [
                  'Người nhận',
                  selected.recipientName
                    ? `${selected.recipientName} (@${selected.recipientUsername})`
                    : selected.recipientUsername || selected.accountId,
                ],
                selected.obligationId && ['Mã nghĩa vụ phí', selected.obligationId],
                ['Thời gian gửi', formatDateTime(selected.sentAt)],
                ['Thời gian đọc', formatDateTime(selected.readAt)],
              ].filter(Boolean)}
            />
            {isBqt && (
              <div className="border-t border-line pt-4">
                <Button
                  variant="danger"
                  onClick={() => {
                    setDeleteError('');
                    setDeleteTarget(selected);
                  }}
                >
                  Xóa thông báo
                </Button>
              </div>
            )}
          </div>
        )}
      </Drawer>

      {composeOpen && (
        <ComposeNotificationModal
          onClose={() => setComposeOpen(false)}
          onSent={(res) => {
            setComposeOpen(false);
            show(`Đã gửi thông báo tới ${res?.recipientCount ?? 0} tài khoản.`);
            loadNotifications();
          }}
        />
      )}

      <Modal
        open={!!deleteTarget}
        title="Xác nhận xóa thông báo"
        onClose={() => setDeleteTarget(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setDeleteTarget(null)} disabled={deleting}>
              Hủy
            </Button>
            <Button variant="danger" onClick={confirmDelete} disabled={deleting}>
              {deleting ? 'Đang xóa...' : 'Xóa'}
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          {deleteError && <Alert tone="bad" title="Không thể xóa">{deleteError}</Alert>}
          <p className="text-sm text-mute">
            Bạn có chắc muốn xóa thông báo "{deleteTarget?.title}"? Thao tác này không thể hoàn tác.
          </p>
        </div>
      </Modal>

      <Toast message={message} />
    </div>
  );
}

function ComposeNotificationModal({ onClose, onSent }) {
  const [title, setTitle] = useState('');
  const [notificationType, setNotificationType] = useState('SYSTEM');
  const [content, setContent] = useState('');
  const [targetMode, setTargetMode] = useState('ALL_RESIDENTS'); // 'ALL_RESIDENTS' | 'APARTMENTS'
  const [apartments, setApartments] = useState([]);
  const [selectedApartmentIds, setSelectedApartmentIds] = useState([]);
  const [loadingApartments, setLoadingApartments] = useState(false);

  const [errors, setErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [sending, setSending] = useState(false);

  useEffect(() => {
    if (targetMode !== 'APARTMENTS' || apartments.length > 0) return;
    let active = true;
    const loadApartments = async () => {
      setLoadingApartments(true);
      try {
        const res = await apartmentService.getApartments({ isActive: true, page: 0, size: 100 });
        if (!active) return;
        const rows = Array.isArray(res?.items) ? res.items : Array.isArray(res) ? res : [];
        setApartments(rows);
      } catch {
        // Giữ rỗng nếu tải lỗi
      } finally {
        if (active) setLoadingApartments(false);
      }
    };
    loadApartments();
    return () => {
      active = false;
    };
  }, [targetMode, apartments.length]);

  const toggleApartment = (id) => {
    setSelectedApartmentIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const submit = async (e) => {
    e.preventDefault();
    const next = {};
    if (!title.trim()) next.title = 'Vui lòng nhập tiêu đề thông báo.';
    else if (title.trim().length > 200) next.title = 'Tiêu đề tối đa 200 ký tự.';
    if (!content.trim()) next.content = 'Vui lòng nhập nội dung thông báo.';
    if (targetMode === 'APARTMENTS' && selectedApartmentIds.length === 0) {
      next.apartments = 'Vui lòng chọn ít nhất một căn hộ.';
    }
    setErrors(next);
    if (Object.keys(next).length > 0) return;

    setSending(true);
    setSubmitError('');
    try {
      const payload = {
        title: title.trim(),
        content: content.trim(),
        notificationType,
        targetMode,
        ...(targetMode === 'APARTMENTS'
          ? { apartmentIds: selectedApartmentIds.map(Number) }
          : {}),
      };
      const res = await notificationService.createNotifications(payload);
      onSent(res);
    } catch (err) {
      setSubmitError(err.message || 'Không thể gửi thông báo.');
    } finally {
      setSending(false);
    }
  };

  return (
    <Modal
      open
      title="Soạn & gửi thông báo"
      maxWidth="max-w-xl"
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={sending}>
            Hủy
          </Button>
          <Button onClick={submit} disabled={sending}>
            {sending ? 'Đang gửi...' : 'Gửi thông báo'}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4">
        {submitError && <Alert tone="bad" title="Gửi thông báo thất bại">{submitError}</Alert>}
        <Field label="Tiêu đề" error={errors.title}>
          <input
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            className={inputClass}
            placeholder="Ví dụ: Thông báo bảo trì thang máy tòa A"
          />
        </Field>
        <Field label="Phân loại">
          <select
            value={notificationType}
            onChange={(e) => setNotificationType(e.target.value)}
            className={inputClass}
          >
            {TYPE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Nội dung" error={errors.content}>
          <textarea
            rows={4}
            value={content}
            onChange={(e) => setContent(e.target.value)}
            className="w-full rounded-ui border border-line bg-surface p-3 text-sm outline-none placeholder:text-slate-400 focus:border-primary focus:ring-2 focus:ring-primary/20"
            placeholder="Nhập nội dung chi tiết thông báo gửi tới cư dân..."
          />
        </Field>
        <Field label="Đối tượng nhận">
          <div className="flex flex-wrap gap-4 pt-1 text-sm">
            <label className="flex cursor-pointer items-center gap-2">
              <input
                type="radio"
                name="targetMode"
                value="ALL_RESIDENTS"
                checked={targetMode === 'ALL_RESIDENTS'}
                onChange={() => setTargetMode('ALL_RESIDENTS')}
                className="accent-primary"
              />
              Tất cả cư dân đang hoạt động
            </label>
            <label className="flex cursor-pointer items-center gap-2">
              <input
                type="radio"
                name="targetMode"
                value="APARTMENTS"
                checked={targetMode === 'APARTMENTS'}
                onChange={() => setTargetMode('APARTMENTS')}
                className="accent-primary"
              />
              Theo căn hộ được chọn
            </label>
          </div>
        </Field>

        {targetMode === 'APARTMENTS' && (
          <Field label="Chọn căn hộ nhận thông báo" error={errors.apartments}>
            <div className="max-h-44 overflow-y-auto rounded-ui border border-line p-3">
              {loadingApartments && <p className="text-sm text-mute">Đang tải danh sách căn hộ...</p>}
              {!loadingApartments && apartments.length === 0 && (
                <p className="text-sm text-mute">Không có căn hộ đang hoạt động.</p>
              )}
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
                {apartments.map((apt) => (
                  <label
                    key={apt.apartmentId}
                    className="flex cursor-pointer items-center gap-2 rounded-ui border border-line px-2.5 py-1.5 text-sm hover:bg-canvas"
                  >
                    <input
                      type="checkbox"
                      checked={selectedApartmentIds.includes(apt.apartmentId)}
                      onChange={() => toggleApartment(apt.apartmentId)}
                      className="accent-primary"
                    />
                    <span>{apt.apartmentNumber}</span>
                  </label>
                ))}
              </div>
            </div>
          </Field>
        )}
      </form>
    </Modal>
  );
}

function NotificationSettingsPanel({ isBqt, onSaved }) {
  const [form, setForm] = useState({
    daysBeforeDue: 3,
    firstReminderAfterDue: 1,
    reminderInterval: 3,
    maxReminders: 3,
    isEnabled: true,
  });
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [saveError, setSaveError] = useState('');
  const [updatedAt, setUpdatedAt] = useState(null);

  const loadSetting = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await notificationService.getNotificationSetting();
      setForm({
        daysBeforeDue: data?.daysBeforeDue ?? 3,
        firstReminderAfterDue: data?.firstReminderAfterDue ?? 1,
        reminderInterval: data?.reminderInterval ?? 3,
        maxReminders: data?.maxReminders ?? 3,
        isEnabled: data?.isEnabled ?? true,
      });
      setUpdatedAt(data?.updatedAt || null);
    } catch (err) {
      setError(err.message || 'Không thể tải cấu hình nhắc phí.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadSetting();
  }, [loadSetting]);

  const submit = async (e) => {
    e.preventDefault();
    if (!isBqt) return;
    setSaving(true);
    setSaveError('');
    try {
      const res = await notificationService.updateNotificationSetting({
        daysBeforeDue: Number(form.daysBeforeDue),
        firstReminderAfterDue: Number(form.firstReminderAfterDue),
        reminderInterval: Number(form.reminderInterval),
        maxReminders: Number(form.maxReminders),
        isEnabled: Boolean(form.isEnabled),
      });
      setUpdatedAt(res?.updatedAt || null);
      onSaved('Đã lưu cấu hình nhắc phí tự động.');
    } catch (err) {
      setSaveError(err.message || 'Không thể lưu cấu hình nhắc phí.');
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <Card>
        <LoadingState />
      </Card>
    );
  }
  if (error) {
    return (
      <Card>
        <ErrorState message={error} onRetry={loadSetting} />
      </Card>
    );
  }

  return (
    <Card title="Cấu hình lịch nhắc phí tự động">
      <form onSubmit={submit} className="max-w-2xl space-y-4 p-5">
        {!isBqt && (
          <Alert tone="info" title="Chế độ chỉ xem">
            Chỉ Ban quản trị (BQT) mới có quyền chỉnh sửa cấu hình nhắc phí tự động.
          </Alert>
        )}
        {saveError && <Alert tone="bad" title="Lưu cấu hình thất bại">{saveError}</Alert>}

        <label className="flex cursor-pointer items-center gap-2 text-sm font-semibold text-ink">
          <input
            type="checkbox"
            checked={form.isEnabled}
            onChange={(e) => setForm((f) => ({ ...f, isEnabled: e.target.checked }))}
            disabled={!isBqt || saving}
            className="accent-primary"
          />
          Bật chức năng nhắc phí tự động
        </label>

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Số ngày nhắc trước hạn nộp">
            <input
              type="number"
              min={0}
              value={form.daysBeforeDue}
              onChange={(e) => setForm((f) => ({ ...f, daysBeforeDue: e.target.value }))}
              disabled={!isBqt || saving}
              className={inputClass}
            />
          </Field>
          <Field label="Số ngày nhắc lần đầu sau quá hạn">
            <input
              type="number"
              min={0}
              value={form.firstReminderAfterDue}
              onChange={(e) => setForm((f) => ({ ...f, firstReminderAfterDue: e.target.value }))}
              disabled={!isBqt || saving}
              className={inputClass}
            />
          </Field>
          <Field label="Chu kỳ nhắc lại (ngày, tối thiểu 1)">
            <input
              type="number"
              min={1}
              value={form.reminderInterval}
              onChange={(e) => setForm((f) => ({ ...f, reminderInterval: e.target.value }))}
              disabled={!isBqt || saving}
              className={inputClass}
            />
          </Field>
          <Field label="Số lần nhắc tối đa mỗi nghĩa vụ">
            <input
              type="number"
              min={0}
              value={form.maxReminders}
              onChange={(e) => setForm((f) => ({ ...f, maxReminders: e.target.value }))}
              disabled={!isBqt || saving}
              className={inputClass}
            />
          </Field>
        </div>

        {updatedAt && (
          <p className="text-xs text-mute">Cập nhật lần cuối: {formatDateTime(updatedAt)}</p>
        )}

        {isBqt && (
          <div className="pt-2">
            <Button type="submit" disabled={saving}>
              {saving ? 'Đang lưu...' : 'Lưu cài đặt'}
            </Button>
          </div>
        )}
      </form>
    </Card>
  );
}

export default NoticesPage;
