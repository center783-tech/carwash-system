<template>
  <div>
  <AdminNav />
  <div class="page-container">
    <div class="header-row">
      <h2>優惠券管理</h2>
      <el-button type="primary" @click="dialogVisible = true">新增優惠券</el-button>
    </div>

    <el-table :data="coupons" v-loading="loading">
      <el-table-column prop="code" label="代碼" />
      <el-table-column label="折扣">
        <template #default="{ row }">{{ discountText(row) }}</template>
      </el-table-column>
      <el-table-column label="最低消費">
        <template #default="{ row }">
          {{ row.minAmount > 0 ? formatMoney(row.minAmount) : '沒有最低消費' }}
        </template>
      </el-table-column>
      <el-table-column prop="startDate" label="生效日" />
      <el-table-column prop="endDate" label="到期日" />
      <el-table-column label="操作">
        <template #default="{ row }">
          <el-button link type="primary" @click="openIssueDialog(row)">發放給會員</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新增優惠券 -->
    <el-dialog v-model="dialogVisible" title="新增優惠券">
      <el-form :model="form" label-width="100px">
        <el-form-item label="代碼"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="折扣類型">
          <el-select v-model="form.discountType">
            <el-option label="折金額（例如折 NT$100）" value="FIXED" />
            <el-option label="打折（例如 9 折）" value="PERCENTAGE" />
          </el-select>
        </el-form-item>
        <el-form-item :label="isPercent ? '打幾折' : '折多少錢'">
          <el-input-number v-model="form.discountValue" :min="0" :max="isPercent ? 100 : undefined" aria-describedby="discount-hint" />
          <div id="discount-hint" class="hint discount-hint">
            {{ isPercent ? '輸入 90 代表 9 折，輸入 85 代表 85 折。' : '輸入要折的金額，例如 100 代表折 NT$100。' }}
            <strong v-if="form.discountValue > 0">會員會看到：{{ discountText(form) }}</strong>
          </div>
        </el-form-item>
        <el-form-item label="最低消費"><el-input-number v-model="form.minAmount" :min="0" /></el-form-item>
        <el-form-item label="生效日期"><el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" :editable="false" /></el-form-item>
        <el-form-item label="到期日期"><el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" :editable="false" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleCreate">儲存</el-button>
      </template>
    </el-dialog>

    <!-- 發放給會員：先列出 10 筆，點選後一次發放 -->
    <el-dialog v-model="issueDialogVisible" title="發放給會員" width="640px">
      <p v-if="issuingCoupon" class="issuing">
        正在發放 <strong>{{ issuingCoupon.code }}</strong>
        <strong class="issuing__value">{{ discountText(issuingCoupon) }}</strong>
        <span class="issuing__terms">{{ minAmountText(issuingCoupon) }}・到 {{ formatDate(issuingCoupon.endDate) }}</span>
      </p>
      <el-input
          v-model="keyword"
          placeholder="搜尋姓名、電話、Email"
          clearable
          @keyup.enter="searchMembers"
          @clear="searchMembers"
      >
        <template #append><el-button @click="searchMembers">搜尋</el-button></template>
      </el-input>

      <div v-loading="membersLoading" class="member-list">
        <button
            v-for="m in members"
            :key="m.id"
            type="button"
            class="member-row"
            :class="{ 'member-row--on': selected.has(m.id) }"
            :aria-pressed="selected.has(m.id)"
            @click="toggleMember(m)"
        >
          <div class="member-row__info">
            <strong>{{ m.realName || m.username }}</strong>
            <span>{{ m.phone || '—' }}</span>
            <span>{{ m.email || '—' }}</span>
          </div>
        </button>
        <p v-if="!membersLoading && members.length === 0" class="hint">找不到符合的會員</p>
      </div>

      <div class="member-more">
        <span class="hint">已載入 {{ members.length }} / {{ memberTotal }} 位</span>
        <el-button v-if="members.length < memberTotal" :loading="membersLoading" @click="loadMore">載入更多 10 筆</el-button>
      </div>

      <template #footer>
        <span class="footer-hint">已勾選 {{ selected.size }} 位，發放後會寄通知信</span>
        <el-button @click="issueDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="issuing" :disabled="selected.size === 0" @click="handleIssue">
          發放（{{ selected.size }}）
        </el-button>
      </template>
    </el-dialog>
  </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import AdminNav from '@/components/AdminNav.vue'
