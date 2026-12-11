import { useEffect, useState } from 'react'

const R = 54
const C = 60

/** Đường viền phần sáng của mặt trăng khi đã sáng `fraction` (0..1) diện tích. */
function litPath(fraction) {
  const f = Math.min(Math.max(fraction, 0), 1)
  if (f <= 0) return ''
  if (f >= 0.999) return `M ${C} ${C - R} A ${R} ${R} 0 1 1 ${C} ${C + R} A ${R} ${R} 0 1 1 ${C} ${C - R} Z`
  const rx = Math.abs(1 - 2 * f) * R
  // Nửa phải của đĩa, rồi quay về đỉnh theo đường phân chia sáng/tối (elip)
  const sweep = f > 0.5 ? 1 : 0
  return `M ${C} ${C - R} A ${R} ${R} 0 0 1 ${C} ${C + R} A ${rx} ${R} 0 0 ${sweep} ${C} ${C - R} Z`
}

const reducedMotion = () => typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

/**
 * Tỷ lệ đã thu vẽ thành mặt trăng tròn dần. `value` là phần trăm 0..100 (dữ liệu thật từ báo cáo).
 * Khi tải, mặt trăng đầy dần tới giá trị đó; người bật "giảm chuyển động" thấy kết quả ngay.
 */
export function MoonGauge({ value = 0, size = 168, label, animated = true }) {
  const target = Math.min(Math.max(Number(value) || 0, 0), 100) / 100
  const still = reducedMotion() || !animated
  const [shown, setShown] = useState(still ? target : 0)

  useEffect(() => {
    if (still) {
      setShown(target)
      return undefined
    }
    let frame
    const start = performance.now()
    const duration = 1100
    const tick = (now) => {
      const t = Math.min((now - start) / duration, 1)
      setShown(target * (1 - Math.pow(1 - t, 3)))
      if (t < 1) frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [target, still])

  return (
    <figure className="flex flex-col items-center">
      <svg
        viewBox="0 0 120 120"
        width={size}
        height={size}
        role="img"
        aria-label={label || `Đã thu ${Math.round(target * 100)}%`}
      >
        <defs>
          <radialGradient id="moon-lit" cx="40%" cy="38%" r="70%">
            <stop offset="0%" stopColor="#f6dc9a" />
            <stop offset="100%" stopColor="#e3b04b" />
          </radialGradient>
        </defs>
        <circle cx={C} cy={C} r={R + 4} fill="none" stroke="#e3b04b" strokeOpacity="0.16" strokeWidth="2" />
        <circle cx={C} cy={C} r={R} fill="#18274a" />
        <path d={litPath(shown)} fill="url(#moon-lit)" />
        <circle cx={C} cy={C} r={R} fill="none" stroke="#ffffff" strokeOpacity="0.1" />
      </svg>
    </figure>
  )
}
