import { useEffect, useRef, useState } from 'react'
import { AnimatedNumber } from './AnimatedNumber'
import { ArrowLeftRight, Bell, Building2, Calendar, ChartColumn, Check, Circle, CircleAlert, Eye, House, Inbox, ListFilter, LogOut, Menu, MessageSquare, Pencil, PanelLeftClose, PanelLeftOpen, Plus, ReceiptText, Search, Users, Wallet, X } from 'lucide-react'

const tone = { ok: 'bg-ok-soft text-ok', warn: 'bg-warn-soft text-warn', bad: 'bg-bad-soft text-bad', info: 'bg-soft text-soft-ink', neutral: 'bg-slate-100 text-slate-600' }

const icons = { home: House, building: Building2, users: Users, move: ArrowLeftRight, receipt: ReceiptText, wallet: Wallet, chart: ChartColumn, bell: Bell, message: MessageSquare, plus: Plus, search: Search, edit: Pencil, eye: Eye, close: X, check: Check, menu: Menu, collapse: PanelLeftClose, expand: PanelLeftOpen, logout: LogOut, filter: ListFilter, alert: CircleAlert, calendar: Calendar, inbox: Inbox }

export function Icon({ name, className = '' }) {
  const Glyph = icons[name] ?? Circle
  return <span aria-hidden className={`inline-flex shrink-0 items-center justify-center ${className}`}><Glyph size="1.1em" /></span>
}

export function Button({ variant = 'primary', size = 'md', children, className = '', ...props }) {
  const variants = { primary: 'bg-primary text-white shadow-sm hover:bg-[#1f3bb3]', secondary: 'border border-line bg-surface text-ink hover:border-slate-300 hover:bg-canvas', danger: 'bg-bad text-white shadow-sm hover:bg-red-800', ghost: 'text-soft-ink hover:bg-soft' }
  return <button {...props} data-variant={variant} className={`inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-ui font-semibold transition duration-150 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:opacity-45 ${size === 'sm' ? 'h-8 px-3 text-xs' : 'h-10 px-4 text-sm'} ${variants[variant]} ${className}`}>{children}</button>
}

export function Card({ title, action, children, className = '' }) {
  return <section className={`rounded-[10px] border border-line/60 bg-surface shadow-card ${className}`}>{title && <div className="flex items-center justify-between gap-3 px-5 pt-4 pb-3"><h2 className="font-bold text-ink">{title}</h2>{action}</div>}{children}</section>
}

export function Badge({ value, children }) { const text = value ?? String(children); const t = /đã|hoàn thành|hoạt động|đã xử lý/i.test(text) ? 'ok' : /quá|lỗi|từ chối|khẩn/i.test(text) ? 'bad' : /chờ|mới|tạm/i.test(text) ? 'warn' : 'info'; return <span className={`inline-flex items-center gap-1.5 rounded-sm px-2 py-0.5 text-xs font-semibold ${tone[t]}`}><i aria-hidden className="size-1.5 bg-current opacity-70" />{text}</span> }
export function Alert({ tone: t = 'info', title, children }) { return <div className={`rounded-ui p-3 text-sm ${tone[t]}`}><b className="block">{title}</b>{children && <p className="mt-1 opacity-90">{children}</p>}</div> }
export function EmptyState({ title = 'Chưa có dữ liệu', text = 'Dữ liệu sẽ xuất hiện tại đây khi được cập nhật.' }) { return <div className="p-10 text-center"><div className="mx-auto mb-3 flex size-12 items-center justify-center rounded-full bg-soft text-xl text-soft-ink"><Icon name="inbox" /></div><h3 className="font-bold">{title}</h3><p className="mt-1 text-sm text-mute">{text}</p></div> }

