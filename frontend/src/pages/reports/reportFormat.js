// Định dạng dùng chung cho Tổng quan và Thống kê (F07).
/** Định dạng tiền VND dùng chung toàn hệ thống: "1.578.500 ₫". Rỗng thành 0, giá trị không phải số giữ nguyên chữ. */
export const formatMoney = (value) => {
  if (value === null || value === undefined || value === '') return '0 ₫';
  const num = Number(value);
  if (Number.isNaN(num)) return String(value);
  return `${num.toLocaleString('vi-VN')} ₫`;
};

export const formatPercent = (value) => `${Number(value ?? 0).toLocaleString('vi-VN', { maximumFractionDigits: 2 })}%`;

/** "2026-10" -> "10/2026" */
export const formatPeriod = (period) => (period ? period.split('-').reverse().join('/') : '—');

export const campaignStatusLabels = {
  DRAFT: 'Mới tạo',
  ACTIVE: 'Đang thu',
  CLOSED: 'Hoàn thành',
  CANCELLED: 'Hủy bỏ',
};

/** byPeriod của API -> dữ liệu BarChart (triệu đồng), lấy 6 kỳ mới nhất. */
export const toChartData = (byPeriod = []) =>
  [...byPeriod]
    .filter((row) => Number(row.totalDue) > 0)
    .sort((a, b) => a.feePeriod.localeCompare(b.feePeriod))
    .slice(-6)
    .map((row) => ({
      period: formatPeriod(row.feePeriod),
      due: Number(row.totalDue) / 1e6,
      paid: Number(row.totalCollected) / 1e6,
    }));
