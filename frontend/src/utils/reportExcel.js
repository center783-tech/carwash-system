// 營收報表匯出 Excel（總覽、趨勢、來源、付款方式、服務項目＋營收明細工作表）
// 從 ReportManage.vue 抽出；匯出時才動態載入 exceljs（約 1MB），不拖慢一般頁面

export const METHOD_NAMES = { CREDIT_CARD: '信用卡', ATM: 'ATM 轉帳', NEWEBPAY: '藍新金流', LINE_PAY: 'LINE Pay', CASH: '現金' }
export const SOURCE_NAMES = { RESERVATION: '線上預約', WALK_IN: '現場訂單' }
export const methodName = (m) => METHOD_NAMES[m] || m
export const sourceName = (s) => SOURCE_NAMES[s] || s

// ---------------------------------------------------------------- 匯出

// 項目（標籤）欄位用淺灰底，資訊欄位保持白底，格線用很淡的灰
const LABEL_FILL = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFEEF1F2' } }
const THIN = { style: 'thin', color: { argb: 'FFD9DEE0' } }
const BORDER = { top: THIN, left: THIN, bottom: THIN, right: THIN }
const MONEY_FMT = '"NT$" #,##0'

// 營收明細：一筆付款／一張現場單一列；已退款的列灰字顯示，不算進最下方的合計
const DETAIL_COLUMNS = [
  { header: '訂單編號', width: 11 },
  { header: '來源', width: 10 },
  { header: '服務日期', width: 12 },
  { header: '時間', width: 8 },
  { header: '客戶', width: 12 },
  { header: '電話', width: 13 },
  { header: '車牌', width: 11 },
  { header: '服務項目', width: 24 },
  { header: '服務人員', width: 10 },
  { header: '原價', width: 11, fmt: MONEY_FMT },
  { header: '折扣', width: 10, fmt: MONEY_FMT },
  { header: '實收', width: 11, fmt: MONEY_FMT },
  { header: '付款方式', width: 10 },
  { header: '狀態', width: 8 },
  { header: '付款時間', width: 17 },
  { header: '優惠券', width: 12 },
  { header: '金流交易序號', width: 20 },
  { header: '備註', width: 30 },
  { header: '分店', width: 12 }
]
const MONEY_COLS = [10, 11, 12] // 原價、折扣、實收（1 起算）
const STATUS_NAMES = { PAID: '已付款', REFUNDED: '已退款' }

function addDetailSheet(wb, details) {
  const ws = wb.addWorksheet('營收明細', { views: [{ state: 'frozen', ySplit: 1 }] })
  ws.columns = DETAIL_COLUMNS.map((c) => ({ width: c.width }))

  const header = ws.addRow(DETAIL_COLUMNS.map((c) => c.header))
  header.eachCell((cell) => {
    cell.fill = LABEL_FILL
    cell.font = { bold: true }
    cell.border = BORDER
    cell.alignment = { vertical: 'middle', horizontal: 'center' }
  })

  for (const d of details) {
    const refunded = d.paymentStatus === 'REFUNDED'
    const row = ws.addRow([
      d.orderNo || '—',
      sourceName(d.source),
      d.serviceDate,
      d.serviceTime?.slice(0, 5) ?? '',
      d.customerName || '',
      d.phone || '',
      d.plateNumber || '',
      d.services || '',
      d.employeeName || '',
      Number(d.originalAmount ?? d.amount),
      Number(d.discountAmount ?? 0),
      Number(d.amount),
      methodName(d.method),
      STATUS_NAMES[d.paymentStatus] || d.paymentStatus,
      d.paidAt ? d.paidAt.slice(0, 16).replace('T', ' ') : '',
      d.couponCode || '',
      d.tradeNo || '',
      d.remark || '',
      d.branchName || ''
    ])
    row.eachCell({ includeEmpty: true }, (cell, col) => {
      cell.border = BORDER
      cell.alignment = { vertical: 'middle', horizontal: MONEY_COLS.includes(col) ? 'right' : 'left', wrapText: col === 18 }
      if (MONEY_COLS.includes(col)) cell.numFmt = MONEY_FMT
      if (refunded) cell.font = { color: { argb: 'FF9AA3A8' } }
    })
  }

  // 合計只算已付款；用公式，篩選或刪列後在 Excel 裡也會跟著變
  if (details.length) {
    const first = 2
    const last = details.length + 1
    const total = ws.addRow([])
    total.getCell(1).value = '合計（不含已退款）'
    for (const col of MONEY_COLS) {
      const letter = ws.getColumn(col).letter
      total.getCell(col).value = { formula: `SUMIFS(${letter}${first}:${letter}${last},N${first}:N${last},"已付款")` }
      total.getCell(col).numFmt = MONEY_FMT
    }
    total.eachCell({ includeEmpty: true }, (cell, col) => {
      if (col > DETAIL_COLUMNS.length) return
      cell.fill = LABEL_FILL
      cell.font = { bold: true }
      cell.border = BORDER
    })
    ws.autoFilter = { from: { row: 1, column: 1 }, to: { row: last, column: DETAIL_COLUMNS.length } }
  } else {
    ws.addRow(['這段期間沒有營收明細'])
  }
}