export function PageHeader({ title, description, actions }) { return <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-end"><div><h1 className="text-2xl font-bold tracking-tight text-ink sm:text-[28px]">{title}</h1><p className="mt-1 text-sm text-mute">{description}</p></div>{actions && <div className="flex flex-wrap gap-2">{actions}</div>}</div> }
export function Kpi({ label, value, number, format, caption, icon = 'chart' }) { return <Card className="p-5"><div className="flex items-start justify-between gap-3"><div className="min-w-0"><p className="text-sm text-mute">{label}</p><p className="mt-2 truncate text-2xl font-bold tracking-tight tabular-nums">{number !== undefined ? <AnimatedNumber value={number} format={format} /> : value}</p><p className="mt-1 text-xs text-mute">{caption}</p></div><span className="flex size-10 shrink-0 items-center justify-center rounded-sm bg-soft text-lg text-soft-ink"><Icon name={icon} /></span></div></Card> }

export function Field({ label, children, error }) { return <label className="block text-sm font-semibold text-ink"><span className="mb-1.5 block">{label}</span>{children}{error && <span className="mt-1 block text-xs text-bad">{error}</span>}</label> }
export const inputClass = 'h-10 w-full rounded-ui border border-line bg-surface px-3 text-sm outline-none transition hover:border-slate-300 focus:border-primary focus:ring-2 focus:ring-primary/20'
const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'

/** Hộp thoại truy cập được: Esc để đóng, Tab quay vòng trong hộp, trả tiêu điểm về nút đã mở, khóa cuộn nền. */
function useDialog(open, onClose, ref) {
  const closeRef = useRef(onClose)
  useEffect(() => { closeRef.current = onClose })
  useEffect(() => {
    if (!open) return undefined
    const opener = document.activeElement
    document.body.classList.add('bm-scroll-lock')
    const node = ref.current
    const first = node?.querySelector('[data-autofocus]') ?? node?.querySelector(FOCUSABLE)
    first?.focus()
    const onKey = (e) => {
      if (e.key === 'Escape') { e.stopPropagation(); closeRef.current?.(); return }
      if (e.key !== 'Tab' || !node) return
      const items = [...node.querySelectorAll(FOCUSABLE)].filter((el) => el.offsetParent !== null)
      if (!items.length) { e.preventDefault(); return }
      const head = items[0]
      const tail = items[items.length - 1]
      if (e.shiftKey && document.activeElement === head) { e.preventDefault(); tail.focus() }
      else if (!e.shiftKey && document.activeElement === tail) { e.preventDefault(); head.focus() }
      else if (!node.contains(document.activeElement)) { e.preventDefault(); head.focus() }
    }
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.body.classList.remove('bm-scroll-lock')
      if (opener instanceof HTMLElement && document.contains(opener)) opener.focus()
    }
  }, [open, ref])
}
const closeButton = (onClose) => <button type="button" onClick={onClose} aria-label="Đóng" className="-mr-1.5 flex size-8 shrink-0 items-center justify-center rounded-full text-mute transition hover:bg-canvas hover:text-ink"><Icon name="close" /></button>
/** Hộp thoại giữa màn hình: tiêu đề và nội dung chung một mặt phẳng, chân nút là dải nền nhạt để tách việc xác nhận. */
export function Modal({ open, title, children, onClose, footer, maxWidth = 'max-w-lg' }) { const ref = useRef(null); useDialog(open, onClose, ref); if (!open) return null; return <div className="bm-fade fixed inset-0 z-50 flex items-center justify-center bg-midnight/20 p-4"><div ref={ref} role="dialog" aria-modal="true" aria-label={title} className={`bm-pop flex max-h-[90vh] w-full ${maxWidth} flex-col overflow-hidden rounded-[10px] bg-surface shadow-2xl`}><div className="flex shrink-0 items-start justify-between gap-4 px-6 pt-5 pb-1"><h2 className="text-lg font-bold leading-snug">{title}</h2>{closeButton(onClose)}</div><div className="min-h-0 flex-1 overflow-auto px-6 py-4">{children}</div>{footer && <div className="flex shrink-0 flex-wrap items-center justify-end gap-2 border-t border-line bg-canvas/70 px-6 py-3.5">{footer}</div>}</div></div> }
/** Ngăn chi tiết bên phải: tiêu đề cố định, nội dung cuộn, chân thao tác cố định khi có. */
export function Drawer({ open, title, children, onClose, footer }) { const ref = useRef(null); useDialog(open, onClose, ref); if (!open) return null; return <div className="bm-fade fixed inset-0 z-50 bg-midnight/15" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose?.() }}><aside ref={ref} role="dialog" aria-modal="true" aria-label={title} className="bm-slide-in ml-auto flex h-full w-full max-w-xl flex-col bg-surface shadow-2xl"><div className="flex shrink-0 items-start justify-between gap-4 border-b border-line px-6 py-4"><h2 className="text-lg font-bold leading-snug">{title}</h2>{closeButton(onClose)}</div><div className="min-h-0 flex-1 overflow-auto px-6 py-5">{children}</div>{footer && <div className="flex shrink-0 flex-wrap items-center gap-2 border-t border-line bg-canvas/70 px-6 py-3.5">{footer}</div>}</aside></div> }
export function DemoNotice() { return <Alert tone="info" title="Chế độ trình diễn">Dữ liệu và thao tác trên màn hình này chỉ là mô phỏng giao diện, chưa được lưu vào hệ thống.</Alert> }
export function useToast() { const [message, setMessage] = useState(''); useEffect(() => { if (!message) return; const t = window.setTimeout(() => setMessage(''), 2500); return () => window.clearTimeout(t) }, [message]); return { message, show: setMessage } }
export function Toast({ message }) { return message ? <div role="status" className="bm-toast fixed right-4 bottom-4 z-[60] flex items-center gap-2.5 rounded-[10px] bg-midnight px-4 py-3 text-sm font-medium text-white shadow-xl"><span className="flex size-5 items-center justify-center rounded-full bg-moon text-midnight"><Icon name="check" className="text-xs" /></span>{message}</div> : null }

