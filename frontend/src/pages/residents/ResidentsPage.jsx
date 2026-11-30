import { useState } from 'react'
import { Alert, Badge, Button, Card, Drawer, Field, inputClass, Modal, PageHeader, Toast, useToast } from '../../components/ui'
import { apartmentService } from '../../services/apartmentService'
import { ApartmentMembers, DetailRows, PagedTable, SearchPicker } from '../apartments/ListParts'
import { errorText, todayText, usePagedList } from '../apartments/listUtils'

const phonePattern = /^\+?\d{8,14}$/
const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const householdStatus = household => (household.isActive ? 'Đang hoạt động' : 'Ngừng')

export function ResidentsPage() {
  const [tab, setTab] = useState('households')
  const tabClass = name => `rounded-ui px-4 py-2 text-sm font-semibold ${tab === name ? 'bg-soft text-soft-ink' : 'text-mute'}`
  return <div className="space-y-4">
    <div className="flex w-fit gap-1 rounded-ui border border-line bg-surface p-1">
      <button onClick={() => setTab('households')} className={tabClass('households')}>Hộ gia đình</button>
      <button onClick={() => setTab('residents')} className={tabClass('residents')}>Cư dân</button>
    </div>
    {tab === 'households' ? <Households /> : <Residents />}
  </div>
}

function SearchBar({ list, placeholder }) {
  return <Card><div className="p-4"><input aria-label={placeholder} value={list.query} onChange={event => list.setQuery(event.target.value)} className={inputClass} placeholder={placeholder} /></div></Card>
}

function Households() {
  const list = usePagedList(apartmentService.getHouseholds)
  const [selected, setSelected] = useState(null)
  const [creating, setCreating] = useState(false)
  const [adding, setAdding] = useState(false)
  const [version, setVersion] = useState(0)
  const { message, show } = useToast()

  const created = () => {
    setCreating(false)
    list.reload()
    show('Đã tạo hộ gia đình.')
  }
  const memberAdded = household => {
    setAdding(false)
    setSelected(household)
    setVersion(current => current + 1)
    list.reload()
    show('Đã thêm thành viên.')
  }

  return <div className="space-y-5">
    <PageHeader title="Hộ gia đình" description="Quản lý hộ gia đình, thành viên và căn hộ đang ở." actions={<Button onClick={() => setCreating(true)}>+ Thêm hộ gia đình</Button>} />
    <SearchBar list={list} placeholder="Tìm theo tên hộ hoặc số điện thoại..." />
    <PagedTable title="Danh sách hộ gia đình" list={list} rowKey="householdId" onView={setSelected}
      emptyText={list.query ? 'Thử thay đổi từ khóa tìm kiếm.' : 'Chưa có hộ gia đình nào.'}
      columns={[
        { label: 'Tên hộ', render: row => <b>{row.householdName}</b> },
        { label: 'Căn hộ', render: row => row.apartmentNumber || '—' },
        { label: 'Số điện thoại', render: row => row.contactPhone || '—' },
        { label: 'Thành viên', render: row => row.memberCount },
        { label: 'Trạng thái', render: row => <Badge value={householdStatus(row)} /> },
      ]} />
    <Drawer open={!!selected} title="Thông tin hộ gia đình" onClose={() => setSelected(null)}>
      {selected && <div className="space-y-5">
        <DetailRows rows={[['Tên hộ', selected.householdName], ['Căn hộ', selected.apartmentNumber], ['Số điện thoại liên hệ', selected.contactPhone], ['Số thành viên', String(selected.memberCount)]]} />
        {selected.apartmentId
          ? <ApartmentMembers apartmentId={selected.apartmentId} version={version} fetchMembers={apartmentService.getApartmentResidents} />
          : <p className="text-sm text-mute">Hộ hiện không ở căn hộ nào.</p>}
        {selected.isActive && <Button onClick={() => setAdding(true)}>+ Thêm thành viên</Button>}
      </div>}
    </Drawer>
    {creating && <HouseholdForm onClose={() => setCreating(false)} onSaved={created} />}
    {adding && <MemberForm household={selected} onClose={() => setAdding(false)} onSaved={memberAdded} />}
    <Toast message={message} />
  </div>
}

