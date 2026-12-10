const align = { left: 'text-left', right: 'text-right', center: 'text-center' }

/**
 * Bảng dữ liệu dùng chung. Từ 1280px trở lên là bảng; dưới đó (kể cả máy tính bảng, vì còn thanh bên) mỗi hàng thành một thẻ dọc để không phải cuộn ngang.
 *
 * columns: [{ id, label, render(row), align?, primary?, actions?, nowrap?, wide?, className? }]
 *  - primary: cột làm tiêu đề của thẻ trên điện thoại (mặc định là cột đầu).
 *  - actions: cột nút thao tác, nằm ở cuối thẻ trên điện thoại và không có nhãn.
 *  - wide: trên điện thoại chiếm cả hàng (nội dung dài).
 * rowClass(row): lớp thêm cho hàng, ví dụ vạch màu báo hàng cần xử lý.
 */
export function DataTable({ columns, rows, rowKey, rowClass, label }) {
  const primary = columns.find((c) => c.primary) ?? columns.find((c) => !c.actions)
  const actions = columns.find((c) => c.actions)
  const details = columns.filter((c) => c !== primary && c !== actions)
  const keyOf = (row) => (typeof rowKey === 'function' ? rowKey(row) : row[rowKey])

  return (
    <>
      <div className="hidden overflow-x-auto xl:block">
        <table aria-label={label} className="min-w-full text-left text-sm">
          <thead>
            <tr>
              {columns.map((c) => (
                <th key={c.id} scope="col" className={`px-3 py-3 2xl:px-4 ${align[c.align ?? (c.actions ? 'center' : 'left')]}`}>{c.label ?? (c.actions ? 'Thao tác' : '')}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={keyOf(row)} className={`border-t border-line ${rowClass?.(row) ?? ''}`}>
                {columns.map((c) => (
                  <td key={c.id} className={`px-3 py-3 align-middle 2xl:px-4 ${align[c.align ?? (c.actions ? 'center' : 'left')]} ${c.nowrap || c.actions ? 'whitespace-nowrap' : ''} ${c.className ?? ''}`}>
                    {c.render(row)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <ul aria-label={label} className="divide-y divide-line xl:hidden">
        {rows.map((row) => (
          <li key={keyOf(row)} className={`space-y-3 px-4 py-4 ${rowClass?.(row) ?? ''}`}>
            {primary && <div className="font-semibold text-ink">{primary.render(row)}</div>}
            <dl className="grid grid-cols-2 gap-x-4 gap-y-2 text-sm">
              {details.map((c) => (
                <div key={c.id} className={c.wide ? 'col-span-2' : ''}>
                  <dt className="text-xs text-mute">{c.label}</dt>
                  <dd className="mt-0.5 break-words">{c.render(row)}</dd>
                </div>
              ))}
            </dl>
            {actions && <div className="flex flex-wrap gap-2">{actions.render(row)}</div>}
          </li>
        ))}
      </ul>
    </>
  )
}
