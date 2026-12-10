const format = (value) => value.toLocaleString('vi-VN', { maximumFractionDigits: 2 })
const ticks = [4, 3, 2, 1, 0]

/** Biểu đồ cột phải thu / đã thu theo kỳ. data: [{ period, due, paid }], đơn vị triệu đồng. */
export function BarChart({ data }) {
  // Bước chia tự co theo số liệu (vài trăm nghìn hay vài trăm triệu đều thấy rõ cột)
  const raw = Math.max(...data.map((d) => d.due)) / 4
  const magnitude = 10 ** Math.floor(Math.log10(raw))
  const step = Math.ceil(raw / magnitude) * magnitude
  const height = (value) => ({ height: `${(value / (step * 4)) * 100}%` })
  return <figure className="px-4 pt-3 pb-4 text-xs text-mute">
    <p className="mb-3">Triệu đồng</p>
    <div className="flex gap-2">
      <div className="flex h-48 flex-col justify-between text-right tabular-nums">{ticks.map((i) => <span key={i} className="h-0 -translate-y-2">{format(step * i)}</span>)}</div>
      <div className="relative flex-1">
        <div className="absolute inset-x-0 top-0 flex h-48 flex-col justify-between">{ticks.map((i) => <i key={i} className="h-px bg-line/70" />)}</div>
        <div className="relative flex">
          {data.map((d) => <div key={d.period} tabIndex={0} aria-label={`${d.period}: phải thu ${format(d.due)} triệu, đã thu ${format(d.paid)} triệu`} className="group relative flex-1 rounded-ui text-center outline-none hover:bg-soft/50 focus-visible:bg-soft/50">
            <div className="flex h-48 items-end justify-center gap-0.5"><i className="bm-rise-bar w-4 rounded-t bg-slate-300" style={height(d.due)} /><i className="bm-rise-bar w-4 rounded-t bg-primary" style={height(d.paid)} /></div>
            <span className="mt-2 block">{d.period}</span>
            <div className="pointer-events-none absolute top-2 left-1/2 z-10 hidden -translate-x-1/2 rounded-ui bg-ink px-3 py-2 text-left whitespace-nowrap text-white shadow-lg group-hover:block group-focus-visible:block">
              <b className="block">{d.period}</b>Phải thu: {format(d.due)} triệu<br />Đã thu: {format(d.paid)} triệu
            </div>
          </div>)}
        </div>
      </div>
    </div>
    <figcaption className="mt-3 flex justify-center gap-5"><span><i className="mr-1 inline-block size-2 rounded bg-slate-300" />Phải thu</span><span><i className="mr-1 inline-block size-2 rounded bg-primary" />Đã thu</span></figcaption>
  </figure>
}
