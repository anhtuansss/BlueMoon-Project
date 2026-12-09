import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Alert, Badge, Button, Card, EmptyState, Kpi, PageHeader } from '../../components/ui';
import { BarChart } from '../../components/ui/BarChart';
import { reportService } from '../../services/reportService';
import { campaignStatusLabels, formatMoney, formatPercent, formatPeriod, toChartData } from '../reports/reportFormat';

const shortcuts = [
  ['/fees', 'Tạo khoản thu'],
  ['/payments', 'Ghi nhận nộp tiền'],
  ['/reports', 'Xem thống kê'],
];

export function DashboardPage() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback(
    () =>
      reportService
        .getDashboard()
        .then((result) => {
          setData(result);
          setError('');
        })
        .catch((err) => setError(err.message || 'Không thể tải số liệu tổng quan.')),
    [],
  );

  useEffect(() => {
    load();
  }, [load]);

  const header = <PageHeader title="Tổng quan" description="Theo dõi nhanh tình hình vận hành và thu phí chung cư." />;

  if (!data) {
    return (
      <div className="space-y-5">
        {header}
        {error ? (
          <>
            <Alert tone="bad" title="Không tải được dữ liệu">{error}</Alert>
            <Button variant="secondary" onClick={load}>Thử lại</Button>
          </>
        ) : (
          <p className="text-sm text-mute">Đang tải số liệu...</p>
        )}
      </div>
    );
  }

  const summary = data.mandatorySummary;
  const chart = toChartData(data.byPeriod);

  return (
    <div className="space-y-5">
      {header}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Kpi
          icon="building"
          label="Căn hộ đang hoạt động"
          value={`${data.activeApartments} / ${data.totalApartments}`}
          caption={`${data.inactiveApartments} căn hộ ngừng sử dụng`}
        />
        <Kpi icon="users" label="Cư dân đang quản lý" value={data.totalResidents} caption="Toàn chung cư" />
        <Kpi
          icon="receipt"
          label="Tổng phải thu"
          value={formatMoney(summary.totalDue)}
          caption={`${data.openCampaignCount} đợt thu đang mở`}
        />
        <Kpi
          icon="wallet"
          label="Tổng đã thu"
          value={formatMoney(summary.totalCollected)}
          caption={`${formatPercent(summary.collectionRate)} đã hoàn thành`}
        />
      </div>

      <div className="grid gap-5 xl:grid-cols-12">
        <Card title="Phải thu và đã thu theo kỳ" className="xl:col-span-7">
          {chart.length ? <BarChart data={chart} /> : <EmptyState title="Chưa có đợt thu nào" />}
        </Card>
        <Card title="Thao tác nhanh" className="xl:col-span-5">
          <div className="grid gap-2 p-4 sm:grid-cols-3 xl:grid-cols-1">
            {shortcuts.map(([to, label]) => (
              <Link key={to} to={to} className="rounded-ui border border-line p-3 text-sm font-semibold hover:border-primary hover:bg-soft">
                {label}
                <span className="float-right text-soft-ink">→</span>
              </Link>
            ))}
          </div>
        </Card>
      </div>

      <Card title="Đợt thu gần đây" action={<Link to="/fees" className="text-sm font-semibold text-soft-ink">Xem tất cả</Link>}>
        {data.recentCampaigns.length ? (
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="bg-canvas text-xs uppercase text-mute">
                <tr>
                  <th className="px-4 py-3">Khoản thu</th>
                  <th className="px-4 py-3">Kỳ</th>
                  <th className="px-4 py-3 text-right">Phải thu</th>
                  <th className="px-4 py-3 text-right">Đã thu</th>
                  <th className="px-4 py-3">Trạng thái</th>
                </tr>
              </thead>
              <tbody>
                {data.recentCampaigns.map((row) => (
                  <tr key={row.campaignId} className="border-t border-line">
                    <td className="px-4 py-3 font-semibold">{row.campaignName}</td>
                    <td className="px-4 py-3">{formatPeriod(row.feePeriod)}</td>
                    <td className="px-4 py-3 text-right tabular-nums">{formatMoney(row.totalDue)}</td>
                    <td className="px-4 py-3 text-right tabular-nums">{formatMoney(row.totalCollected)}</td>
                    <td className="px-4 py-3"><Badge value={campaignStatusLabels[row.status] || row.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <EmptyState title="Chưa có đợt thu nào" />
        )}
      </Card>
    </div>
  );
}
