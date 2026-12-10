import { useState } from 'react'
import { Button, Card, EmptyState, Field, inputClass, PageHeader, Toast, useToast } from '../../components/ui'
import { apartmentService } from '../../services/apartmentService'
import { ApartmentMembers, DetailRows, ErrorState, FormModal, LoadingState } from '../apartments/ListParts'
import { useAsync, useSubmit } from '../apartments/listUtils'

const phonePattern = /^\+?\d{8,14}$/
const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** Màn hình của cư dân: hồ sơ cá nhân, hộ gia đình và căn hộ đang ở. */
export function MyResidence() {
  const { data, loading, error, reload } = useAsync(() => apartmentService.getMyResidence(), 'me')
  const [editing, setEditing] = useState(false)
  const { message, show } = useToast()

  const saved = () => {
    setEditing(false)
    reload()
    show('Đã cập nhật thông tin liên hệ.')
  }
  const { resident, household, apartment } = data ?? {}

  return <div className="space-y-5">
    <PageHeader title="Hồ sơ của tôi" description="Thông tin cá nhân, hộ gia đình và căn hộ bạn đang ở." />
    {loading && <Card><LoadingState /></Card>}
    {error && <Card><ErrorState message={error} onRetry={reload} /></Card>}
    {data && !resident && <Card><EmptyState title="Chưa có hồ sơ cư dân" text="Vui lòng liên hệ ban quản lý để liên kết hồ sơ với tài khoản." /></Card>}
    {resident && <div className="grid items-start gap-5 lg:grid-cols-2">
      <Card title="Thông tin cá nhân" action={<Button size="sm" onClick={() => setEditing(true)}>Sửa liên hệ</Button>}>
        <div className="space-y-4 p-4">
          <DetailRows rows={[['Họ và tên', resident.fullName], ['Số điện thoại', resident.phone], ['Email', resident.email], ['CMND/CCCD', resident.identityNumber]]} />
          <p className="text-xs text-mute">Cần sửa họ tên hoặc CMND/CCCD, vui lòng liên hệ ban quản lý.</p>
        </div>
      </Card>
      <Card title="Nơi ở hiện tại">
        {!household && !apartment
          ? <EmptyState title="Chưa gắn với căn hộ nào" text="Bạn hiện không thuộc hộ gia đình nào." />
          : <div className="space-y-5 p-4">
            <DetailRows rows={[
              ['Hộ gia đình', household?.householdName],
              ['Căn hộ', apartment?.apartmentNumber],
              ['Diện tích', apartment && `${Number(apartment.area).toLocaleString('vi-VN')} m²`],
            ]} />
            {apartment && <ApartmentMembers apartmentId={apartment.apartmentId} fetchMembers={apartmentService.getApartmentResidents} />}
          </div>}
      </Card>
    </div>}
    {editing && resident && <ContactForm resident={resident} onClose={() => setEditing(false)} onSaved={saved} />}
    <Toast message={message} />
  </div>
}

/** Cư dân chỉ được đổi số điện thoại và email. */
function ContactForm({ resident, onClose, onSaved }) {
  const [phone, setPhone] = useState(resident.phone ?? '')
  const [email, setEmail] = useState(resident.email ?? '')
  const [currentPassword, setCurrentPassword] = useState('')
  const emailChanged = email.trim() !== (resident.email ?? '')
  const form = useSubmit(() => {
    const errors = {}
    if (phone.trim() && !phonePattern.test(phone.trim())) errors.phone = 'Số điện thoại gồm 8–14 chữ số.'
    if (email.trim() && !emailPattern.test(email.trim())) errors.email = 'Email không hợp lệ.'
    if (emailChanged && !currentPassword) errors.currentPassword = 'Nhập mật khẩu hiện tại để đổi email.'
    return errors
  }, () => apartmentService.updateResident(resident.personId, { phone: phone.trim(), email: email.trim(), ...(emailChanged ? { currentPassword } : {}) }), onSaved)

  return <FormModal title="Sửa thông tin liên hệ" onClose={onClose} form={form}>
    <Field label="Số điện thoại" error={form.errors.phone}><input value={phone} onChange={event => setPhone(event.target.value)} inputMode="tel" className={inputClass} /></Field>
    <Field label="Email" error={form.errors.email}><input type="email" value={email} onChange={event => setEmail(event.target.value)} className={inputClass} /></Field>
    {emailChanged && <Field label="Mật khẩu hiện tại (để xác nhận đổi email)" error={form.errors.currentPassword}><input type="password" autoComplete="current-password" value={currentPassword} onChange={event => setCurrentPassword(event.target.value)} className={inputClass} /></Field>}
  </FormModal>
}
