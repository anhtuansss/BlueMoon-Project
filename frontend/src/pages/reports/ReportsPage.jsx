import { useEffect, useState } from 'react';
import { Alert, Card, EmptyState, inputClass, Kpi, PageHeader } from '../../components/ui';
import { BarChart } from '../../components/ui/BarChart';
import { feeService } from '../../services/feeService';
import { reportService } from '../../services/reportService';
import { campaignStatusLabels, formatMoney, formatPercent, formatPeriod, toChartData } from './reportFormat';

const noFilters = { feePeriod: '', feeTypeId: '', campaignStatus: '' };

export function ReportsPage() {
  const [filters, setFilters] = useState(noFilters);
  // Kết quả gắn với bộ lọc đã gọi, để biết khi nào đang tải lại.
  const [result, setResult] = useState({ key: '', data: null, error: '' });
  const [periods, setPeriods] = useState([]);
  const [feeTypes, setFeeTypes] = useState([]);
  const [donations, setDonations] = useState(null);
  const [sideError, setSideError] = useState('');

  const key = JSON.stringify(filters);
  const loading = result.key !== key;
  const { data, error } = result;

  useEffect(() => {
    let active = true;
    const query = JSON.parse(key);
    reportService
      .getMandatoryFeeSummary(query)
      .then((summary) => {
        if (!active) return;
        setResult({ key, data: summary, error: '' });
        // Danh sách kỳ lấy từ lần tải không lọc.
        if (!Object.values(query).some(Boolean)) setPeriods(summary.byPeriod.map((p) => p.feePeriod).reverse());
      })
      .catch((err) => {
        if (active) setResult({ key, data: null, error: err.message || 'Không thể tải thống kê.' });
      });
    return () => {
      active = false;
    };
  }, [key]);

  useEffect(() => {
    const fail = (err) => setSideError(err.message || 'Không thể tải đủ dữ liệu.');
    feeService.getFeeTypes(true).then(setFeeTypes).catch(fail);
    reportService.getDonationSummary().then(setDonations).catch(fail);
  }, []);

  const select = (name, allLabel, options) => (
    <select
      aria-label={allLabel}
      className={inputClass}
      value={filters[name]}
      onChange={(e) => setFilters({ ...filters, [name]: e.target.value })}
    >
      <option value="">{allLabel}</option>
      {options.map(([value, label]) => (
        <option key={value} value={value}>{label}</option>
      ))}
    </select>
  );

  const chart = toChartData(data?.byPeriod);

  return (
    <div className="space-y-5">
      <PageHeader title="Thống kê thu phí" description="Tổng hợp tình hình phải thu, đã thu và còn phải thu theo kỳ." />
      <Card>
        <div className="grid gap-3 p-4 sm:grid-cols-3">
          {select('feePeriod', 'Tất cả kỳ thu', periods.map((p) => [p, formatPeriod(p)]))}
          {select('feeTypeId', 'Tất cả loại phí', feeTypes.map((t) => [t.id, t.name]))}
          {select('campaignStatus', 'Tất cả trạng thái', Object.entries(campaignStatusLabels))}
        </div>
      </Card>

      {sideError && <Alert tone="bad" title="Không tải được dữ liệu">{sideError}</Alert>}
      {loading && <p className="text-sm text-mute">Đang tải số liệu...</p>}
      {!loading && error && <Alert tone="bad" title="Không tải được thống kê">{error}</Alert>}

      {!loading && data && (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Kpi label="Tổng phải thu" value={formatMoney(data.totalDue)} caption={`${data.byCampaign.length} đợt thu`} icon="receipt" />
            <Kpi label="Tổng đã thu hợp lệ" value={formatMoney(data.totalCollected)} caption={`${data.paidCount} khoản đã nộp`} icon="wallet" />
            <Kpi
              label="Còn phải thu"
              value={formatMoney(data.outstanding)}
              caption={`${data.unpaidCount} chờ nộp, ${data.overdueCount} quá hạn`}
              icon="calendar"
            />
            <Kpi label="Tỷ lệ thu phí" value={formatPercent(data.collectionRate)} caption="Đã thu / phải thu" icon="chart" />
          </div>

          <Card title="Phải thu và đã thu theo kỳ">
            {chart.length ? <BarChart data={chart} /> : <EmptyState title="Không có số liệu phù hợp" />}
          </Card>

          <ReportTable
            title="Chi tiết theo đợt thu"
            columns={['Khoản thu', 'Kỳ', 'Phải thu', 'Đã thu', 'Còn lại', 'Tỷ lệ']}
            rows={data.byCampaign.map((c) => [
              c.campaignName,
              formatPeriod(c.feePeriod),
              formatMoney(c.totalDue),
              formatMoney(c.totalCollected),
              formatMoney(c.outstanding),
              <Progress key={c.campaignId} percent={c.collectionRate} />,
            ])}
          />
          <ReportTable
            title="Công nợ theo căn hộ"
            columns={['Căn hộ', 'Đã nộp / chờ / quá hạn', 'Phải thu', 'Đã thu', 'Còn lại']}
            rows={data.byApartment.map((a) => [
              a.apartmentNumber,
              `${a.paidCount} / ${a.unpaidCount} / ${a.overdueCount}`,
              formatMoney(a.totalDue),
              formatMoney(a.totalCollected),
              formatMoney(a.outstanding),
            ])}
          />
        </>
      )}

      {donations && (
        <ReportTable
          title="Đóng góp tự nguyện (không theo bộ lọc)"
          columns={['Đợt đóng góp', 'Số căn hộ', 'Mục tiêu', 'Đã nhận', 'Tiến độ']}
          rows={donations.campaigns.map((d) => [
            d.campaignName,
            d.donationParticipantCount,
            d.targetAmount ? formatMoney(d.targetAmount) : '—',
            formatMoney(d.donationTotalReceived),
            d.targetAmount ? <Progress key={d.donationCampaignId} percent={d.progressPercent} /> : '—',
          ])}
        />
      )}
    </div>
  );
}

const moneyColumns = ['Phải thu', 'Đã thu', 'Còn lại', 'Mục tiêu', 'Đã nhận'];

function ReportTable({ title, columns, rows }) {
  const align = (i) => (moneyColumns.includes(columns[i]) ? 'text-right tabular-nums' : 'text-left');
  return (
    <Card title={title}>
      {rows.length ? (
        <div className="overflow-x-auto">
          <table className="min-w-full text-sm">
            <thead className="bg-canvas text-xs uppercase text-mute">
              <tr>
                {columns.map((c, i) => (
                  <th key={c} className={`px-4 py-3 ${align(i)}`}>{c}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.map((row, r) => (
                <tr key={r} className="border-t border-line">
                  {row.map((cell, i) => (
                    <td key={columns[i]} className={`px-4 py-3 ${align(i)} ${i === 0 ? 'font-semibold' : ''}`}>{cell}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <EmptyState title="Không có số liệu phù hợp" />
      )}
    </Card>
  );
}

function Progress({ percent }) {
  const value = Number(percent ?? 0);
  return (
    <span className="flex items-center gap-2">
      <span className="inline-block h-2 w-20 overflow-hidden rounded bg-slate-200">
        <i className="block h-full bg-primary" style={{ width: `${Math.min(value, 100)}%` }} />
      </span>
      <span className="tabular-nums">{formatPercent(value)}</span>
    </span>
  );
}
