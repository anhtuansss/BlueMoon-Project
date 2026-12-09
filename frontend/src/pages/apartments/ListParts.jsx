import { useState } from 'react'
import { Alert, Button, Card, EmptyState, Icon, inputClass, Modal } from '../../components/ui'
import { changeEndText, changeTypeLabels, dateText, useAsync, useDebounced } from './listUtils'

export function LoadingState() {
  return <p role="status" className="p-10 text-center text-sm text-mute">Đang tải dữ liệu...</p>
}

export function ErrorState({ message, onRetry }) {
  return <div role="alert" className="p-8 text-center"><div className="mx-auto mb-3 flex size-11 items-center justify-center rounded-full bg-bad-soft text-xl text-bad"><Icon name="alert" /></div><h3 className="font-bold">Không tải được dữ liệu</h3><p className="mt-1 mb-4 text-sm text-mute">{message}</p><Button size="sm" variant="secondary" onClick={onRetry}>Thử lại</Button></div>
}

/** Hộp thoại chứa biểu mẫu dùng với useSubmit. */
export function FormModal({ title, onClose, form, submitLabel = 'Lưu thông tin', children }) {
  return <Modal open title={title} onClose={onClose} footer={<><Button variant="secondary" onClick={onClose}>Hủy</Button><Button type="submit" form="modal-form" disabled={form.saving}>{form.saving ? 'Đang lưu...' : submitLabel}</Button></>}>
    <form id="modal-form" onSubmit={form.submit} noValidate className="space-y-4">
      {form.errors.form && <Alert tone="bad" title="Không thể lưu">{form.errors.form}</Alert>}
      {children}
    </form>
  </Modal>
}

/** Bảng phân trang với đủ ba trạng thái: đang tải, lỗi, rỗng. */
export function PagedTable({ title, list, columns, rowKey, onView, emptyText }) {
  const { data, loading, error, reload, page, setPage } = list
  return <Card title={title} action={data && <span className="text-sm text-mute">{data.totalElements} kết quả</span>}>
    {loading && <LoadingState />}
    {error && <ErrorState message={error} onRetry={reload} />}
    {data && data.items.length === 0 && <EmptyState title="Không có dữ liệu" text={emptyText} />}
    {data && data.items.length > 0 && <div className="overflow-x-auto"><table className="min-w-full text-left text-sm">
      <thead className="bg-canvas text-xs uppercase text-mute"><tr>{columns.map(column => <th className="px-4 py-3 font-semibold" key={column.label}>{column.label}</th>)}<th className="px-4 py-3">Thao tác</th></tr></thead>
      <tbody>{data.items.map(row => <tr key={row[rowKey]} className="border-t border-line hover:bg-canvas">{columns.map(column => <td className="whitespace-nowrap px-4 py-3" key={column.label}>{column.render(row)}</td>)}<td className="px-4 py-3"><Button size="sm" variant="ghost" onClick={() => onView(row)}>Xem</Button></td></tr>)}</tbody>
    </table></div>}
    {data && (data.totalPages > 1 || page > 0) && <div className="flex items-center justify-end gap-3 border-t border-line px-4 py-3 text-sm">
      <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>Trước</Button>
      <span className="text-mute">Trang {page + 1}/{Math.max(data.totalPages, 1)}</span>
      <Button size="sm" variant="secondary" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Sau</Button>
    </div>}
  </Card>
}

export function DetailRows({ rows }) {
  return <div className="space-y-4">{rows.map(([label, value]) => <div className="border-b border-line pb-3" key={label}><p className="text-xs font-semibold uppercase text-mute">{label}</p><div className="mt-1 text-sm font-medium">{value || '—'}</div></div>)}</div>
}

/** Thành viên hiện tại của hộ đang ở một căn hộ. `version` đổi thì tải lại. */
export function ApartmentMembers({ apartmentId, version = 0, fetchMembers, onRemove }) {
  const { data, loading, error, reload } = useAsync(() => fetchMembers(apartmentId, { size: 100 }), `${apartmentId}:${version}`)
  return <section>
    <h3 className="mb-2 font-bold">Cư dân hiện tại</h3>
    {loading && <LoadingState />}
    {error && <ErrorState message={error} onRetry={reload} />}
    {data && data.items.length === 0 && <p className="text-sm text-mute">Chưa có cư dân.</p>}
    {data && data.items.length > 0 && <ul className="divide-y divide-line rounded-ui border border-line">{data.items.map(person => <li key={person.personId} className="flex items-center justify-between gap-3 px-3 py-2 text-sm"><div><b className="block">{person.fullName}</b><span className="text-mute">{person.phone || 'Chưa có số điện thoại'}</span></div>{onRemove && <Button size="sm" variant="ghost" onClick={() => onRemove(person)}>Chuyển đi</Button>}</li>)}</ul>}
    {data && data.totalElements > data.items.length && <p className="mt-2 text-xs text-mute">Đang hiển thị {data.items.length}/{data.totalElements} người.</p>}
  </section>
}

