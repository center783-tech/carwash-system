<template>
  <div>
  <AdminNav />
  <div class="page-container">
    <h2>休息日管理</h2>
    <p class="hint">
      在日曆上一次點選多天，按「標註為休息日」就會生效，會員預約時這些日子不能選。備註可以之後在下方清單再補。
    </p>

    <div class="add-row">
      <el-date-picker
          v-model="selectedDates"
          type="dates"
          placeholder="點選多個休息日"
          value-format="YYYY-MM-DD"
          :editable="false"
          :disabled-date="isUnavailable"
          style="width: 360px"
      />
      <el-button type="primary" :disabled="!selectedDates.length" :loading="saving" @click="handleAdd">
        標註為休息日（{{ selectedDates.length }} 天）
      </el-button>
    </div>

    <el-table :data="dates" v-loading="loading" empty-text="目前沒有設定休息日">
      <el-table-column prop="closedDate" label="日期" width="140" />
      <el-table-column label="備註">
        <template #default="{ row }">
          <el-input
              v-model="row.reason"
              placeholder="需要備註再輸入（例如：國定假日）"
              maxlength="100"
              @blur="saveReason(row)"
              @keyup.enter="$event.target.blur()"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button link type="danger" @click="handleDelete(row)">取消休息</el-button>
        </template>
      </el-table-column>
    </el-table>

    <h2 class="section-title">班別設定</h2>
    <p class="hint">
      營業班別：上午班 08:00–12:00、下午班 13:00–17:00（平常營業），晚班 19:00–22:00（平常不營業）。
      選好日期與班別，可以讓那天的上午班／下午班休息，或加開晚班。服務必須整段做完在同一個班別內，
      所以不會跨午休，晚班只有 3 小時，更耗時的服務在晚班不會開放。
    </p>

    <div class="add-row">
      <el-date-picker
          v-model="sessionDates"
          type="dates"
          placeholder="點選多個日期"
          value-format="YYYY-MM-DD"
          :editable="false"
          :disabled-date="isPast"
          style="width: 360px"
      />
      <el-radio-group v-model="sessionPeriod" @change="onPeriodChange">
        <el-radio-button v-for="p in PERIODS" :key="p.key" :value="p.key">{{ p.label }}</el-radio-button>
      </el-radio-group>
      <el-radio-group v-model="sessionOpen">
        <el-radio-button :value="false">休息</el-radio-button>
        <el-radio-button :value="true">營業</el-radio-button>
      </el-radio-group>
      <el-button type="primary" :disabled="!sessionDates.length" :loading="sessionSaving" @click="handleSaveSessions">
        設定{{ periodLabel(sessionPeriod) }}{{ sessionOpen ? '營業' : '休息' }}（{{ sessionDates.length }} 天）
      </el-button>
    </div>

    <el-table :data="overrides" v-loading="sessionLoading" empty-text="目前沒有特別設定，全部依平常班別（上午班、下午班營業，晚班不營業）">
      <el-table-column prop="overrideDate" label="日期" width="140" />
      <el-table-column label="班別" width="160">
        <template #default="{ row }">{{ periodLabel(row.period) }}（{{ periodTime(row.period) }}）</template>
      </el-table-column>
      <el-table-column label="當天設定">
        <template #default="{ row }">
          <el-tag :type="row.open ? 'success' : 'info'">{{ row.open ? '加開營業' : '休息' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button link type="danger" @click="handleDeleteSession(row)">恢復平常</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminNav from '@/components/AdminNav.vue'
import {
  listClosedDates, createClosedDates, updateClosedDateReason, deleteClosedDate,
  listSessionOverrides, saveSessionOverrides, deleteSessionOverride
} from '@/api/zone'

const dates = ref([])
const loading = ref(false)
const saving = ref(false)
const selectedDates = ref([])
// 記住每筆已儲存的備註，失焦時內容沒變就不用重打 API
const savedReasons = new Map()

function toDateString(date) {
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${m}-${d}`
}

// 過去的日期、已經是休息日的日期不用再選
function isUnavailable(date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date < today || dates.value.some((c) => c.closedDate === toDateString(date))
}

async function fetchDates() {
  loading.value = true
  try {
    dates.value = await listClosedDates()
    savedReasons.clear()
    dates.value.forEach((c) => savedReasons.set(c.id, c.reason || ''))
  } finally {
    loading.value = false
  }
}

async function handleAdd() {
  saving.value = true
  try {
    await createClosedDates(selectedDates.value)
    ElMessage.success('已標註為休息日')
    selectedDates.value = []
    await fetchDates()
  } finally {
    saving.value = false
  }
}

async function saveReason(row) {
  const reason = (row.reason || '').trim()
  if (reason === savedReasons.get(row.id)) return
  await updateClosedDateReason(row.id, reason)
  savedReasons.set(row.id, reason)
  ElMessage.success('備註已更新')
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`確定取消 ${row.closedDate} 的休息日嗎？`, '取消休息日', { type: 'warning' })
  await deleteClosedDate(row.id)
  ElMessage.success('已取消休息日')
  fetchDates()
}

// ------- 班別設定 -------
const PERIODS = [
  { key: 'MORNING', label: '上午班', time: '08:00–12:00', defaultOpen: true },
  { key: 'AFTERNOON', label: '下午班', time: '13:00–17:00', defaultOpen: true },
  { key: 'EVENING', label: '晚班', time: '19:00–22:00', defaultOpen: false }
]
const periodLabel = (key) => PERIODS.find((p) => p.key === key)?.label
const periodTime = (key) => PERIODS.find((p) => p.key === key)?.time

const overrides = ref([])
const sessionLoading = ref(false)
const sessionSaving = ref(false)
const sessionDates = ref([])
const sessionPeriod = ref('MORNING')
const sessionOpen = ref(false)

// 切換班別時帶入最常用的動作：上午班/下午班 → 休息，晚班 → 營業（加開）
function onPeriodChange(key) {
  sessionOpen.value = !PERIODS.find((p) => p.key === key).defaultOpen
}

function isPast(date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date < today
}

async function fetchOverrides() {
  sessionLoading.value = true
  try {
    overrides.value = await listSessionOverrides()
  } finally {
    sessionLoading.value = false
  }
}

async function handleSaveSessions() {
  sessionSaving.value = true
  try {
    await saveSessionOverrides(sessionDates.value, sessionPeriod.value, sessionOpen.value)
    ElMessage.success('班別設定完成')
    sessionDates.value = []
    await fetchOverrides()
  } finally {
    sessionSaving.value = false
  }
}

async function handleDeleteSession(row) {
  await ElMessageBox.confirm(`確定讓 ${row.overrideDate} 的${periodLabel(row.period)}恢復平常設定嗎？`, '恢復平常', { type: 'warning' })
  await deleteSessionOverride(row.id)
  ElMessage.success('已恢復平常設定')
  fetchOverrides()
}

onMounted(() => {
  fetchDates()
  fetchOverrides()
})
</script>

<style scoped>
.page-container {
  max-width: 800px;
  margin: 24px auto;
  padding: 0 16px;
}
.hint {
  margin: 4px 0 16px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.section-title {
  margin-top: 32px;
}
.add-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
</style>
