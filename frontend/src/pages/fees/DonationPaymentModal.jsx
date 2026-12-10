import { useState } from 'react';
import { Alert, Button, Field, inputClass, Modal } from '../../components/ui';
import { paymentService } from '../../services/paymentService';
import { formatMoney } from '../reports/reportFormat';
import { usePaymentRequestPolling } from '../payments/usePaymentRequestPolling';

/**
 * Đóng góp tự nguyện (F06).
 * mode "record": BQT/NV ghi nhận tiền đã nhận. mode "qr": tạo mã QR, người đóng tự chọn số tiền.
 */
export function DonationPaymentModal({ campaign, mode, isStaff, apartments, onClose, onDone }) {
  const [apartmentId, setApartmentId] = useState('');
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState('CASH');
  const [qr, setQr] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const run = async (action) => {
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (err) {
      setError(err.message || 'Không thể thực hiện thao tác.');
    } finally {
      setBusy(false);
    }
  };

  const submit = (e) => {
    e.preventDefault();
    const value = Number(amount);
    if (isStaff && !apartmentId) return setError('Vui lòng chọn căn hộ đóng góp.');
    if (!Number.isInteger(value) || value <= 0) return setError('Số tiền phải là số nguyên lớn hơn 0.');
    const body = { amount: value, ...(isStaff ? { apartmentId } : {}) };
    return run(async () => {
      if (mode === 'record') {
        await paymentService.recordManualDonationPayment(campaign.id, { ...body, method });
        onDone(`Đã ghi nhận ${formatMoney(value)} đóng góp.`);
      } else {
        setQr(await paymentService.createDonationPaymentRequest(campaign.id, body));
      }
    });
  };

  const refresh = async () => {
    const latest = await paymentService.getPaymentRequestById(qr.id);
    setQr(latest);
  };
  // Tự hỏi lại trạng thái cho tới khi SePay báo đã nhận tiền.
  usePaymentRequestPolling(qr, setQr);

  const waiting = qr && qr.status === 'PENDING';
  const footer = qr ? (
    <>
      <Button variant="secondary" onClick={onClose}>Đóng</Button>
      {waiting && <Button onClick={() => run(refresh)} disabled={busy}>Kiểm tra trạng thái</Button>}
    </>
  ) : (
    <>
      <Button variant="secondary" onClick={onClose} disabled={busy}>Hủy</Button>
      <Button onClick={submit} disabled={busy}>{mode === 'record' ? 'Ghi nhận' : 'Tạo mã QR'}</Button>
    </>
  );

  return (
    <Modal
      open
      title={`${mode === 'record' ? 'Ghi nhận đóng góp' : 'Đóng góp qua QR'}: ${campaign.campaignName}`}
      onClose={onClose}
      footer={footer}
    >
      <div className="space-y-4">
        {error && <Alert tone="bad" title="Không thể thực hiện">{error}</Alert>}
        {qr ? (
          <div className="space-y-3 text-center text-sm">
            {waiting && <img src={qr.qrCodeUrl} alt="Mã VietQR" className="mx-auto size-52 rounded-ui border border-line bg-white object-contain p-2" />}
            <p>
              {qr.bankId} · <b>{qr.accountNumber}</b> · {qr.accountName}
            </p>
            <p>Số tiền: <b>{formatMoney(qr.amount)}</b></p>
            <p>Nội dung chuyển khoản: <b>{qr.paymentReference}</b></p>
            <p className={`font-semibold ${qr.status === 'MATCHED' ? 'text-ok' : waiting ? '' : 'text-warn'}`}>
              {qr.status === 'MATCHED'
                ? 'Đã nhận được khoản đóng góp'
                : waiting
                ? 'Đang chờ chuyển khoản, màn hình tự cập nhật khi nhận được tiền'
                : 'Mã QR đã hết hạn hoặc bị hủy, hãy tạo mã mới'}
            </p>
          </div>
        ) : (
          <form onSubmit={submit} className="space-y-4">
            {isStaff && (
              <Field label="Căn hộ đóng góp">
                <select className={inputClass} value={apartmentId} onChange={(e) => setApartmentId(e.target.value)}>
                  <option value="">-- Chọn căn hộ --</option>
                  {apartments.map((a) => (
                    <option key={a.apartmentId} value={a.apartmentId}>{a.apartmentNumber}</option>
                  ))}
                </select>
              </Field>
            )}
            <Field label="Số tiền (VNĐ)">
              <input type="number" min="1" step="1" className={inputClass} value={amount} onChange={(e) => setAmount(e.target.value)} />
            </Field>
            {mode === 'record' && (
              <Field label="Phương thức">
                <select className={inputClass} value={method} onChange={(e) => setMethod(e.target.value)}>
                  <option value="CASH">Tiền mặt</option>
                  <option value="BANK_TRANSFER">Chuyển khoản</option>
                </select>
              </Field>
            )}
          </form>
        )}
      </div>
    </Modal>
  );
}