import { listActiveCoupons, createCoupon, listMembersForAdmin, issueCouponToMembers } from '@/api/coupon'
import { discountText, formatDate, formatMoney, minAmountText } from '@/utils/coupon'

const coupons = ref([])
const loading = ref(false)
const saving = ref(false)
const issuing = ref(false)
const dialogVisible = ref(false)
const issueDialogVisible = ref(false)
const issuingCoupon = ref(null)
const keyword = ref('')
const members = ref([])
const memberTotal = ref(0)
const membersLoading = ref(false)
const selected = reactive(new Set())
let memberPage = 0
let memberSeq = 0

const form = reactive({
  code: '', discountType: 'FIXED', discountValue: 0, minAmount: 0, startDate: null, endDate: null
})

const isPercent = computed(() => form.discountType === 'PERCENTAGE')

async function fetchCoupons() {
  loading.value = true
  try {
    coupons.value = await listActiveCoupons()
  } finally {
    loading.value = false
  }
}

async function handleCreate() {
  saving.value = true
  try {
    await createCoupon({ ...form })
    ElMessage.success('優惠券建立成功')
    dialogVisible.value = false
    fetchCoupons()
  } finally {
    saving.value = false
  }
}

function openIssueDialog(row) {
  issuingCoupon.value = row
  keyword.value = ''
  selected.clear()
  issueDialogVisible.value = true
  searchMembers()
}

// 先撈 10 筆，要更多再按「載入更多」；勾選的會員跨頁保留
const PAGE_SIZE = 10
async function fetchMembers(page) {
  membersLoading.value = true
  const seq = ++memberSeq
  try {
    const result = await listMembersForAdmin({ keyword: keyword.value, page, size: PAGE_SIZE })
    if (seq !== memberSeq) return
    members.value = page === 0 ? result.content : [...members.value, ...result.content]
    memberPage = page
    memberTotal.value = result.totalElements
  } finally {
    if (seq === memberSeq) membersLoading.value = false
  }
}
function searchMembers() {
  members.value = []
  memberTotal.value = 0
  return fetchMembers(0)
}
function loadMore() {
  return fetchMembers(memberPage + 1)
}

function toggleMember(m) {
  if (selected.has(m.id)) selected.delete(m.id)
  else selected.add(m.id)
}

async function handleIssue() {
  issuing.value = true
  try {
    const result = await issueCouponToMembers(issuingCoupon.value.id, [...selected])
    if (result.emailFailed === 0) {
      ElMessage.success(`已發放給 ${result.issued} 位會員，並寄送通知信`)
    } else {
      ElMessage.warning(`已發放給 ${result.issued} 位會員，其中 ${result.emailFailed} 位通知信寄送失敗，請另行通知`)
    }
    issueDialogVisible.value = false
  } finally {
    issuing.value = false
  }
}

onMounted(fetchCoupons)
</script>

<style scoped>
.page-container {
  max-width: 1000px;
  margin: 24px auto;
  padding: 0 16px;
}
.header-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.el-button {
  min-height: 44px;
}
.issuing {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 10px;
  margin: 0 0 12px;
  padding: 10px 12px;
  background: var(--paper);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  overflow-wrap: anywhere;
}
.issuing__value {
  font-size: 18px;
  color: var(--rinse-deep);
}
.issuing__terms {
  font-size: 13px;
  color: var(--el-color-info);
}
.member-list {
  margin-top: 12px;
  min-height: 80px;
  max-height: 50vh;
  overflow-y: auto;
}
.member-row {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 10px 12px;
  margin-bottom: 8px;
  cursor: pointer;
  font: inherit;
  text-align: left;
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  background: var(--surface, #fff);
}
/* 選取狀態只用邊框與背景表示（不顯示打勾） */
.member-row--on {
  --ink-text-secondary: var(--el-color-info); /* 底色變深，小灰字跟著加深才看得清楚 */
  border-color: var(--rinse);
  background: var(--el-color-primary-light-9);
  box-shadow: inset 0 0 0 1px var(--rinse);
}
.member-row__info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  font-size: 13px;
  color: var(--ink-text-secondary);
  word-break: break-all;
}
.member-row__info strong {
  font-size: 15px;
  color: var(--ink);
}
.member-more {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}
.footer-hint {
  margin-right: 12px;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.hint.discount-hint {
  width: 100%;
  color: var(--el-color-info);
  margin-top: 4px;
  line-height: 1.6;
}
.discount-hint strong {
  color: var(--ink);
}
.hint {
  display: block;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