/** Các hộ đã và đang ở một căn hộ, mới nhất trước. */
export function ApartmentHouseholds({ apartmentId, fetchPeriods }) {
  const { data, loading, error, reload } = useAsync(() => fetchPeriods(apartmentId), apartmentId)
  return <section>
    <h3 className="mb-2 font-bold">Lịch sử hộ gia đình</h3>
    {loading && <LoadingState />}
    {error && <ErrorState message={error} onRetry={reload} />}
    {data && data.length === 0 && <p className="text-sm text-mute">Chưa có hộ nào ở căn hộ này.</p>}
    {data && data.length > 0 && <ul className="divide-y divide-line rounded-ui border border-line">{data.map(period => <li key={`${period.householdId}:${period.startDate}`} className="flex justify-between gap-3 px-3 py-2 text-sm"><span>{period.householdName}</span><span className="text-mute">{dateText(period.startDate)} – {period.endDate ? dateText(period.endDate) : 'nay'}</span></li>)}</ul>}
  </section>
}

/** Biến động cư trú liên quan một cư dân hoặc căn hộ, mới nhất trước. */
export function ResidenceHistory({ filter, show, fetchChanges, version = 0 }) {
  const { data, loading, error, reload } = useAsync(() => fetchChanges({ ...filter, size: 100 }), `${JSON.stringify(filter)}:${version}`)
  return <section>
    <h3 className="mb-2 font-bold">Lịch sử biến động cư trú</h3>
    {loading && <LoadingState />}
    {error && <ErrorState message={error} onRetry={reload} />}
    {data && data.items.length === 0 && <p className="text-sm text-mute">Chưa có biến động nào.</p>}
    {data && data.items.length > 0 && <ul className="divide-y divide-line rounded-ui border border-line">{data.items.map(change => <li key={change.residenceChangeId} className="px-3 py-2 text-sm">
      <div className="flex justify-between gap-3"><b>{changeTypeLabels[change.changeType]}</b><span>{show === 'person' ? change.personName : change.apartmentNumber}</span></div>
      <p className="text-mute">{dateText(change.effectiveFrom)}{change.changeType.startsWith('TEMPORARY') && ` – ${changeEndText(change)}`}</p>
    </li>)}</ul>}
    {data && data.totalElements > data.items.length && <p className="mt-2 text-xs text-mute">Đang hiển thị {data.items.length}/{data.totalElements} bản ghi.</p>}
  </section>
}

/** Ô tìm kiếm và chọn một bản ghi từ máy chủ. */
export function SearchPicker({ label, placeholder, fetchPage, getId, getLabel, selected, onSelect }) {
  const [query, setQuery] = useState('')
  const keyword = useDebounced(query.trim())
  const { data, loading, error } = useAsync(selected ? null : () => fetchPage({ keyword, size: 10 }), `${keyword}:${Boolean(selected)}`)

  return <div className="text-sm">
    <p className="mb-1.5 font-semibold">{label}</p>
    {selected ? <div className="flex items-center justify-between gap-3 rounded-ui border border-line px-3 py-2"><span>{getLabel(selected)}</span><Button type="button" size="sm" variant="ghost" onClick={() => onSelect(null)}>Đổi</Button></div> : <>
      <input aria-label={label} value={query} onChange={event => setQuery(event.target.value)} className={inputClass} placeholder={placeholder} />
      <div className="mt-2 max-h-44 overflow-auto rounded-ui border border-line">
        {loading && <p className="px-3 py-2 text-mute">Đang tìm...</p>}
        {error && <p className="px-3 py-2 text-bad">{error}</p>}
        {data && data.items.length === 0 && <p className="px-3 py-2 text-mute">Không tìm thấy.</p>}
        {data?.items.map(item => <button type="button" key={getId(item)} onClick={() => onSelect(item)} className="block w-full px-3 py-2 text-left hover:bg-soft">{getLabel(item)}</button>)}
        {data && data.totalElements > data.items.length && <p className="px-3 py-2 text-xs text-mute">Gõ thêm để thu hẹp {data.totalElements} kết quả.</p>}
      </div>
    </>}
  </div>
}
