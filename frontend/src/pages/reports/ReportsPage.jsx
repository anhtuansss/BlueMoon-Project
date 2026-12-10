import { useEffect, useState } from 'react';
import { Alert, Button, Card, EmptyState, inputClass, Kpi, PageHeader } from '../../components/ui';
import { BarChart } from '../../components/ui/BarChart';
import { DataTable } from '../../components/ui/DataTable';
import { errorText } from '../apartments/listUtils';
import { authService } from '../../services/authService';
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
  const [exporting, setExporting] = useState('');
  const [exportError, setExportError] = useState('');
  const canExport = ['BQT', 'NV'].includes(authService.getUserRole());

  const exportFile = async (format) => {
    setExporting(format);
    setExportError('');
    try {
      const blob = await reportService.exportFeeReport(format, filters);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      // Cùng tên với Content-Disposition của backend (header này không được CORS cho đọc).
      link.download = `bao-cao-thu-phi-${new Date().toLocaleDateString('sv-SE').replaceAll('-', '')}.${format}`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setExportError(errorText(err));
    } finally {
      setExporting('');
    }
  };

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
        if (active) setResult({ key, data: null, error: errorText(err) });
      });
    return () => {
      active = false;
    };
  }, [key]);

  useEffect(() => {
    const fail = (err) => setSideError(errorText(err));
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
      <PageHeader
        title="Thống kê thu phí"
        description="Tổng hợp tình hình phải thu, đã thu và còn phải thu theo kỳ."
        actions={
          canExport && (
            <>
              <Button variant="secondary" disabled={Boolean(exporting)} onClick={() => exportFile('xlsx')}>
                {exporting === 'xlsx' ? 'Đang xuất...' : 'Xuất Excel'}
              </Button>
              <Button variant="secondary" disabled={Boolean(exporting)} onClick={() => exportFile('pdf')}>
                {exporting === 'pdf' ? 'Đang xuất...' : 'Xuất PDF'}
              </Button>
            </>
          )
        }
      />
      {exportError && <Alert tone="bad" title="Không xuất được báo cáo">{exportError}</Alert>}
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
          <div className="bm-stagger grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Kpi label="Tổng phải thu" number={Number(data.totalDue)} format={formatMoney} caption={`${data.byCampaign.length} đợt thu`} icon="receipt" />
            <Kpi label="Tổng đã thu hợp lệ" number={Number(data.totalCollected)} format={formatMoney} caption={`${data.paidCount} khoản đã nộp`} icon="wallet" />
            <Kpi
              label="Còn phải thu"
              number={Number(data.outstanding)}
              format={formatMoney}
              caption={`${data.unpaidCount} chờ nộp, ${data.overdueCount} quá hạn`}
              icon="calendar"
            />
            <Kpi label="Tỷ lệ thu phí" number={Number(data.collectionRate ?? 0)} format={formatPercent} caption="Đã thu / phải thu" icon="chart" />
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
  const cols = columns.map((label, i) => ({
    id: label,
    label,
    primary: i === 0,
    nowrap: true,
    align: moneyColumns.includes(label) ? 'right' : 'left',
    className: moneyColumns.includes(label) ? 'tabular-nums' : i === 0 ? 'font-semibold' : '',
    render: (row) => row[i],
  }));
  return (
    <Card title={title}>
      {rows.length ? (
        <DataTable label={title} columns={cols} rows={rows} rowKey={(row) => row.map((cell) => (typeof cell === 'object' ? '' : cell)).join('|')} />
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
        <i className="bm-grow block h-full bg-primary" style={{ width: `${Math.min(value, 100)}%` }} />
      </span>
      <span className="tabular-nums">{formatPercent(value)}</span>
    </span>
  );
}
