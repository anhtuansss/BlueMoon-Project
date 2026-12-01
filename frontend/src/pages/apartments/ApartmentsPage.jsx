import { useState } from 'react'
import { Alert, Badge, Button, Card, Drawer, Field, inputClass, Modal, PageHeader, Toast, useToast } from '../../components/ui'
import { apartmentService } from '../../services/apartmentService'
import { authService } from '../../services/authService'
import { ApartmentHouseholds, ApartmentMembers, DetailRows, PagedTable, ResidenceHistory } from './ListParts'
import { errorText, usePagedList } from './listUtils'

const statusText = apartment => (apartment.isActive ? 'Đang hoạt động' : 'Ngừng sử dụng')
const areaText = area => `${Number(area).toLocaleString('vi-VN')} m²`

export function ApartmentsPage() {
  const canEdit = authService.getUserRole() !== 'RESIDENT' // backend vẫn là nơi kiểm tra quyền
  const [status, setStatus] = useState('')
  const list = usePagedList(apartmentService.getApartments, { isActive: status })
  const [selected, setSelected] = useState(null)
  const [editing, setEditing] = useState(null) // null: đóng, {}: thêm mới, apartment: cập nhật
  const [confirming, setConfirming] = useState(false)
  const [saving, setSaving] = useState(false)
  const [actionError, setActionError] = useState('')
  const { message, show } = useToast()

  const closeConfirm = () => { setConfirming(false); setActionError('') }

  const deactivate = async () => {
    setSaving(true)
    setActionError('')
    try {
      await apartmentService.deactivateApartment(selected.apartmentId)
      closeConfirm()
      setSelected(null)
      list.reload()
      show('Đã ngừng sử dụng căn hộ.')
    } catch (error) {
      setActionError(errorText(error))
    } finally {
      setSaving(false)
    }
  }

  const activate = async () => {
    setSaving(true)
    try {
      setSelected(await apartmentService.activateApartment(selected.apartmentId))
      list.reload()
      show('Đã kích hoạt lại căn hộ.')
    } catch (error) {
      show(errorText(error))
    } finally {
      setSaving(false)
    }
  }

  const saved = apartment => {
    const isNew = !editing.apartmentId
    setEditing(null)
    if (!isNew) setSelected(apartment)
    list.reload()
    show(isNew ? 'Đã thêm căn hộ.' : 'Đã cập nhật căn hộ.')
  }

  return <div className="space-y-5">
    <PageHeader title="Quản lý căn hộ" description="Theo dõi thông tin, trạng thái sử dụng và cư dân tại từng căn hộ." actions={canEdit && <Button onClick={() => setEditing({})}>+ Thêm căn hộ</Button>} />
    <Card><div className="flex flex-col gap-3 p-4 sm:flex-row">
      <input aria-label="Tìm căn hộ" value={list.query} onChange={event => list.setQuery(event.target.value)} className={inputClass} placeholder="Tìm theo mã căn hộ..." />
      <select aria-label="Lọc theo trạng thái" value={status} onChange={event => setStatus(event.target.value)} className={`${inputClass} sm:w-52`}>
        <option value="">Tất cả trạng thái</option>
        <option value="true">Đang hoạt động</option>
        <option value="false">Ngừng sử dụng</option>
      </select>
    </div></Card>
    <PagedTable title="Danh sách căn hộ" list={list} rowKey="apartmentId" onView={setSelected}
      emptyText={list.query || status ? 'Thử thay đổi từ khóa tìm kiếm hoặc bộ lọc.' : 'Chưa có căn hộ nào.'}
      columns={[
        { label: 'Mã căn hộ', render: row => <b>{row.apartmentNumber}</b> },
        { label: 'Diện tích', render: row => areaText(row.area) },
        { label: 'Trạng thái', render: row => <Badge value={statusText(row)} /> },
      ]} />
    <Drawer open={!!selected} title="Thông tin căn hộ" onClose={() => setSelected(null)}>
      {selected && <div className="space-y-5">
        <DetailRows rows={[['Mã căn hộ', selected.apartmentNumber], ['Diện tích', areaText(selected.area)], ['Trạng thái', <Badge key="status" value={statusText(selected)} />]]} />
        <ApartmentMembers apartmentId={selected.apartmentId} fetchMembers={apartmentService.getApartmentResidents} />
        {canEdit && <div className="flex gap-2">
          <Button onClick={() => setEditing(selected)}>Chỉnh sửa</Button>
          {selected.isActive
            ? <Button variant="danger" onClick={() => setConfirming(true)}>Ngừng sử dụng</Button>
            : <Button variant="secondary" disabled={saving} onClick={activate}>Kích hoạt lại</Button>}
        </div>}
        {canEdit && <ApartmentHouseholds apartmentId={selected.apartmentId} fetchPeriods={apartmentService.getApartmentHouseholds} />}
        {canEdit && <ResidenceHistory filter={{ apartmentId: selected.apartmentId }} show="person" fetchChanges={apartmentService.getResidenceChanges} />}
      </div>}
    </Drawer>
    {editing && <ApartmentForm apartment={editing} onClose={() => setEditing(null)} onSaved={saved} />}
    <Modal open={confirming} title="Ngừng sử dụng căn hộ" onClose={closeConfirm} footer={<><Button variant="secondary" onClick={closeConfirm}>Hủy</Button><Button variant="danger" disabled={saving} onClick={deactivate}>{saving ? 'Đang xử lý...' : 'Xác nhận'}</Button></>}>
      <div className="space-y-3">
        {actionError && <Alert tone="bad" title="Không thể ngừng sử dụng">{actionError}</Alert>}
        <p className="text-sm text-mute">Căn hộ {selected?.apartmentNumber} sẽ không còn được tính vào các khoản thu mới. Dữ liệu lịch sử được giữ nguyên.</p>
      </div>
    </Modal>
    <Toast message={message} />
  </div>
}

