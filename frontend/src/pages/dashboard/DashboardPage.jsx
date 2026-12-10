import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Alert, Badge, Button, Card, EmptyState, Icon, PageHeader, Skeleton } from '../../components/ui';
import { MoonGauge } from '../../components/ui/MoonGauge';
import { AnimatedNumber } from '../../components/ui/AnimatedNumber';
import { BarChart } from '../../components/ui/BarChart';
import { reportService } from '../../services/reportService';
import { campaignStatusLabels, formatMoney, formatPercent, formatPeriod, toChartData } from '../reports/reportFormat';

/** Khung xương đúng hình dạng trang để bố cục không nhảy khi dữ liệu về. */
function DashboardSkeleton() {
  return (
    <div role="status" aria-label="Đang tải số liệu" className="space-y-5">
      <Skeleton className="h-[220px] w-full rounded-[10px]" />
      <Skeleton className="h-6 w-56" />
      <Skeleton className="h-[200px] w-full" />
    </div>
  );
}

function Fact({ icon, label, value, note }) {
  return (
    <div className="flex items-start gap-3">
      <span className="mt-0.5 flex size-9 shrink-0 items-center justify-center rounded-sm bg-white/10 text-lg text-moon">
        <Icon name={icon} />
      </span>
      <div className="min-w-0">
        <p className="text-sm text-slate-300">{label}</p>
        <p className="text-xl font-semibold tabular-nums">{value}</p>
        <p className="text-xs text-slate-400">{note}</p>
      </div>
    </div>
  );
}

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

  const header = (
    <PageHeader
      title="Tổng quan"
      description="Theo dõi nhanh tình hình vận hành và thu phí chung cư."
      actions={
        <>
          <Link to="/fees" className="inline-flex h-10 items-center rounded-ui px-4 text-sm font-semibold text-primary hover:bg-soft">Tạo khoản thu</Link>
          <Link to="/payments" className="inline-flex h-10 items-center rounded-ui bg-primary px-4 text-sm font-semibold text-white hover:bg-[#1f3bb3]">Ghi nhận nộp tiền</Link>
        </>
      }
    />
  );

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
          <DashboardSkeleton />
        )}
      </div>
    );
  }

  const summary = data.mandatorySummary;
  const chart = toChartData(data.byPeriod);

  return (
    <div className="space-y-5">
      {header}
      <section
        aria-label="Tình hình thu phí"
        className="grid gap-8 overflow-hidden rounded-[10px] bg-midnight p-6 text-white shadow-card sm:p-8 lg:grid-cols-[auto_1fr_auto] lg:items-center"
      >
        <MoonGauge value={summary.collectionRate} />
        <div>
          <p className="text-sm text-slate-300">Đã thu trên tổng phải thu</p>
          <p className="mt-1 text-4xl font-bold tracking-tight tabular-nums sm:text-5xl">
            <AnimatedNumber value={Number(summary.collectionRate ?? 0)} format={formatPercent} duration={1100} />
          </p>
          <p className="mt-3 text-sm text-slate-300">
            <b className="font-semibold text-white"><AnimatedNumber value={Number(summary.totalCollected)} format={formatMoney} duration={1100} /></b> đã thu, trên{' '}
            <b className="font-semibold text-white"><AnimatedNumber value={Number(summary.totalDue)} format={formatMoney} duration={1100} /></b> phải thu từ{' '}
            {data.openCampaignCount} đợt thu đang mở.
          </p>
        </div>
        <div className="grid gap-5 border-t border-white/10 pt-6 sm:grid-cols-2 lg:min-w-[260px] lg:grid-cols-1 lg:border-t-0 lg:border-l lg:pt-0 lg:pl-8">
          <Fact
            icon="building"
            label="Căn hộ đang hoạt động"
            value={`${data.activeApartments} / ${data.totalApartments}`}
            note={`${data.inactiveApartments} căn hộ ngừng sử dụng`}
          />
          <Fact icon="users" label="Cư dân đang quản lý" value={data.totalResidents} note="Toàn chung cư" />
        </div>
      </section>

      <section aria-label="Đợt thu đang theo dõi" className="rounded-[10px] border border-line/60 bg-surface shadow-card">
        <div className="flex items-baseline justify-between px-5 pt-4 pb-2">
          <h2 className="text-lg font-bold">Đợt thu đang theo dõi</h2>
          <Link to="/reports" className="text-sm font-medium text-primary hover:underline">Xem thống kê chi tiết</Link>
        </div>
        {data.recentCampaigns.length ? (
          <ul className="divide-y divide-line border-t border-line">
            {data.recentCampaigns.map((row) => {
              const due = Number(row.totalDue || 0);
              const got = Number(row.totalCollected || 0);
              const rate = due > 0 ? Math.min(100, (got / due) * 100) : 0;
              return (
                <li key={row.campaignId} className="grid items-center gap-x-8 gap-y-2 py-4 md:grid-cols-[minmax(0,1.2fr)_minmax(0,1.4fr)_9rem] px-5">
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-ink">{row.campaignName}</p>
                    <p className="mt-0.5 flex items-center gap-2 text-sm text-mute">
                      Kỳ {formatPeriod(row.feePeriod)} <Badge value={campaignStatusLabels[row.status] || row.status} />
                    </p>
                  </div>
                  <div>
                    <div className="h-1.5 overflow-hidden bg-slate-200" role="img" aria-label={`Đã thu ${formatPercent(rate)}`}>
                      <i className="bm-grow block h-full bg-primary" style={{ width: `${rate}%` }} />
                    </div>
                    <p className="mt-1.5 text-sm text-mute tabular-nums">
                      <b className="font-semibold text-ink">{formatMoney(got)}</b> / {formatMoney(due)} · {formatPercent(rate)}
                    </p>
                  </div>
                  <div className="md:text-right">
                    <p className="text-xs text-mute">Còn phải thu</p>
                    <p className="font-semibold tabular-nums text-ink">{formatMoney(Math.max(due - got, 0))}</p>
                  </div>
                </li>
              );
            })}
          </ul>
        ) : (
          <EmptyState title="Chưa có đợt thu nào" />
        )}
      </section>

      {chart.length > 1 && (
        <Card title="Phải thu và đã thu theo kỳ">
          <BarChart data={chart} />
        </Card>
      )}
    </div>
  );
}
