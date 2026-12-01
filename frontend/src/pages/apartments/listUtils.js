import { useCallback, useEffect, useState } from 'react'

/** Chuyển lỗi từ apiClient thành thông báo tiếng Việt cho người dùng. */
export function errorText(error) {
  if (error instanceof TypeError) return 'Không kết nối được máy chủ. Vui lòng thử lại.'
  if (error?.status === 401) return 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'
  if (error?.status === 403 && !error.code) return 'Bạn cần đăng nhập bằng tài khoản có quyền thực hiện chức năng này.'
  if (error?.details?.length) return error.details.map(item => item.replace(/^\w+: /, '')).join('. ')
  return error?.message || 'Đã xảy ra lỗi.'
}

/** Gửi biểu mẫu: kiểm tra dữ liệu, gọi API, hiển thị lỗi. */
export function useSubmit(validate, send, onSaved) {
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

export const changeTypeLabels = {
  MOVE_IN: 'Chuyển đến',
  MOVE_OUT: 'Chuyển đi',
  TEMPORARY_RESIDENCE: 'Tạm trú',
  TEMPORARY_ABSENCE: 'Tạm vắng',
}

/** Ngày kết thúc của một biến động; ngày ở tương lai mới chỉ là dự kiến. */
export function changeEndText(change) {
  if (change.effectiveTo) return `${dateText(change.effectiveTo)}${change.effectiveTo > todayText() ? ' (dự kiến)' : ''}`
  return change.changeType.startsWith('TEMPORARY') ? 'Chưa kết thúc' : '—'
}

/** YYYY-MM-DD -> DD/MM/YYYY. */
export function dateText(value) {
  return value ? value.split('-').reverse().join('/') : ''
}

/** Ngày hôm nay theo giờ máy người dùng, dạng YYYY-MM-DD. */
export function todayText() {
  const now = new Date()
  return new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10)
}

export function useDebounced(value, delay = 300) {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delay)
    return () => window.clearTimeout(timer)
  }, [value, delay])
  return debounced
}

/**
 * Tải dữ liệu theo khóa `key`; tải lại khi khóa đổi hoặc gọi reload().
 * Phản hồi cũ về muộn bị bỏ qua. `fetcher` null nghĩa là chưa cần tải.
 */
export function useAsync(fetcher, key) {
  const [version, setVersion] = useState(0)
  const [result, setResult] = useState({ token: null, data: null, error: '' })
  const token = `${key}#${version}`

  useEffect(() => {
    if (!fetcher) return undefined
    let cancelled = false
    fetcher()
      .then(data => { if (!cancelled) setResult({ token, data, error: '' }) })
      .catch(error => { if (!cancelled) setResult({ token, data: null, error: errorText(error) }) })
    return () => { cancelled = true }
    // fetcher được tạo mới mỗi lần render, token là phụ thuộc thật sự
  }, [token]) // eslint-disable-line react-hooks/exhaustive-deps

  const reload = useCallback(() => setVersion(current => current + 1), [])
  const loading = Boolean(fetcher) && result.token !== token
  return { data: loading ? null : result.data, error: loading ? '' : result.error, loading, reload }
}

/** Danh sách phân trang có tìm kiếm. Đổi từ khóa hoặc bộ lọc thì về trang đầu. */
export function usePagedList(fetchPage, filters = {}) {
  const [query, setQuery] = useState('')
  const keyword = useDebounced(query.trim())
  const filterKey = JSON.stringify({ ...filters, keyword })
  const [paging, setPaging] = useState({ filterKey, page: 0 })
  const page = paging.filterKey === filterKey ? paging.page : 0
  const state = useAsync(() => fetchPage({ ...filters, keyword, page, size: 20 }), `${filterKey}:${page}`)
  const setPage = next => setPaging({ filterKey, page: next })
  return { ...state, query, setQuery, page, setPage }
}