/** Gửi biểu mẫu: kiểm tra dữ liệu, gọi API, hiển thị lỗi. */
function useSubmit(validate, send, onSaved) {
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)
  const submit = async event => {
    event.preventDefault()
    const next = validate()
    setErrors(next)
    if (Object.keys(next).length) return
    setSaving(true)
    try {
      onSaved(await send())
    } catch (error) {
      setErrors({ form: errorText(error) })
      setSaving(false)
    }
  }
  return { errors, saving, submit }
}

function FormModal({ title, onClose, form, children }) {
  return <Modal open title={title} onClose={onClose} footer={<><Button variant="secondary" onClick={onClose}>Hủy</Button><Button type="submit" form="residents-form" disabled={form.saving}>{form.saving ? 'Đang lưu...' : 'Lưu thông tin'}</Button></>}>
    <form id="residents-form" onSubmit={form.submit} noValidate className="space-y-4">
      {form.errors.form && <Alert tone="bad" title="Không thể lưu">{form.errors.form}</Alert>}
      {children}
    </form>
  </Modal>
}

function HouseholdForm({ onClose, onSaved }) {
  const [name, setName] = useState('')
  const [phone, setPhone] = useState('')
  const [apartment, setApartment] = useState(null)
  const [startDate, setStartDate] = useState(todayText())
  const form = useSubmit(() => {
    const errors = {}
    if (!name.trim()) errors.name = 'Vui lòng nhập tên hộ.'
    else if (name.trim().length > 100) errors.name = 'Tên hộ tối đa 100 ký tự.'
    if (phone.trim() && !phonePattern.test(phone.trim())) errors.phone = 'Số điện thoại gồm 8–14 chữ số.'
    if (!apartment) errors.apartment = 'Vui lòng chọn căn hộ.'
    if (startDate > todayText()) errors.startDate = 'Ngày bắt đầu không được ở tương lai.'
    return errors
  }, () => apartmentService.createHousehold({
    householdName: name.trim(), contactPhone: phone.trim(), apartmentId: apartment.apartmentId, startDate: startDate || null,
  }), onSaved)

  return <FormModal title="Thêm hộ gia đình" onClose={onClose} form={form}>
    <Field label="Tên hộ" error={form.errors.name}><input value={name} onChange={event => setName(event.target.value)} className={inputClass} placeholder="Ví dụ: Hộ Nguyễn Văn Minh" /></Field>
    <Field label="Số điện thoại liên hệ" error={form.errors.phone}><input value={phone} onChange={event => setPhone(event.target.value)} inputMode="tel" className={inputClass} placeholder="Không bắt buộc" /></Field>
    <div>
      <SearchPicker label="Căn hộ" placeholder="Tìm mã căn hộ đang hoạt động..." selected={apartment} onSelect={setApartment}
        fetchPage={params => apartmentService.getApartments({ ...params, isActive: true })}
        getId={item => item.apartmentId} getLabel={item => item.apartmentNumber} />
      {form.errors.apartment && <p className="mt-1 text-xs font-semibold text-bad">{form.errors.apartment}</p>}
    </div>
    <Field label="Ngày bắt đầu ở" error={form.errors.startDate}><input type="date" max={todayText()} value={startDate} onChange={event => setStartDate(event.target.value)} className={inputClass} /></Field>
  </FormModal>
}

function MemberForm({ household, onClose, onSaved }) {
  const [person, setPerson] = useState(null)
  const [startDate, setStartDate] = useState(todayText())
  const form = useSubmit(() => {
    const errors = {}
    if (!person) errors.person = 'Vui lòng chọn cư dân.'
    if (startDate > todayText()) errors.startDate = 'Ngày bắt đầu không được ở tương lai.'
    return errors
  }, () => apartmentService.addHouseholdMember(household.householdId, { personId: person.personId, startDate: startDate || null }), onSaved)

  return <FormModal title={`Thêm thành viên vào ${household.householdName}`} onClose={onClose} form={form}>
    <div>
      <SearchPicker label="Cư dân" placeholder="Tìm theo tên, số điện thoại, CCCD..." selected={person} onSelect={setPerson}
        fetchPage={apartmentService.getResidents} getId={item => item.personId}
        getLabel={item => [item.fullName, item.identityNumber || item.phone].filter(Boolean).join(' · ')} />
      {form.errors.person && <p className="mt-1 text-xs font-semibold text-bad">{form.errors.person}</p>}
      <p className="mt-1 text-xs text-mute">Chưa có hồ sơ? Tạo ở thẻ “Cư dân” trước.</p>
    </div>
    <Field label="Ngày bắt đầu ở" error={form.errors.startDate}><input type="date" max={todayText()} value={startDate} onChange={event => setStartDate(event.target.value)} className={inputClass} /></Field>
  </FormModal>
}

