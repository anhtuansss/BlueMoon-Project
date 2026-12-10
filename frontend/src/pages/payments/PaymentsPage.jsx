import { useEffect, useMemo, useState } from 'react';
import {
  Alert,
  Badge,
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
  Tabs,
  FilterBar,
  Icon,
  SearchInput,
  TableSkeleton,
} from '../../components/ui';
import { DataTable } from '../../components/ui/DataTable';
import { formatMoney } from '../reports/reportFormat';
import { paymentService } from '../../services/paymentService';
import { feeService } from '../../services/feeService';
import { apartmentService } from '../../services/apartmentService';
import { authService } from '../../services/authService';
import { usePaymentRequestPolling } from './usePaymentRequestPolling';

/**
 * Trang Thu tiền & Quản lý thanh toán (Thành viên 4 - Tuấn - F06).
 * Đã hoàn thiện Chặng 1 & Chặng 2.
 */
export function PaymentsPage() {
  const [activeTab, setActiveTab] = useState('obligations'); // 'obligations' | 'history' | 'sepay'
  const [obligations, setObligations] = useState([]);
  const [payments, setPayments] = useState([]);
  const [bankTransactions, setBankTransactions] = useState([]);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [search, setSearch] = useState('');
  // Lọc lịch sử nộp tiền theo hộ gia đình (chỉ BQT/NV)
  const [households, setHouseholds] = useState([]);
  const [householdFilter, setHouseholdFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const role = authService.getUserRole();
  const isResident = role === 'RESIDENT';
  const [isResidentView, setIsResidentView] = useState(isResident);

  // Ghi nhận nộp tiền thủ công (Chặng 1)
  const [selectedObligation, setSelectedObligation] = useState(null);
  const [selectedPayment, setSelectedPayment] = useState(null);
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [formError, setFormError] = useState('');
  const [reverseReason, setReverseReason] = useState('');

  // Thanh toán bằng mã VietQR, SePay báo về qua webhook
  const [qrModalOpen, setQrModalOpen] = useState(false);
  const [qrLoading, setQrLoading] = useState(false);
  const [qrData, setQrData] = useState(null);
  const [qrError, setQrError] = useState('');

  const { message, show } = useToast();

  // Tải dữ liệu ban đầu
  const loadData = async () => {
    setLoading(true);
    try {
      const [obligationsData, paymentsData, bankTxData] = await Promise.allSettled([
        feeService.getFeeObligations({ size: 100 }),
        paymentService.getPayments(),
        isResident ? Promise.resolve([]) : paymentService.getBankTransactions('ALL'),
      ]);

      // API F05 trả phân trang { items: [...] }; chấp nhận cả mảng thuần.
      const obligationRows = obligationsData.status === 'fulfilled'
        ? (Array.isArray(obligationsData.value) ? obligationsData.value : obligationsData.value?.items)
        : null;
      if (Array.isArray(obligationRows)) {
        setObligations(obligationRows);
      }
      if (paymentsData.status === 'fulfilled' && Array.isArray(paymentsData.value)) {
        setPayments(paymentsData.value);
      }
      if (bankTxData.status === 'fulfilled' && Array.isArray(bankTxData.value)) {
        setBankTransactions(bankTxData.value);
      }
    } catch (err) {
      console.error('Lỗi khi tải dữ liệu thanh toán:', err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  useEffect(() => {
    if (isResident) return;
    apartmentService
      .getHouseholds({ size: 100 })
      .then((res) => setHouseholds(Array.isArray(res) ? res : res?.items || []))
      .catch(() => setHouseholds([]));
  }, [isResident]);

  // Chọn hộ thì tải lại lịch sử từ máy chủ (chỉ các khoản phí bắt buộc của hộ đó)
  const handleHouseholdFilter = async (value) => {
    setHouseholdFilter(value);
    try {
      const rows = await paymentService.getPayments(value ? { householdId: value } : {});
      if (Array.isArray(rows)) setPayments(rows);
    } catch (err) {
      show(err.message || 'Không tải được lịch sử theo hộ.');
    }
  };

  // Khoản còn phải thu: UNPAID hoặc OVERDUE (PAID/CANCELLED thì không).
  const isPayable = (o) => o.paymentStatus === 'UNPAID' || o.paymentStatus === 'OVERDUE';

  const formatCurrency = formatMoney;

  const formatDate = (dateStr) => {
    if (!dateStr) return '—';
    try {
      const d = new Date(dateStr);
      return d.toLocaleDateString('vi-VN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return dateStr;
    }
  };

  const copyToClipboard = (text, label) => {
    navigator.clipboard?.writeText(text);
    show(`Đã sao chép ${label}: ${text}`);
  };

  // Lọc danh sách nghĩa vụ phí
  const filteredObligations = useMemo(() => {
    return obligations.filter((item) => {
      const textMatch =
        (item.apartmentNumber || '').toLowerCase().includes(search.toLowerCase()) ||
        (item.feeTypeName || '').toLowerCase().includes(search.toLowerCase()) ||
        (item.campaignTitle || '').toLowerCase().includes(search.toLowerCase()) ||
        String(item.id || '').includes(search);

      if (!textMatch) return false;
      if (statusFilter === 'UNPAID') return isPayable(item);
      if (statusFilter === 'PAID') return item.paymentStatus === 'PAID';
      return true;
    });
  }, [obligations, search, statusFilter]);

  // Việc cần làm lên đầu: quá hạn, rồi chưa nộp, rồi đã xong (thứ tự ổn định)
  const orderedObligations = useMemo(() => {
    const rank = (o) => (o.paymentStatus === 'OVERDUE' ? 0 : o.paymentStatus === 'UNPAID' ? 1 : 2);
    return [...filteredObligations].sort((a, b) => rank(a) - rank(b));
  }, [filteredObligations]);
  const payableRows = orderedObligations.filter(isPayable);
  const payableTotal = payableRows.reduce((sum, o) => sum + Number(o.amountDue || 0), 0);

  // Lọc lịch sử thanh toán
  const filteredPayments = useMemo(() => {
    return payments.filter((item) => {
      return (
        (item.apartmentNumber || '').toLowerCase().includes(search.toLowerCase()) ||
        (item.campaignTitle || '').toLowerCase().includes(search.toLowerCase()) ||
        String(item.id || '').includes(search)
      );
    });
  }, [payments, search]);

  // Lọc biến động SePay
  const filteredBankTransactions = useMemo(() => {
    return bankTransactions.filter((item) => {
      return (
        (item.content || '').toLowerCase().includes(search.toLowerCase()) ||
        (item.externalTransactionId || '').toLowerCase().includes(search.toLowerCase()) ||
        (item.processingStatus || '').toLowerCase().includes(search.toLowerCase())
      );
    });
  }, [bankTransactions, search]);

  // Xử lý nộp tiền thủ công (Chặng 1)
  const handleOpenPaymentDrawer = (obligation) => {
    setSelectedObligation(obligation);
    setPaymentMethod('CASH');
    setFormError('');
  };

  const handleConfirmPayment = async (e) => {
    e.preventDefault();
    if (!selectedObligation) return;

    try {
      setSubmitting(true);
      setFormError('');
      const payload = {
        amount: selectedObligation.amountDue,
        method: paymentMethod,
      };

      await paymentService.recordManualPayment(selectedObligation.id, payload);
      show(`Đã thu thành công ${formatCurrency(selectedObligation.amountDue)} cho căn hộ ${selectedObligation.apartmentNumber}!`);
      setSelectedObligation(null);
      await loadData();
    } catch (err) {
      setFormError(err.message || 'Ghi nhận thanh toán thất bại.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleReversePayment = async () => {
    if (!selectedPayment || !reverseReason.trim()) return;
    try {
      setSubmitting(true);
      await paymentService.reversePayment(selectedPayment.id, reverseReason.trim());
      show('Đã hủy phiếu thu, khoản phí quay lại trạng thái cần thu.');
      setSelectedPayment(null);
      setReverseReason('');
      await loadData();
    } catch (err) {
      show(err.message || 'Hủy phiếu thu thất bại.');
    } finally {
      setSubmitting(false);
    }
  };

  // Mở khung QR: tạo (hoặc dùng lại) yêu cầu thanh toán đang chờ của khoản phí
  const handleOpenQrModal = async (obligation) => {
    setQrModalOpen(true);
    setQrLoading(true);
    setQrError('');
    setQrData(null);

    try {
      const res = await paymentService.createFeePaymentRequest(obligation.id);
      setQrData(res);
    } catch (err) {
      setQrError(err.message || 'Không thể tạo mã QR thanh toán.');
    } finally {
      setQrLoading(false);
    }
  };

  // Cập nhật khung QR khi trạng thái yêu cầu đổi (tự hỏi định kỳ hoặc bấm kiểm tra)
  const handleQrUpdate = (updated) => {
    setQrData(updated);
    if (updated.status === 'MATCHED') {
      show('Đã nhận tiền chuyển khoản, khoản phí đã được gạch nợ.');
      loadData();
    }
  };
  usePaymentRequestPolling(qrModalOpen ? qrData : null, handleQrUpdate);

  const handleCheckQrStatus = async () => {
    if (!qrData?.id) return;
    try {
      const updated = await paymentService.getPaymentRequestById(qrData.id);
      handleQrUpdate(updated);
      if (updated.status === 'PENDING') show('Chưa nhận được tiền chuyển khoản.');
    } catch {
      show('Không kiểm tra được trạng thái, thử lại sau.');
    }
  };

  return (
    <div className="space-y-5">
      <PageHeader
        title={isResidentView ? 'Khoản phí của tôi' : 'Quản lý thu tiền & Thanh toán'}
        description={
          isResidentView
            ? 'Quét mã VietQR để thanh toán phí căn hộ hoặc tra cứu lịch sử nộp tiền.'
            : 'Thu tiền mặt, thu qua mã QR và tự động đối soát chuyển khoản.'
        }
        actions={
          <div className="flex gap-2">
            <Button variant="secondary" onClick={loadData} disabled={loading}>
              Làm mới
            </Button>
            {!isResident && (
              <details className="relative">
                <summary className="flex h-10 cursor-pointer whitespace-nowrap list-none items-center rounded-ui border border-line bg-surface px-4 text-sm font-semibold hover:bg-canvas">
                  Tùy chọn ▾
                </summary>
                <div
                  className="absolute left-0 z-10 mt-1 flex w-56 flex-col rounded-ui border border-line bg-surface p-1 shadow-lg sm:right-0 sm:left-auto"
                  onClick={(e) => e.currentTarget.parentElement.removeAttribute('open')}
                >
                  <Button variant="ghost" className="justify-start" onClick={() => setIsResidentView(!isResidentView)}>
                    {isResidentView ? 'Chuyển sang chế độ Thu ngân' : 'Xem góc nhìn Cư dân'}
                  </Button>
                </div>
              </details>
            )}
          </div>
        }
      />

      {/* Tabs */}
      <Tabs
        value={activeTab}
        onChange={setActiveTab}
        items={[
          { id: 'obligations', label: `Khoản phí cần thu (${obligations.filter(isPayable).length})` },
          { id: 'history', label: `Lịch sử phiếu thu (${payments.length})` },
          ...(!isResidentView ? [{ id: 'sepay', label: `Giao dịch ngân hàng (${bankTransactions.length})` }] : []),
        ]}
      />

      {/* Bộ lọc tìm kiếm */}
      <FilterBar>
        <SearchInput
          value={search}
          onChange={setSearch}
          placeholder={
            activeTab === 'obligations'
              ? 'Tìm theo căn hộ, khoản thu hoặc mã nghĩa vụ...'
              : activeTab === 'history'
              ? 'Tìm theo căn hộ, mã phiếu thu, người nộp...'
              : 'Tìm theo nội dung chuyển khoản, mã giao dịch...'
          }
        />
        {activeTab === 'obligations' && (
          <select
            aria-label="Lọc theo trạng thái"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className={`${inputClass} sm:w-52`}
          >
            <option value="ALL">Mọi trạng thái</option>
            <option value="UNPAID">Chưa nộp</option>
            <option value="PAID">Đã nộp</option>
          </select>
        )}
        {activeTab === 'history' && !isResident && (
          <select
            aria-label="Lọc theo hộ gia đình"
            value={householdFilter}
            onChange={(e) => handleHouseholdFilter(e.target.value)}
            className={`${inputClass} sm:w-64`}
          >
            <option value="">Tất cả hộ gia đình</option>
            {households.map((h) => (
              <option key={h.householdId} value={h.householdId}>
                {h.householdName}
                {h.apartmentNumber ? ` (${h.apartmentNumber})` : ''}
              </option>
            ))}
          </select>
        )}
      </FilterBar>

      {/* TAB 1: DANH SÁCH NGHĨA VỤ PHÍ CẦN THU */}
      {activeTab === 'obligations' && (
        <Card
          title="Danh sách khoản phí theo căn hộ"
          action={
            payableRows.length > 0 && (
              <span className="text-sm text-mute">
                Còn phải thu <b className="font-semibold tabular-nums text-ink">{formatCurrency(payableTotal)}</b> ({payableRows.length} khoản)
              </span>
            )
          }
        >
          {loading ? (
            <TableSkeleton rows={4} cols={6} />
          ) : orderedObligations.length === 0 ? (
            <EmptyState
              title="Không tìm thấy khoản phí nào"
              text="Chưa có nghĩa vụ phí phát sinh hoặc không có kết quả phù hợp với bộ lọc."
            />
          ) : (
            <DataTable
              label="Danh sách khoản phí theo căn hộ"
              rows={orderedObligations}
              rowKey="id"
              rowClass={(o) => (o.paymentStatus === 'OVERDUE' ? 'bg-bad-soft/40 shadow-[inset_3px_0_0_var(--color-bad)]' : isPayable(o) ? '' : 'text-mute')}
              columns={[
                { id: 'apartment', label: 'Căn hộ', primary: true, nowrap: true, render: (o) => <span className="font-semibold text-ink">{o.apartmentNumber || `CH-${o.apartmentId}`} <span className="font-normal text-mute">· Mã #{o.id}</span></span> },
                { id: 'fee', label: 'Khoản thu', wide: true, render: (o) => (
                  <>
                    <div className="font-semibold">{o.campaignTitle || o.feeTypeName}</div>
                    <div className="text-xs text-mute">{o.feeTypeName}</div>
                  </>
                ) },
                { id: 'area', label: 'Diện tích', align: 'right', nowrap: true, className: 'tabular-nums', render: (o) => `${o.areaSnapshot} m²` },
                { id: 'unit', label: 'Đơn giá', align: 'right', nowrap: true, className: 'tabular-nums', render: (o) => `${formatCurrency(o.unitPriceSnapshot)}/m²` },
                { id: 'amount', label: 'Số tiền', align: 'right', nowrap: true, className: 'font-bold tabular-nums text-ink', render: (o) => formatCurrency(o.amountDue) },
                { id: 'status', label: 'Trạng thái', nowrap: true, render: (o) => (
                  <Badge value={o.paymentStatus === 'PAID' ? 'Đã nộp' : o.paymentStatus === 'OVERDUE' ? 'Quá hạn' : o.paymentStatus === 'CANCELLED' ? 'Đã hủy' : 'Chưa nộp'} />
                ) },
                { id: 'actions', actions: true, render: (o) => isPayable(o) ? (
                  <>
                    <Button size="sm" variant="primary" onClick={() => handleOpenQrModal(o)}>Tạo mã QR</Button>
                    {!isResidentView && (
                      <Button size="sm" variant="secondary" onClick={() => handleOpenPaymentDrawer(o)}>Thu tiền mặt</Button>
                    )}
                  </>
                ) : <span className="text-mute">—</span> },
              ]}
            />
          )}
        </Card>
      )}

      {/* TAB 2: LỊCH SỬ GIAO DỊCH THANH TOÁN */}
      {activeTab === 'history' && (
        <Card
          title="Lịch sử các phiếu thu & giao dịch"
          action={householdFilter && <span className="text-xs text-mute">Chỉ hiện khoản phí bắt buộc của hộ này; đóng góp tự nguyện không thuộc hộ nào.</span>}
        >
          {loading ? (
            <TableSkeleton rows={4} cols={6} />
          ) : filteredPayments.length === 0 ? (
            <EmptyState
              title="Chưa có giao dịch nào"
              text="Các khoản tiền được thu hoặc đối soát tự động sẽ hiển thị tại đây."
            />
          ) : (
            <DataTable
              label="Lịch sử phiếu thu"
              rows={filteredPayments}
              rowKey="id"
              columns={[
                { id: 'code', label: 'Mã phiếu', primary: true, render: (p) => <span className="font-semibold text-primary">PT-{String(p.id).padStart(5, '0')}</span> },
                { id: 'apartment', label: 'Căn hộ', className: 'font-semibold', render: (p) => p.apartmentNumber || `CH-${p.apartmentId}` },
                { id: 'campaign', label: 'Khoản thu / chiến dịch', wide: true, render: (p) => p.campaignTitle || 'Phí quản lý & dịch vụ' },
                { id: 'amount', label: 'Số tiền', align: 'right', nowrap: true, className: 'font-bold tabular-nums text-ink', render: (p) => formatCurrency(p.amount) },
                { id: 'method', label: 'Phương thức', render: (p) => (
                  <span className="text-xs font-semibold">
                    {p.paymentMethod === 'CASH' && 'Tiền mặt'}
                    {p.paymentMethod === 'BANK_TRANSFER' && 'Chuyển khoản'}
                    {p.paymentMethod === 'QR' && 'Quét mã QR'}{' '}
                    <span className="font-normal text-mute">({p.paymentSource === 'MANUAL' ? 'Thủ công' : 'Tự động'})</span>
                  </span>
                ) },
                { id: 'paidAt', label: 'Thời gian nộp', className: 'text-mute', render: (p) => formatDate(p.paidAt) },
                { id: 'status', label: 'Trạng thái', nowrap: true, render: (p) => <Badge value={p.paymentStatus === 'CONFIRMED' ? 'Đã xác nhận' : 'Đã hủy'} /> },
                { id: 'actions', label: 'Chi tiết', actions: true, render: (p) => <Button size="sm" variant="ghost" onClick={() => setSelectedPayment(p)}>Xem phiếu</Button> },
              ]}
            />
          )}
        </Card>
      )}

      {/* TAB 3: BIẾN ĐỘNG NGÂN HÀNG SEPAY */}
      {activeTab === 'sepay' && !isResidentView && (
        <Card
          title="Nhật ký biến động số dư ngân hàng qua SePay"
        >
          {loading ? (
            <TableSkeleton rows={4} cols={6} />
          ) : filteredBankTransactions.length === 0 ? (
            <EmptyState
              title="Chưa nhận được biến động nào từ SePay"
              text="Khi có người chuyển khoản vào số tài khoản chung cư, SePay sẽ gửi webhook tự động tới đây."
            />
          ) : (
            <DataTable
              label="Biến động số dư ngân hàng"
              rows={filteredBankTransactions}
              rowKey="id"
              columns={[
                { id: 'txid', label: 'Mã GD SePay', primary: true, render: (tx) => <span className="font-semibold text-primary">{tx.externalTransactionId}</span> },
                { id: 'amount', label: 'Số tiền', align: 'right', nowrap: true, className: 'font-bold tabular-nums text-ink', render: (tx) => formatCurrency(tx.amount) },
                { id: 'direction', label: 'Hướng', className: 'font-semibold text-ok', render: () => 'Tiền vào' },
                { id: 'content', label: 'Nội dung chuyển khoản', wide: true, className: 'max-w-xs truncate', render: (tx) => <span title={tx.content}>{tx.content}</span> },
                { id: 'time', label: 'Thời gian', className: 'text-xs text-mute', render: (tx) => formatDate(tx.transactionDate) },
                { id: 'status', label: 'Trạng thái đối soát', nowrap: true, render: (tx) => (
                  <Badge
                    value={
                      tx.processingStatus === 'MATCHED'
                        ? 'Đã khớp'
                        : tx.processingStatus === 'RECEIVED'
                        ? 'Mới nhận'
                        : tx.processingStatus === 'INVALID'
                        ? 'Không hợp lệ'
                        : 'Chưa khớp'
                    }
                  />
                ) },
                { id: 'notes', label: 'Ghi chú', wide: true, className: 'max-w-xs truncate text-xs text-mute', render: (tx) => <span title={tx.notes}>{tx.notes || '—'}</span> },
              ]}
            />
          )}
        </Card>
      )}

      {/* KHUNG THANH TOÁN VIETQR: tự cập nhật khi SePay báo đã nhận tiền */}
      <Modal
        open={qrModalOpen}
        title="Thanh toán bằng mã QR"
        onClose={() => setQrModalOpen(false)}
        maxWidth="max-w-md"
        footer={
          <>
            {qrData?.status === 'PENDING' && (
              <Button variant="secondary" onClick={handleCheckQrStatus}>Kiểm tra trạng thái</Button>
            )}
            <Button onClick={() => setQrModalOpen(false)}>Đóng</Button>
          </>
        }
      >
        {qrLoading ? (
          <div className="py-16 text-center text-sm text-mute">Đang tạo mã VietQR...</div>
        ) : qrError ? (
          <Alert tone="bad" title="Không tạo được mã QR">{qrError}</Alert>
        ) : qrData ? (
          <div className="space-y-4">
            {qrData.status === 'MATCHED' ? (
              <div className="space-y-2 rounded-[10px] bg-ok-soft px-5 py-8 text-center">
                <span className="mx-auto flex size-11 items-center justify-center rounded-full bg-ok text-white"><Icon name="check" /></span>
                <p className="font-semibold text-ok">Đã nhận tiền chuyển khoản</p>
                <p className="text-sm text-mute">Khoản phí đã được gạch nợ và phiếu thu được tạo tự động.</p>
              </div>
            ) : qrData.status === 'PENDING' ? (
              <div className="text-center">
                <img src={qrData.qrCodeUrl} alt={`Mã VietQR chuyển ${formatCurrency(qrData.amount)}`} className="mx-auto size-56 rounded-ui border border-line bg-white object-contain p-2" />
                <p className="mt-3 flex items-center justify-center gap-2 text-sm text-mute">
                  <span className="size-2 animate-pulse rounded-full bg-primary" aria-hidden="true" />
                  Đang chờ chuyển khoản, màn hình tự cập nhật khi nhận được tiền.
                </p>
              </div>
            ) : (
              <Alert tone="warn" title={qrData.status === 'EXPIRED' ? 'Mã QR đã hết hạn' : 'Yêu cầu đã bị hủy'}>
                Đóng khung này và tạo mã QR mới để thanh toán.
              </Alert>
            )}

            <dl className="divide-y divide-line rounded-[10px] border border-line text-sm">
              <div className="flex justify-between gap-3 px-4 py-2.5"><dt className="text-mute">Ngân hàng</dt><dd className="font-medium">{qrData.bankId}</dd></div>
              <div className="flex items-center justify-between gap-3 px-4 py-2.5">
                <dt className="text-mute">Số tài khoản</dt>
                <dd className="flex items-center gap-2 font-medium tabular-nums">{qrData.accountNumber}
                  <Button type="button" size="sm" variant="ghost" onClick={() => copyToClipboard(qrData.accountNumber, 'Số tài khoản')}>Sao chép</Button>
                </dd>
              </div>
              <div className="flex justify-between gap-3 px-4 py-2.5"><dt className="text-mute">Chủ tài khoản</dt><dd className="text-right font-medium">{qrData.accountName}</dd></div>
              <div className="flex justify-between gap-3 px-4 py-2.5"><dt className="text-mute">Số tiền</dt><dd className="font-semibold tabular-nums text-ink">{formatCurrency(qrData.amount)}</dd></div>
              <div className="flex items-center justify-between gap-3 bg-soft/60 px-4 py-2.5">
                <dt className="text-mute">Nội dung chuyển khoản</dt>
                <dd className="flex items-center gap-2 font-semibold tracking-wide text-primary">{qrData.paymentReference}
                  <Button type="button" size="sm" variant="ghost" onClick={() => copyToClipboard(qrData.paymentReference, 'Nội dung chuyển khoản')}>Sao chép</Button>
                </dd>
              </div>
            </dl>
            {qrData.status === 'PENDING' && (
              <p className="text-xs text-mute">
                Chuyển đúng số tiền và giữ nguyên nội dung <b className="text-ink">{qrData.paymentReference}</b> để hệ thống tự gạch nợ.
                {qrData.expiresAt && <> Mã hết hạn lúc {formatDate(qrData.expiresAt)}.</>}
              </p>
            )}
          </div>
        ) : null}
      </Modal>

      {/* DRAWER GHI NHẬN NỘP TIỀN THỦ CÔNG (CHẶNG 1) */}
      <Drawer
        open={!!selectedObligation}
        title="Ghi nhận nộp tiền thu phí"
        onClose={() => !submitting && setSelectedObligation(null)}
        footer={selectedObligation && (
          <>
            <Button type="button" variant="secondary" onClick={() => setSelectedObligation(null)} disabled={submitting}>
              Hủy bỏ
            </Button>
            <Button type="submit" form="cash-payment-form" variant="primary" disabled={submitting}>
              {submitting ? 'Đang lưu...' : 'Xác nhận đã thu đủ'}
            </Button>
          </>
        )}
      >
        {selectedObligation && (
          <form id="cash-payment-form" onSubmit={handleConfirmPayment} className="space-y-5">
            {formError && (
              <Alert tone="bad" title="Không thể ghi nhận thanh toán">
                {formError}
              </Alert>
            )}

            <div className="rounded-ui bg-canvas p-4 space-y-2.5 text-sm">
              <div className="flex justify-between">
                <span className="text-mute">Căn hộ:</span>
                <b className="text-ink">{selectedObligation.apartmentNumber || `Căn hộ ${selectedObligation.apartmentId}`}</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Khoản thu:</span>
                <span className="font-semibold text-right">{selectedObligation.campaignTitle || selectedObligation.feeTypeName}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Diện tích tính phí:</span>
                <span>{selectedObligation.areaSnapshot} m²</span>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Đơn giá áp dụng:</span>
                <span>{formatCurrency(selectedObligation.unitPriceSnapshot)}/m²</span>
              </div>
              <div className="flex justify-between border-t border-line pt-2 text-base">
                <span className="font-bold text-ink">Số tiền phải thu:</span>
                <b className="text-lg text-primary">{formatCurrency(selectedObligation.amountDue)}</b>
              </div>
            </div>

            <div className="space-y-4">
              <Field label="Phương thức thu tiền *">
                <select
                  value={paymentMethod}
                  onChange={(e) => setPaymentMethod(e.target.value)}
                  className={inputClass}
                  disabled={submitting}
                >
                  <option value="CASH">Tiền mặt tại văn phòng BQT</option>
                  <option value="BANK_TRANSFER">Chuyển khoản trực tiếp vào TK chung cư</option>
                </select>
              </Field>
            </div>

          </form>
        )}
      </Drawer>

      {/* DRAWER CHI TIẾT PHIẾU THU */}
      <Drawer
        open={!!selectedPayment}
        title="Chi tiết phiếu thu"
        onClose={() => setSelectedPayment(null)}
        footer={selectedPayment && (
          <>
            <Button variant="secondary" onClick={() => setSelectedPayment(null)}>
              Đóng
            </Button>
            {role === 'BQT' && selectedPayment.paymentStatus === 'CONFIRMED' && (
              <Button variant="ghost" className="ml-auto !text-bad hover:!bg-bad-soft" onClick={handleReversePayment} disabled={submitting || !reverseReason.trim()}>
                Hủy phiếu thu
              </Button>
            )}
          </>
        )}
      >
        {selectedPayment && (
          <div className="space-y-5">
            <div className="rounded-ui bg-canvas p-4 space-y-3 text-sm">
              <div className="flex justify-between">
                <span className="text-mute">Mã phiếu thu:</span>
                <b className="text-primary text-base">PT-{String(selectedPayment.id).padStart(5, '0')}</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Căn hộ:</span>
                <b className="text-ink">{selectedPayment.apartmentNumber || `CH-${selectedPayment.apartmentId}`}</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Khoản thu / Chiến dịch:</span>
                <span className="font-semibold text-right">{selectedPayment.campaignTitle || 'Khoản thu chung cư'}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Số tiền đã thu:</span>
                <b className="text-lg text-ink">{formatCurrency(selectedPayment.amount)}</b>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Phương thức:</span>
                <span className="font-semibold">
                  {selectedPayment.paymentMethod === 'CASH' && 'Tiền mặt'}
                  {selectedPayment.paymentMethod === 'BANK_TRANSFER' && 'Chuyển khoản'}
                  {selectedPayment.paymentMethod === 'QR' && 'Quét mã QR'}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Nguồn ghi nhận:</span>
                <span>{selectedPayment.paymentSource === 'MANUAL' ? 'Thu ngân ghi nhận' : 'Tự động từ SePay'}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Thời gian thu:</span>
                <span>{formatDate(selectedPayment.paidAt)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-mute">Trạng thái:</span>
                <Badge value={selectedPayment.paymentStatus === 'CONFIRMED' ? 'Đã xác nhận' : 'Đã hủy'} />
              </div>
              {selectedPayment.paymentStatus === 'REVERSED' && (
                <div className="border-t border-line pt-2">
                  <span className="text-mute block text-xs mb-1">Lý do hủy phiếu ({formatDate(selectedPayment.reversedAt)}):</span>
                  <p className="text-sm italic">{selectedPayment.reversalReason || '—'}</p>
                </div>
              )}
            </div>

            {role === 'BQT' && selectedPayment.paymentStatus === 'CONFIRMED' && (
              <Field label="Lý do hủy phiếu thu (chỉ BQT)">
                <input
                  value={reverseReason}
                  onChange={(e) => setReverseReason(e.target.value)}
                  className={inputClass}
                  placeholder="Ví dụ: Nhập nhầm căn hộ"
                  disabled={submitting}
                />
              </Field>
            )}

          </div>
        )}
      </Drawer>

      <Toast message={message} />
    </div>
  );
}

export default PaymentsPage;
