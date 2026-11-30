import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Alert, Badge, Button, Card, Drawer, EmptyState, Field, inputClass, PageHeader, Toast, useToast } from '../../components/ui'
import { apartmentService } from '../../services/apartmentService'
import { authService } from '../../services/authService'
import { DetailRows, ErrorState, FormModal, LoadingState, PagedTable, SearchPicker } from '../apartments/ListParts'
import { dateText, todayText, useAsync, usePagedList, useSubmit } from '../apartments/listUtils'

const typeLabels = {
  MOVE_IN: 'Chuyển đến',
  MOVE_OUT: 'Chuyển đi',
  TEMPORARY_RESIDENCE: 'Tạm trú',
  TEMPORARY_ABSENCE: 'Tạm vắng',
}
const isTemporary = change => change.changeType.startsWith('TEMPORARY')

function endText(change) {
  if (change.effectiveTo) return dateText(change.effectiveTo)
  return isTemporary(change) ? 'Chưa kết thúc' : '—'
}

export function ResidencyPage() {
  if (authService.getUserRole() !== 'RESIDENT') return <StaffResidency />
  return <div className="space-y-5">
    <PageHeader title="Biến động cư trú" description="Lịch sử chuyển đến, chuyển đi, tạm trú và tạm vắng." />
    <Card>
      <EmptyState title="Dành cho ban quản lý" text="Cần khai báo tạm trú hoặc tạm vắng, vui lòng liên hệ ban quản lý." />
      <p className="pb-6 text-center text-sm"><Link to="/residents" className="font-semibold text-soft-ink">Xem hồ sơ của tôi</Link></p>
    </Card>
  </div>
}

