import { useEffect, useRef } from 'react';
import { paymentService } from '../../services/paymentService';

/**
 * Khi yêu cầu thanh toán QR đang chờ (PENDING), hỏi lại trạng thái định kỳ cho tới khi
 * webhook SePay đối soát xong, hết hạn hoặc khung QR bị đóng.
 */
export function usePaymentRequestPolling(request, onUpdate, interval = 4000) {
  const onUpdateRef = useRef(onUpdate);
  useEffect(() => {
    onUpdateRef.current = onUpdate;
  }, [onUpdate]);

  const id = request?.id;
  const pending = request?.status === 'PENDING';

  useEffect(() => {
    if (!id || !pending) return undefined;
    let stopped = false;
    const timer = window.setInterval(async () => {
      try {
        const latest = await paymentService.getPaymentRequestById(id);
        if (!stopped) onUpdateRef.current(latest);
      } catch {
        // Lỗi mạng tạm thời: lần hỏi sau thử lại.
      }
    }, interval);
    return () => {
      stopped = true;
      window.clearInterval(timer);
    };
  }, [id, pending, interval]);
}
