// 預約時段的分組：上午／下午／晚上 → 小時 → 分鐘。時段刻度由後端 API 決定，這裡不寫死幾分鐘一格
const PERIODS = [
  { key: 'morning', label: '上午', until: 12 },
  { key: 'afternoon', label: '下午', until: 18 },
  { key: 'evening', label: '晚上', until: 24 }
]

/** slots: [{ time: 'HH:mm', available }]，回傳有時段的分組；open 是該小時還能約的時段數 */
export function groupSlots(slots) {
  const hours = new Map()
  for (const slot of slots) {
    const hour = slot.time.slice(0, 2)
    if (!hours.has(hour)) hours.set(hour, { hour, slots: [], open: 0 })
    const item = hours.get(hour)
    item.slots.push(slot)
    if (slot.available > 0) item.open += 1
  }
  let from = 0
  return PERIODS.map(({ key, label, until }) => {
    const list = [...hours.values()].filter(({ hour }) => Number(hour) >= from && Number(hour) < until)
    from = until
    return { key, label, hours: list }
  }).filter((p) => p.hours.length)
}

/** 一開始要展開哪個小時：已選的時段優先，否則第一個還有空位的 */
export function defaultHour(slots, selected) {
  if (selected && slots.some((s) => s.time === selected)) return selected.slice(0, 2)
  return slots.find((s) => s.available > 0)?.time.slice(0, 2) ?? null
}

const pad = (n) => String(n).padStart(2, '0')

/** 最早可預約的時間（12 小時後，不滿一分鐘進位）。只拿來和 API 給的時段比大小，不用知道刻度 */
export function earliestBookable(now = new Date()) {
  const d = new Date(now.getTime() + 12 * 60 * 60 * 1000)
  if (d.getSeconds() || d.getMilliseconds()) d.setMinutes(d.getMinutes() + 1, 0, 0)
  return {
    date: `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`,
    time: `${pad(d.getHours())}:${pad(d.getMinutes())}`,
    label: `${d.getMonth() + 1}/${d.getDate()} ${pad(d.getHours())}:${pad(d.getMinutes())}`
  }
}

/** 某天還來得及預約的時段 */
export function bookableSlots(slots, date, earliest = earliestBookable()) {
  if (!date || date < earliest.date) return []
  return date === earliest.date ? slots.filter((s) => s.time >= earliest.time) : slots
}
