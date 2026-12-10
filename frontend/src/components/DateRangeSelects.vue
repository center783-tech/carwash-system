<template>
  <!-- 開始、結束各用 年／月／日 三個下拉選單；任一個改了就立即 emit change -->
  <div class="drs" :class="{ 'drs--inline': inline }">
    <div v-for="side in SIDES" :key="side.key" class="drs__row">
      <span v-if="!inline" class="drs__label">{{ side.label }}</span>
      <span v-else-if="side.key === 'end'" class="drs__label">～</span>
      <el-select :model-value="parts[side.key].y" class="drs__year" @change="(v) => update(side.key, 'y', v)">
        <el-option v-for="y in years" :key="y" :value="y" :label="`${y} 年`" />
      </el-select>
      <el-select :model-value="parts[side.key].m" class="drs__md" @change="(v) => update(side.key, 'm', v)">
        <el-option v-for="m in 12" :key="m" :value="m" :label="`${m} 月`" />
      </el-select>
      <el-select :model-value="parts[side.key].d" class="drs__md" @change="(v) => update(side.key, 'd', v)">
        <el-option v-for="d in daysIn(parts[side.key].y, parts[side.key].m)" :key="d" :value="d" :label="`${d} 日`" />
      </el-select>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

// v-model：['YYYY-MM-DD', 'YYYY-MM-DD']（開始、結束，含頭尾）
const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  yearsBack: { type: Number, default: 3 },
  yearsForward: { type: Number, default: 1 },
  // 開始、結束排成同一列（中間用「～」），省下垂直空間
  inline: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue', 'change'])

const SIDES = [
  { key: 'start', label: '開始' },
  { key: 'end', label: '結束' }
]

const pad = (n) => String(n).padStart(2, '0')
const fmt = ({ y, m, d }) => `${y}-${pad(m)}-${pad(d)}`
const daysIn = (y, m) => new Date(y, m, 0).getDate()

function parse(s) {
  const [y, m, d] = (s || '').split('-').map(Number)
  if (y && m && d) return { y, m, d }
  const t = new Date()
  return { y: t.getFullYear(), m: t.getMonth() + 1, d: t.getDate() }
}

const parts = computed(() => ({ start: parse(props.modelValue?.[0]), end: parse(props.modelValue?.[1]) }))

// 年份選項：今年往前幾年、往後幾年；目前選到的年份不在範圍內也要列出來
const years = computed(() => {
  const now = new Date().getFullYear()
  const set = new Set([parts.value.start.y, parts.value.end.y])
  for (let y = now - props.yearsBack; y <= now + props.yearsForward; y++) set.add(y)
  return [...set].sort((a, b) => a - b)
})

function update(side, key, value) {
  const next = { ...parts.value[side], [key]: value }
  // 換月份／年份時，日超過那個月的天數就改成月底（例如 3/31 換成 2 月 → 2/28）
  next.d = Math.min(next.d, daysIn(next.y, next.m))
  let start = side === 'start' ? fmt(next) : fmt(parts.value.start)
  let end = side === 'end' ? fmt(next) : fmt(parts.value.end)
  // 開始晚於結束時，把另一邊拉過來，避免查不到資料
  if (start > end) {
    if (side === 'start') end = start
    else start = end
  }
  const range = [start, end]
  emit('update:modelValue', range)
  emit('change', range)
}
</script>

<style scoped>
.drs {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.drs__row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.drs__label {
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.drs--inline { flex-direction: row; flex-wrap: wrap; align-items: center; gap: 6px; }
.drs__year { width: 100px; }
.drs__md { width: 80px; }
</style>