// 匯出時才載入 exceljs（約 1MB），不拖慢一般頁面
export async function exportRevenueExcel({ report: r, period, periodLabel, rangeText, trendTitle, trendColumn }) {
  const mod = await import('exceljs')
  const ExcelJS = mod.default ?? mod
  const wb = new ExcelJS.Workbook()
  const ws = wb.addWorksheet('營收報表', { views: [{ showGridLines: false }] })
  ws.columns = [{ width: 22 }, { width: 20 }, { width: 12 }]

  const styleRow = (row, { label = false, header = false, fmts = [] } = {}) => {
    row.eachCell({ includeEmpty: false }, (cell, col) => {
      cell.border = BORDER
      cell.alignment = { vertical: 'middle', horizontal: col === 1 ? 'left' : 'right' }
      if (label && col === 1) {
        cell.fill = LABEL_FILL
        cell.font = { bold: true }
      }
      if (header) {
        cell.fill = LABEL_FILL
        cell.font = { bold: true }
      }
      if (!header && fmts[col - 1]) cell.numFmt = fmts[col - 1]
    })
  }

  const title = ws.addRow(['洗享快 營收報表'])
  title.font = { bold: true, size: 16 }
  ws.addRow([`統計區間：${periodLabel}　${rangeText}`]).font = { color: { argb: 'FF6B7780' } }
  ws.addRow([])

  const block = (name, rows, opts) => {
    ws.addRow([name]).font = { bold: true, size: 13 }
    rows.forEach((values, i) => {
      const row = ws.addRow(values)
      styleRow(row, { ...opts, header: opts.header && i === 0 })
    })
    ws.addRow([])
  }

  // 總覽：左欄是項目（淺灰），右欄是數值（白底）
  const money = [null, MONEY_FMT]
  const count = [null, '#,##0']
  ws.addRow(['總覽']).font = { bold: true, size: 13 }
  const summary = [
    ['營收', Number(r.summary.revenue), money],
    ['付款筆數', r.summary.paymentCount, count],
    ['平均客單價', Number(r.summary.averageOrderValue), money],
    ['已退款金額', Number(r.summary.refundAmount), money],
    ['已退款筆數', r.summary.refundCount, count],
    ['上一期營收', Number(r.summary.previousRevenue), money],
    ['成長率', r.summary.growthRate === null ? '—' : `${r.summary.growthRate}%`, []],
    ['預約數', r.reservations.total, count],
    ['已完成', r.reservations.completed, count],
    ['已取消', r.reservations.cancelled, count]
  ]
  summary.forEach(([label, value, fmts]) => styleRow(ws.addRow([label, value]), { label: true, fmts }))
  ws.addRow([])

  const tableFmts = [null, MONEY_FMT, '#,##0']
  block(trendTitle, [[trendColumn, '營收', '筆數'], ...r.trend.map((x) => [x.label, Number(x.revenue), x.count])],
    { header: true, fmts: tableFmts })
  block('營收來源', [['來源', '營收', '筆數'], ...(r.bySource ?? []).map((x) => [sourceName(x.source), Number(x.revenue), x.count])],
    { header: true, fmts: tableFmts })
  block('付款方式', [['方式', '營收', '筆數'], ...r.byMethod.map((x) => [methodName(x.method), Number(x.revenue), x.count])],
    { header: true, fmts: tableFmts })
  block('服務項目', [['項目', '營收', '筆數'], ...r.byService.map((x) => [x.name, Number(x.revenue), x.count])],
    { header: true, fmts: tableFmts })

  addDetailSheet(wb, r.details ?? [])

  const buffer = await wb.xlsx.writeBuffer()
  const url = URL.createObjectURL(
    new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
  )
  const a = document.createElement('a')
  a.href = url
  a.download = `營收報表_${period}_${r.startDate}.xlsx`
  a.click()
  URL.revokeObjectURL(url)
}
