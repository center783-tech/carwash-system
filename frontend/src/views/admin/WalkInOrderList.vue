<template>
  <div>
  <AdminNav />
  <div class="page-container">
    <h2>現場訂單</h2>

    <div class="filter-panel">
      <div class="filter-row">
        <span class="filter-label">快速選擇</span>
        <el-radio-group v-model="quickRange" @change="onQuickChange">
          <el-radio-button value="today">今天</el-radio-button>
          <el-radio-button value="week">近 7 天</el-radio-button>
          <el-radio-button value="month">本月</el-radio-button>
        </el-radio-group>
      </div>
      <div class="filter-row">
        <span class="filter-label">自訂日期</span>
        <el-date-picker
            v-model="dateRange"
            type="daterange"
            unlink-panels
            range-separator="至"
            start-placeholder="開始日期"
            end-placeholder="結束日期"
            value-format="YYYY-MM-DD"
            :editable="false"
            :clearable="false"
            @change="onCustomChange"
        />
      </div>
      <div class="filter-row">
        <span class="filter-label">搜尋</span>
        <el-input v-model="keyword" placeholder="車牌、電話、服務、員工" clearable style="max-width: 280px" />
      </div>
    </div>

    <div class="summary">
      <div class="summary__item"><span>訂單數</span><strong>{{ rows.length }}</strong></div>
      <div class="summary__item"><span>已收款</span><strong>{{ paidCount }}</strong></div>
      <div class="summary__item"><span>實收現金</span><strong>NT$ {{ paidTotal.toLocaleString() }}</strong></div>
    </div>

    <el-table :data="rows" v-loading="loading" class="desktop-only" :default-sort="{ prop: 'orderDate', order: 'descending' }">
      <el-table-column label="編號" width="80">
        <template #default="{ row }"><span class="order-no">W{{ row.id }}</span></template>
      </el-table-column>
      <el-table-column prop="orderDate" label="日期" width="120" sortable />
      <el-table-column label="時間" width="80">
        <template #default="{ row }">{{ row.orderTime?.slice(0, 5) }}</template>
      </el-table-column>
      <el-table-column prop="plateNumber" label="車牌" sortable />
      <el-table-column prop="phone" label="電話" />
      <el-table-column prop="serviceName" label="服務項目" min-width="140" />
      <el-table-column label="負責員工">
        <template #default="{ row }">{{ row.employeeName || '—' }}</template>
      </el-table-column>
      <el-table-column label="原價" align="right">
        <template #default="{ row }">{{ row.originalAmount }}</template>
      </el-table-column>
      <el-table-column label="折扣" align="right">
        <template #default="{ row }">{{ row.discountAmount > 0 ? '-' + row.discountAmount : '—' }}</template>
      </el-table-column>
      <el-table-column label="實收" align="right" sortable :sort-method="(a, b) => (a.paidAmount ?? 0) - (b.paidAmount ?? 0)">
        <template #default="{ row }">
          <strong v-if="row.paidAmount != null">{{ row.paidAmount }}</strong>
          <span v-else class="muted">應收 {{ row.payableAmount }}</span>
        </template>
      </el-table-column>
      <el-table-column label="狀態">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="付款">
        <template #default="{ row }">
          <el-tag :type="row.paidAt ? 'success' : 'info'">{{ row.paidAt ? '已收現金' : '未付款' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="operatorName" label="操作人">
        <template #default="{ row }">{{ row.operatorName || '—' }}</template>
      </el-table-column>
    </el-table>

    <!-- 手機版：精簡卡片 -->
    <div class="mobile-only" v-loading="loading">
      <div v-for="row in rows" :key="row.id" class="rcard">
        <div class="rcard-head">
          <span class="order-no">W{{ row.id }}</span>
          <span class="rcard-time">{{ row.orderDate.slice(5) }} {{ row.orderTime?.slice(0, 5) }}</span>
          <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
        </div>
        <div class="rcard-main">{{ row.plateNumber }}・{{ row.serviceName }}</div>
        <div class="rcard-sub">
          <template v-if="row.paidAmount != null">實收 NT$ {{ row.paidAmount }}（現金）</template>
          <template v-else>未付款・應收 NT$ {{ row.payableAmount }}</template>
          <template v-if="row.discountAmount > 0">・折扣 {{ row.discountAmount }}</template>
        </div>
        <div class="rcard-sub">
          員工：{{ row.employeeName || '—' }}・操作人：{{ row.operatorName || '—' }}
          <template v-if="row.phone">・{{ row.phone }}</template>
        </div>
      </div>
    </div>

    <el-empty v-if="!loading && rows.length === 0" description="這段期間沒有現場訂單" />
  </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import AdminNav from '@/components/AdminNav.vue'
import { listWalkInOrders } from '@/api/admin'

const loading = ref(false)
const all = ref([])
const keyword = ref('')
const quickRange = ref('today')
const dateRange = ref([])

const pad = (n) => String(n).padStart(2, '0')
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

function quickDates(key) {
  const today = new Date()
  if (key === 'week') {
    const start = new Date(today)
    start.setDate(today.getDate() - 6)
    return [fmt(start), fmt(today)]
  }
  if (key === 'month') {
    return [fmt(new Date(today.getFullYear(), today.getMonth(), 1)), fmt(today)]
  }
  return [fmt(today), fmt(today)]
}

const statusMap = {
  CHECKED_IN: ['已報到', 'warning'],
  IN_PROGRESS: ['施工中', 'primary'],
  COMPLETED: ['已完成', 'success']
}
const statusText = (s) => statusMap[s]?.[0] || s
const statusTagType = (s) => statusMap[s]?.[1] || 'info'

// 每個關鍵字（空白隔開）都要出現在這筆訂單的任一欄位
const rows = computed(() => {
  const words = keyword.value.trim().toLowerCase().split(/\s+/).filter(Boolean)
  if (!words.length) return all.value
  return all.value.filter((r) => {
    const text = [r.plateNumber, r.phone, r.serviceName, r.employeeName, r.operatorName, statusText(r.status)]
      .filter(Boolean).join(' ').toLowerCase()
    return words.every((w) => text.includes(w))
  })
})
const paidRows = computed(() => rows.value.filter((r) => r.paidAt))
const paidCount = computed(() => paidRows.value.length)
const paidTotal = computed(() => paidRows.value.reduce((sum, r) => sum + Number(r.paidAmount || 0), 0))

async function fetchData() {
  const [start, end] = dateRange.value
  loading.value = true
  try {
    all.value = await listWalkInOrders(start, end)
  } catch {
    all.value = []
    ElMessage.error('載入現場訂單失敗')
  } finally {
    loading.value = false
  }
}

function onQuickChange(key) {
  dateRange.value = quickDates(key)
  fetchData()
}

function onCustomChange() {
  quickRange.value = ''
  fetchData()
}

onMounted(() => {
  dateRange.value = quickDates('today')
  fetchData()
})
</script>

<style scoped>
.page-container {
  max-width: 1200px;
  margin: 24px auto;
  padding: 0 16px;
}
.filter-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 8px 0 16px;
}
.filter-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.filter-label {
  width: 64px;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.summary {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}
.summary__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 120px;
  padding: 10px 16px;
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.summary__item span {
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.summary__item strong {
  font-size: 20px;
}
.order-no {
  font-weight: 600;
  color: var(--rinse-deep);
}
.muted {
  color: var(--ink-text-secondary);
}
.mobile-only { display: none; }
.rcard {
  padding: 10px 12px;
  margin-bottom: 8px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.rcard-head { display: flex; align-items: center; gap: 8px; }
.rcard-time { flex: 1; font-size: 13px; color: var(--ink-text-secondary); }
.rcard-main { margin-top: 6px; font-size: 15px; font-weight: 500; }
.rcard-sub { margin-top: 2px; font-size: 12px; color: var(--ink-text-secondary); }
@media (max-width: 768px) {
  .desktop-only { display: none; }
  .mobile-only { display: block; }
  .page-container { margin: 12px auto; }
  .filter-label { width: auto; }
}
</style>