function Residents() {
  const list = usePagedList(apartmentService.getResidents)
  const [selected, setSelected] = useState(null)
  const [editing, setEditing] = useState(null) // null: đóng, {}: thêm mới, person: cập nhật
  const { message, show } = useToast()

  const saved = person => {
    const isNew = !editing.personId
    setEditing(null)
    if (!isNew) setSelected(person)
    list.reload()
    show(isNew ? 'Đã thêm cư dân.' : 'Đã cập nhật hồ sơ cư dân.')
  }

  return <div className="space-y-5">
    <PageHeader title="Cư dân" description="Tra cứu và cập nhật hồ sơ cư dân." actions={<Button onClick={() => setEditing({})}>+ Thêm cư dân</Button>} />
    <SearchBar list={list} placeholder="Tìm theo họ tên, số điện thoại hoặc CCCD..." />
    <PagedTable title="Danh sách cư dân" list={list} rowKey="personId" onView={setSelected}
      emptyText={list.query ? 'Thử thay đổi từ khóa tìm kiếm.' : 'Chưa có hồ sơ cư dân nào.'}
      columns={[
        { label: 'Họ và tên', render: row => <b>{row.fullName}</b> },
        { label: 'Số điện thoại', render: row => row.phone || '—' },
        { label: 'Email', render: row => row.email || '—' },
        { label: 'CMND/CCCD', render: row => row.identityNumber || '—' },
      ]} />
    <Drawer open={!!selected} title="Hồ sơ cư dân" onClose={() => setSelected(null)}>
      {selected && <div className="space-y-5">
        <DetailRows rows={[['Họ và tên', selected.fullName], ['Số điện thoại', selected.phone], ['Email', selected.email], ['CMND/CCCD', selected.identityNumber]]} />
        <Button onClick={() => setEditing(selected)}>Chỉnh sửa hồ sơ</Button>
      </div>}
    </Drawer>
    {editing && <ResidentForm person={editing} onClose={() => setEditing(null)} onSaved={saved} />}
    <Toast message={message} />
  </div>
}

function ResidentForm({ person, onClose, onSaved }) {
  const [values, setValues] = useState({
    fullName: person.fullName ?? '', phone: person.phone ?? '', email: person.email ?? '', identityNumber: person.identityNumber ?? '',
  })
  const trimmed = () => Object.fromEntries(Object.entries(values).map(([key, value]) => [key, value.trim()]))
  const form = useSubmit(() => {
    const { fullName, phone, email, identityNumber } = trimmed()
    const errors = {}
    if (!fullName) errors.fullName = 'Vui lòng nhập họ và tên.'
    else if (fullName.length > 100) errors.fullName = 'Họ và tên tối đa 100 ký tự.'
    if (phone && !phonePattern.test(phone)) errors.phone = 'Số điện thoại gồm 8–14 chữ số.'
    if (email && !emailPattern.test(email)) errors.email = 'Email không hợp lệ.'
    if (identityNumber.length > 20) errors.identityNumber = 'CMND/CCCD tối đa 20 ký tự.'
    return errors
  }, () => (person.personId
    ? apartmentService.updateResident(person.personId, trimmed())
    : apartmentService.createResident(trimmed())), onSaved)

  const field = (key, label, props) => <Field label={label} error={form.errors[key]}>
    <input value={values[key]} onChange={event => setValues(current => ({ ...current, [key]: event.target.value }))} className={inputClass} {...props} />
  </Field>

  return <FormModal title={person.personId ? 'Cập nhật hồ sơ cư dân' : 'Thêm cư dân'} onClose={onClose} form={form}>
    {field('fullName', 'Họ và tên')}
    {field('phone', 'Số điện thoại', { inputMode: 'tel' })}
    {field('email', 'Email', { type: 'email' })}
    {field('identityNumber', 'CMND/CCCD')}
  </FormModal>
}