function ApartmentForm({ apartment, onClose, onSaved }) {
  const [number, setNumber] = useState(apartment.apartmentNumber ?? '')
  const [area, setArea] = useState(apartment.area?.toString() ?? '')
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)

  const submit = async event => {
    event.preventDefault()
    const areaValue = area.trim().replace(',', '.')
    const next = {}
    if (!number.trim()) next.number = 'Vui lòng nhập mã căn hộ.'
    else if (number.trim().length > 20) next.number = 'Mã căn hộ tối đa 20 ký tự.'
    if (!/^\d{1,8}(\.\d{1,2})?$/.test(areaValue) || Number(areaValue) <= 0) next.area = 'Diện tích phải lớn hơn 0, tối đa 2 chữ số thập phân.'
    setErrors(next)
    if (Object.keys(next).length) return

    setSaving(true)
    try {
      const data = { apartmentNumber: number.trim(), area: Number(areaValue) }
      onSaved(apartment.apartmentId
        ? await apartmentService.updateApartment(apartment.apartmentId, data)
        : await apartmentService.createApartment(data))
    } catch (error) {
      setErrors({ form: errorText(error) })
      setSaving(false)
    }
  }

  return <Modal open title={apartment.apartmentId ? 'Cập nhật căn hộ' : 'Thêm căn hộ'} onClose={onClose} footer={<><Button variant="secondary" onClick={onClose}>Hủy</Button><Button type="submit" form="apartment-form" disabled={saving}>{saving ? 'Đang lưu...' : 'Lưu thông tin'}</Button></>}>
    <form id="apartment-form" onSubmit={submit} noValidate className="space-y-4">
      {errors.form && <Alert tone="bad" title="Không thể lưu">{errors.form}</Alert>}
      <Field label="Mã căn hộ" error={errors.number}><input value={number} onChange={event => setNumber(event.target.value)} className={inputClass} placeholder="Ví dụ: A-101" /></Field>
      <Field label="Diện tích (m²)" error={errors.area}><input value={area} onChange={event => setArea(event.target.value)} inputMode="decimal" className={inputClass} placeholder="Ví dụ: 70,5" /></Field>
    </form>
  </Modal>
}
