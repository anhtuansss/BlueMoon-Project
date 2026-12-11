import { useEffect, useState } from 'react';
import { Alert, Badge, Button, EmptyState, Field, inputClass, Modal } from '../../components/ui';
import { feeService } from '../../services/feeService';
import { formatMoney } from '../reports/reportFormat';

const formatDateTime = (value) => (value ? new Date(value).toLocaleString('vi-VN') : '—');

/**
 * Chi tiết một nghĩa vụ phí (F05) cho BQT/NV: lịch sử điều chỉnh số tiền.
 * Chỉ BQT thấy nút "Điều chỉnh số tiền", và chỉ khi nghĩa vụ chưa thanh toán.
 */
export function ObligationDetailModal({ obligation, isBqt, statusLabel, onClose, onAdjusted }) {
  const [history, setHistory] = useState([]);
  const [historyError, setHistoryError] = useState('');
  const [adjusting, setAdjusting] = useState(false);
  const [newAmount, setNewAmount] = useState('');
  const [reason, setReason] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    feeService
      .getFeeObligationHistory(obligation.id)
      .then((rows) => setHistory(rows || []))
      .catch((err) => setHistoryError(err.message || 'Không tải được lịch sử điều chỉnh.'));
  }, [obligation.id]);

  // OVERDUE chỉ là UNPAID quá hạn (suy diễn ở backend), vẫn điều chỉnh được.
  const canAdjust = isBqt && (obligation.paymentStatus === 'UNPAID' || obligation.paymentStatus === 'OVERDUE');

  const submit = async (e) => {
    e.preventDefault();
    const value = Number(newAmount);
    if (newAmount === '' || !Number.isInteger(value) || value < 0) return setError('Số tiền mới phải là số nguyên không âm.');
    if (!reason.trim()) return setError('Vui lòng nhập lý do điều chỉnh.');
    setBusy(true);
    setError('');
    try {
      await feeService.adjustFeeObligationAmount(obligation.id, { newAmountDue: value, reason: reason.trim() });
      onAdjusted(`Đã điều chỉnh số tiền thành ${formatMoney(value)}.`);
    } catch (err) {
      setError(err.message || 'Điều chỉnh số tiền thất bại.');
    } finally {
      setBusy(false);
    }
  };

  const footer = adjusting ? (
    <>
      <Button variant="secondary" onClick={() => setAdjusting(false)} disabled={busy}>Quay lại</Button>
      <Button onClick={submit} disabled={busy}>{busy ? 'Đang lưu...' : 'Lưu điều chỉnh'}</Button>
    </>
  ) : (
    <>
      <Button variant="secondary" onClick={onClose}>Đóng</Button>
      {canAdjust && <Button onClick={() => setAdjusting(true)}>Điều chỉnh số tiền</Button>}
    </>
  );

  return (
    <Modal
      open
      title={`Nghĩa vụ phí căn hộ ${obligation.apartmentNumber || `#${obligation.apartmentId}`}`}
      onClose={() => !busy && onClose()}
      footer={footer}
      maxWidth="max-w-2xl"
    >
      <div className="space-y-4 text-sm">
        <div className="space-y-2 rounded-ui border border-line bg-canvas p-3">
          <div className="flex justify-between">
            <span className="text-mute">Số tiền phải đóng:</span>
            <b className="tabular-nums">{formatMoney(obligation.amountDue)}</b>
          </div>
          <div className="flex justify-between">
            <span className="text-mute">Đơn giá chốt:</span>
            <b className="tabular-nums">{formatMoney(obligation.unitPriceSnapshot)}/m²</b>
          </div>
          <div className="flex justify-between">
            <span className="text-mute">Trạng thái:</span>
            <Badge value={statusLabel(obligation.paymentStatus)} />
          </div>
        </div>

        {adjusting ? (
          <form onSubmit={submit} className="space-y-4">
            {error && <Alert tone="bad" title="Không thể điều chỉnh">{error}</Alert>}
            <Field label="Số tiền mới (VNĐ)">
              <input
                type="number"
                min="0"
                step="1"
                className={inputClass}
                value={newAmount}
                onChange={(e) => setNewAmount(e.target.value)}
              />
            </Field>
            <Field label="Lý do điều chỉnh">
              <textarea
                rows={3}
                className={inputClass}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
              />
            </Field>
          </form>
        ) : (
          <>
            <h3 className="font-bold text-ink">Lịch sử điều chỉnh</h3>
            {historyError && <Alert tone="bad" title="Lỗi">{historyError}</Alert>}
            {history.length === 0 ? (
              <EmptyState title="Chưa có điều chỉnh" text="Số tiền của nghĩa vụ này chưa từng được điều chỉnh." />
            ) : (
              <div className="overflow-x-auto rounded-ui border border-line">
                <table className="min-w-full text-left text-xs">
                  <thead className="bg-canvas uppercase text-mute">
                    <tr>
                      <th className="px-3 py-2.5">Thời gian</th>
                      <th className="px-3 py-2.5">Số tiền cũ</th>
                      <th className="px-3 py-2.5">Số tiền mới</th>
                      <th className="px-3 py-2.5">Lý do</th>
                      <th className="px-3 py-2.5">Người sửa</th>
                    </tr>
                  </thead>
                  <tbody>
                    {history.map((h) => (
                      <tr key={h.id} className="border-t border-line">
                        <td className="px-3 py-2 tabular-nums">{formatDateTime(h.changedAt)}</td>
                        <td className="px-3 py-2 tabular-nums">{formatMoney(h.oldAmountDue)}</td>
                        <td className="px-3 py-2 font-semibold tabular-nums">{formatMoney(h.newAmountDue)}</td>
                        <td className="px-3 py-2">{h.reason}</td>
                        <td className="px-3 py-2">{h.changedByUsername || `#${h.changedBy}`}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </>
        )}
      </div>
    </Modal>
  );
}
