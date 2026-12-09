import { useState } from 'react'
import { Alert, Badge, Button, Card, Drawer, Field, inputClass, PageHeader, Toast, useToast } from '../../components/ui'
import { authService } from '../../services/authService'
import { complaintService } from '../../services/complaintService'
import { DetailRows, FormModal, PagedTable } from '../apartments/ListParts'
import { usePagedList, useSubmit } from '../apartments/listUtils'

const statusLabels = { NEW: 'Mới', IN_PROGRESS: 'Đang xử lý', RESOLVED: 'Đã giải quyết' }
const timeText = value => value ? new Date(value).toLocaleString('vi-VN') : ''
const textareaClass = `${inputClass} h-32 py-2`

export function IssuesPage() {
  const isResident = authService.getUserRole() === 'RESIDENT'
  const [status, setStatus] = useState('')
  const list = usePagedList(complaintService.getComplaints, { status })
  const [selected, setSelected] = useState(null)
  const [creating, setCreating] = useState(false)
  const [processing, setProcessing] = useState(false)
  const { message, show } = useToast()

  const created = () => {
    setCreating(false)
    list.reload()
    show('Đã gửi phản ánh.')
  }
  const processed = complaint => {
    setProcessing(false)
    setSelected(complaint)
    list.reload()
    show('Đã cập nhật phản ánh.')
  }

  return <div className="space-y-5">
    <PageHeader
      title={isResident ? 'Phản ánh của tôi' : 'Quản lý phản ánh'}
      description={isResident ? 'Gửi phản ánh và theo dõi phản hồi từ ban quản lý.' : 'Tiếp nhận, xử lý và phản hồi phản ánh của cư dân.'}
      actions={isResident && <Button onClick={() => setCreating(true)}>+ Gửi phản ánh</Button>} />
    <Card><div className="grid gap-3 p-4 sm:grid-cols-[1fr_220px]">
      <input aria-label="Tìm phản ánh" value={list.query} onChange={event => list.setQuery(event.target.value)} className={inputClass} placeholder={isResident ? 'Tìm theo tiêu đề...' : 'Tìm theo tiêu đề hoặc người gửi...'} />
      <select aria-label="Trạng thái" value={status} onChange={event => setStatus(event.target.value)} className={inputClass}>
        <option value="">Tất cả trạng thái</option>
        {Object.entries(statusLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select>
    </div></Card>
    <PagedTable title="Danh sách phản ánh" list={list} rowKey="complaintId" onView={setSelected}
      emptyText={list.query || status ? 'Thử thay đổi từ khóa hoặc bộ lọc.' : 'Chưa có phản ánh nào.'}
      columns={[
        { label: 'Tiêu đề', render: row => <b className="block max-w-xs truncate">{row.title}</b> },
        ...(isResident ? [] : [{ label: 'Người gửi', render: row => row.createdByName }]),
        { label: 'Ngày gửi', render: row => timeText(row.createdAt) },
        { label: 'Trạng thái', render: row => <Badge value={statusLabels[row.status]} /> },
      ]} />
    <Drawer open={!!selected} title="Chi tiết phản ánh" onClose={() => setSelected(null)}>
      {selected && <div className="space-y-5">
        <DetailRows rows={[
          ['Tiêu đề', selected.title],
          ['Người gửi', selected.createdByName],
          ['Ngày gửi', timeText(selected.createdAt)],
          ['Trạng thái', <Badge key="status" value={statusLabels[selected.status]} />],
          ['Nội dung', <p key="content" className="whitespace-pre-wrap break-words">{selected.content}</p>],
          ['Phản hồi', selected.responseContent
            ? <p key="response" className="whitespace-pre-wrap break-words">{selected.responseContent}</p>
            : 'Chưa có phản hồi'],
          ...(selected.respondedAt ? [['Người phản hồi', `${selected.respondedByName} · ${timeText(selected.respondedAt)}`]] : []),
        ]} />
        {!isResident && selected.status !== 'RESOLVED' && <Button onClick={() => setProcessing(true)}>Xử lý phản ánh</Button>}
      </div>}
    </Drawer>
    {creating && <CreateForm onClose={() => setCreating(false)} onSaved={created} />}
    {processing && <ProcessForm complaint={selected} onClose={() => setProcessing(false)} onSaved={processed} />}
    <Toast message={message} />
  </div>
}

function CreateForm({ onClose, onSaved }) {
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const form = useSubmit(() => {
    const errors = {}
    if (!title.trim()) errors.title = 'Vui lòng nhập tiêu đề.'
    if (!content.trim()) errors.content = 'Vui lòng nhập nội dung.'
    return errors
  }, () => complaintService.createComplaint({ title: title.trim(), content: content.trim() }), onSaved)

  return <FormModal title="Gửi phản ánh" onClose={onClose} form={form} submitLabel="Gửi phản ánh">
    <Field label="Tiêu đề" error={form.errors.title}><input value={title} maxLength={200} onChange={event => setTitle(event.target.value)} className={inputClass} /></Field>
    <Field label="Nội dung" error={form.errors.content}><textarea value={content} maxLength={5000} onChange={event => setContent(event.target.value)} className={textareaClass} /></Field>
  </FormModal>
}

function ProcessForm({ complaint, onClose, onSaved }) {
  const [status, setStatus] = useState(complaint.status === 'NEW' ? 'IN_PROGRESS' : 'RESOLVED')
  const [responseContent, setResponseContent] = useState(complaint.responseContent ?? '')
  const form = useSubmit(() => {
    if (status === 'RESOLVED' && !responseContent.trim()) return { responseContent: 'Vui lòng nhập phản hồi trước khi đóng.' }
    return {}
  }, () => complaintService.updateComplaint(complaint.complaintId, {
    status,
    // Không đổi nội dung thì giữ nguyên người và thời điểm đã phản hồi
    responseContent: responseContent.trim() === (complaint.responseContent ?? '') ? null : responseContent.trim(),
  }), onSaved)

  return <FormModal title="Xử lý phản ánh" onClose={onClose} form={form}>
    {status === 'RESOLVED' && <Alert tone="warn" title="Không thể mở lại">Phản ánh đã giải quyết sẽ không sửa được nữa.</Alert>}
    <Field label="Trạng thái">
      <select value={status} onChange={event => setStatus(event.target.value)} className={inputClass}>
        <option value="IN_PROGRESS">{statusLabels.IN_PROGRESS}</option>
        <option value="RESOLVED">{statusLabels.RESOLVED}</option>
      </select>
    </Field>
    <Field label="Nội dung phản hồi" error={form.errors.responseContent}><textarea value={responseContent} maxLength={5000} onChange={event => setResponseContent(event.target.value)} className={textareaClass} /></Field>
  </FormModal>
}

export default IssuesPage