/** Khung xương khi đang tải: giữ chỗ để bố cục không nhảy. */
export function Skeleton({ className = 'h-4 w-full' }) { return <div aria-hidden className={`bm-skeleton ${className}`} /> }
export function TableSkeleton({ rows = 4, cols = 5 }) { return <div role="status" aria-label="Đang tải dữ liệu" className="divide-y divide-line">{Array.from({ length: rows }, (_, r) => <div key={r} className="flex gap-6 px-5 py-4">{Array.from({ length: cols }, (_, c) => <Skeleton key={c} className={`h-4 ${c === 0 ? 'w-1/4' : 'flex-1'}`} />)}</div>)}</div> }

/** Tab gạch chân dùng chung. items: [{ id, label }]; tab đang chọn có gạch cobalt, không phải nút bo tròn. */
export function Tabs({ items, value, onChange, className = '' }) { return <div role="tablist" className={`flex max-w-full gap-6 overflow-x-auto overflow-y-hidden border-b border-line ${className}`}>{items.map((item) => <button key={item.id} role="tab" aria-selected={value === item.id} onClick={() => onChange(item.id)} className={`-mb-px whitespace-nowrap border-b-2 px-0.5 py-3 text-sm font-semibold transition-colors duration-150 ${value === item.id ? 'border-primary text-ink' : 'border-transparent text-mute hover:border-slate-300 hover:text-ink'}`}>{item.label}</button>)}</div> }

/** Thanh bộ lọc dùng chung cho các danh sách: ô tìm kiếm và các lựa chọn lọc nằm cùng một hàng. */
export function FilterBar({ children }) { return <div className="flex flex-col gap-3 sm:flex-row sm:items-center">{children}</div> }
export function SearchInput({ value, onChange, placeholder, label }) { return <div className="relative min-w-0 flex-1"><Icon name="search" className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2 text-mute" /><input type="search" aria-label={label ?? placeholder} value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder} className={`${inputClass} pl-10`} /></div> }
