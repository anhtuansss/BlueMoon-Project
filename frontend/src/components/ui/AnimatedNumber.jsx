import { useEffect, useRef, useState } from 'react'

const easeOut = (t) => 1 - Math.pow(1 - t, 3)

/**
 * Số chạy từ giá trị đang hiện tới giá trị mới (lần đầu chạy từ 0).
 * `format` nhận số đang chạy và trả chuỗi hiển thị, nên dùng chung với formatMoney/formatPercent.
 * Người dùng bật "giảm chuyển động" thì hiện thẳng giá trị cuối.
 */
export function AnimatedNumber({ value, format = (n) => String(n), duration = 900, className = '' }) {
  const target = Number.isFinite(Number(value)) ? Number(value) : 0
  const [shown, setShown] = useState(0)
  const shownRef = useRef(0)

  useEffect(() => {
    const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
    const from = shownRef.current
    let frame
    let start
    const tick = (now) => {
      start ??= now
      const progress = Math.min((now - start) / duration, 1)
      const next = reduced ? target : from + (target - from) * easeOut(progress)
      shownRef.current = next
      setShown(next)
      if (progress < 1 && !reduced) frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [target, duration])

  const whole = Number.isInteger(target)
  return <span className={`tabular-nums ${className}`}>{format(whole ? Math.round(shown) : Math.round(shown * 100) / 100)}</span>
}