function StaffResidency() {
  const [changeType, setChangeType] = useState('')
  const list = usePagedList(apartmentService.getResidenceChanges, { changeType })
  const [selected, setSelected] = useState(null)
  const [creating, setCreating] = useState(false)
  const [ending, setEnding] = useState(false)
  const { message, show } = useToast()

  const created = () => {
    setCreating(false)
    list.reload()
    show('Đã ghi nhận biến động.')
  }
  const ended = change => {
    setEnding(false)
    setSelected(change)
    list.reload()
    show('Đã ghi nhận ngày kết thúc.')
  }

  return <div className="space-y-5">
    <PageHeader title="Quản lý biến động cư trú" description="Lịch sử chuyển đến, chuyển đi, tạm trú và tạm vắng." actions={<Button onClick={() => setCreating(true)}>+ Ghi nhận tạm trú / tạm vắng</Button>} />
    <Alert tone="info" title="Chuyển đến và chuyển đi được ghi tự động">Thêm thành viên hoặc cho chuyển đi tại trang “Hộ gia đình &amp; cư dân”.</Alert>
    <Card><div className="grid gap-3 p-4 sm:grid-cols-[1fr_220px]">
      <input aria-label="Tìm theo họ tên hoặc mã căn hộ" value={list.query} onChange={event => list.setQuery(event.target.value)} className={inputClass} placeholder="Tìm theo họ tên hoặc mã căn hộ..." />
      <select aria-label="Loại biến động" value={changeType} onChange={event => setChangeType(event.target.value)} className={inputClass}>
        <option value="">Tất cả loại</option>
        {Object.entries(typeLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select>
    </div></Card>
    <PagedTable title="Lịch sử biến động" list={list} rowKey="residenceChangeId" onView={setSelected}
      emptyText={list.query || changeType ? 'Thử thay đổi từ khóa hoặc bộ lọc.' : 'Chưa có biến động nào.'}
      columns={[
        { label: 'Loại biến động', render: row => <Badge value={typeLabels[row.changeType]} /> },
        { label: 'Cư dân', render: row => <b>{row.personName}</b> },
        { label: 'Căn hộ', render: row => row.apartmentNumber },
        { label: 'Ngày hiệu lực', render: row => dateText(row.effectiveFrom) },
        { label: 'Ngày kết thúc', render: endText },
      ]} />
    <Drawer open={!!selected} title="Chi tiết biến động" onClose={() => setSelected(null)}>
      {selected && <div className="space-y-5">
        <DetailRows rows={[
          ['Loại biến động', typeLabels[selected.changeType]], ['Cư dân', selected.personName], ['Căn hộ', selected.apartmentNumber],
          ['Ngày hiệu lực', dateText(selected.effectiveFrom)], ['Ngày kết thúc', endText(selected)], ['Ghi chú', selected.notes],
          ['Thời điểm ghi nhận', new Date(selected.recordedAt).toLocaleString('vi-VN')],
        ]} />
        {isTemporary(selected) && !selected.effectiveTo && <Button onClick={() => setEnding(true)}>Ghi nhận ngày kết thúc</Button>}
      </div>}
    </Drawer>
    {creating && <ChangeForm onClose={() => setCreating(false)} onSaved={created} />}
    {ending && <EndForm change={selected} onClose={() => setEnding(false)} onSaved={ended} />}
    <Toast message={message} />
  </div>
}

function ChangeForm({ onClose, onSaved }) {
  const [changeType, setChangeType] = useState('TEMPORARY_RESIDENCE')
  const [apartment, setApartment] = useState(null)
  const [person, setPerson] = useState(null)
  const [effectiveFrom, setEffectiveFrom] = useState(todayText())
  const [effectiveTo, setEffectiveTo] = useState('')
  const [notes, setNotes] = useState('')
  const absence = changeType === 'TEMPORARY_ABSENCE'

  const form = useSubmit(() => {
    const errors = {}
    if (!apartment) errors.apartment = 'Vui lòng chọn căn hộ.'
    if (!person) errors.person = 'Vui lòng chọn cư dân.'
    if (!effectiveFrom) errors.effectiveFrom = 'Vui lòng chọn ngày bắt đầu.'
    else if (effectiveFrom > todayText()) errors.effectiveFrom = 'Ngày bắt đầu không được ở tương lai.'
    if (effectiveTo && effectiveTo < effectiveFrom) errors.effectiveTo = 'Ngày kết thúc không được trước ngày bắt đầu.'
    if (notes.length > 1000) errors.notes = 'Ghi chú tối đa 1000 ký tự.'
    return errors
  }, () => apartmentService.createResidenceChange({
    changeType, personId: person.personId, apartmentId: apartment.apartmentId,
    effectiveFrom, effectiveTo: effectiveTo || null, notes: notes.trim(),
  }), onSaved)

  // Đổi loại hoặc căn hộ thì người đã chọn có thể không còn hợp lệ
  const changeKind = value => { setChangeType(value); setPerson(null) }
  const changeApartment = value => { setApartment(value); if (absence) setPerson(null) }
  const error = key => form.errors[key] && <p className="mt-1 text-xs font-semibold text-bad">{form.errors[key]}</p>

  return <FormModal title="Ghi nhận tạm trú / tạm vắng" onClose={onClose} form={form}>
    <Field label="Loại">
      <select value={changeType} onChange={event => changeKind(event.target.value)} className={inputClass}>
        <option value="TEMPORARY_RESIDENCE">Tạm trú</option>
        <option value="TEMPORARY_ABSENCE">Tạm vắng</option>
      </select>
    </Field>
    <div>
      <SearchPicker label="Căn hộ" placeholder="Tìm mã căn hộ đang hoạt động..." selected={apartment} onSelect={changeApartment}
        fetchPage={params => apartmentService.getApartments({ ...params, isActive: true })}
        getId={item => item.apartmentId} getLabel={item => item.apartmentNumber} />
      {error('apartment')}
    </div>
    <div>
      {absence
        ? apartment
          ? <MemberSelect key={apartment.apartmentId} apartmentId={apartment.apartmentId} selected={person} onSelect={setPerson} />
          : <p className="text-sm text-mute">Chọn căn hộ để xem cư dân đang ở.</p>
        : <SearchPicker label="Cư dân" placeholder="Tìm theo tên, số điện thoại, CCCD..." selected={person} onSelect={setPerson}
          fetchPage={apartmentService.getResidents} getId={item => item.personId}
          getLabel={item => [item.fullName, item.identityNumber || item.phone].filter(Boolean).join(' · ')} />}
      {error('person')}
    </div>
    <Field label="Ngày bắt đầu" error={form.errors.effectiveFrom}><input type="date" max={todayText()} value={effectiveFrom} onChange={event => setEffectiveFrom(event.target.value)} className={inputClass} /></Field>
    <Field label="Ngày kết thúc (không bắt buộc)" error={form.errors.effectiveTo}><input type="date" min={effectiveFrom} value={effectiveTo} onChange={event => setEffectiveTo(event.target.value)} className={inputClass} /></Field>
    <Field label="Ghi chú" error={form.errors.notes}><input value={notes} onChange={event => setNotes(event.target.value)} className={inputClass} placeholder="Không bắt buộc" /></Field>
  </FormModal>
}

/** Chọn người đang cư trú tại căn hộ (tạm vắng chỉ áp dụng cho họ). */
function MemberSelect({ apartmentId, selected, onSelect }) {
  const { data, loading, error, reload } = useAsync(() => apartmentService.getApartmentResidents(apartmentId, { size: 100 }), apartmentId)
  if (loading) return <LoadingState />
  if (error) return <ErrorState message={error} onRetry={reload} />
  if (!data?.items.length) return <p className="text-sm text-mute">Căn hộ chưa có cư dân.</p>
  return <Field label="Cư dân">
    <select value={selected?.personId ?? ''} onChange={event => onSelect(data.items.find(item => item.personId === event.target.value) ?? null)} className={inputClass}>
      <option value="">Chọn cư dân</option>
      {data.items.map(item => <option key={item.personId} value={item.personId}>{item.fullName}</option>)}
    </select>
  </Field>
}

function EndForm({ change, onClose, onSaved }) {
  const [effectiveTo, setEffectiveTo] = useState(todayText())
  const form = useSubmit(() => {
    if (!effectiveTo) return { effectiveTo: 'Vui lòng chọn ngày kết thúc.' }
    if (effectiveTo < change.effectiveFrom) return { effectiveTo: 'Ngày kết thúc không được trước ngày bắt đầu.' }
    if (effectiveTo > todayText()) return { effectiveTo: 'Ngày kết thúc không được ở tương lai.' }
    return {}
  }, () => apartmentService.endResidenceChange(change.residenceChangeId, { effectiveTo }), onSaved)

  return <FormModal title={`Kết thúc ${typeLabels[change.changeType].toLowerCase()} của ${change.personName}`} onClose={onClose} form={form}>
    <Alert tone="warn" title="Chỉ ghi được một lần">Ngày kết thúc đã lưu sẽ không sửa được.</Alert>
    <Field label="Ngày kết thúc" error={form.errors.effectiveTo}><input type="date" min={change.effectiveFrom} max={todayText()} value={effectiveTo} onChange={event => setEffectiveTo(event.target.value)} className={inputClass} /></Field>
  </FormModal>
}

export default ResidencyPage
