<template>
  <div>
    <AdminNav />
    <div class="page-container">
      <h2>帳號管理</h2>
      <p class="hint">
        管理員（總部）：全部功能、可看全部分店；店長：只管自己分店，含營收報表與帳號；後台人員：自己分店、除營收報表外的後台功能；員工：只能登入查看總班表。
      </p>

      <div class="header-row">
        <el-button type="primary" @click="openDialog">新增帳號</el-button>
      </div>

      <el-table :data="accounts" v-loading="loading" empty-text="尚無帳號">
        <el-table-column prop="username" label="帳號" />
        <el-table-column label="角色" width="120">
          <template #default="{ row }">{{ ROLE_LABEL[row.role] || row.role }}</template>
        </el-table-column>
        <el-table-column label="分店" width="110">
          <template #default="{ row }">{{ row.branchId ? branchName(row.branchId) : '總部' }}</template>
        </el-table-column>
        <el-table-column label="狀態" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '啟用' : '已停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="兩步驟驗證" width="110">
          <template #default="{ row }">
            <el-tag :type="row.totpEnabled ? 'success' : 'info'">{{ row.totpEnabled ? '已啟用' : '未啟用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190">
          <template #default="{ row }">
            <el-button
                v-if="authStore.isHeadquarters && row.totpEnabled && row.id !== Number(authStore.userId)"
                link
                type="warning"
                @click="resetTotp(row)"
            >
              重置驗證
            </el-button>
            <el-button
                v-if="row.id !== Number(authStore.userId)"
                link
                :type="row.status === 1 ? 'danger' : 'success'"
                @click="toggleStatus(row)"
            >
              {{ row.status === 1 ? '停用' : '啟用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-dialog v-model="dialogVisible" title="新增帳號">
        <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
          <el-form-item label="帳號" prop="username">
            <el-input v-model="form.username" maxlength="50" placeholder="3~50 字" />
            <p class="field-rule">3~50 字，不能和現有帳號重複；登入時要輸入完全一樣的帳號。</p>
          </el-form-item>
          <el-form-item label="密碼" prop="password">
            <el-input v-model="form.password" type="password" show-password :placeholder="PASSWORD_PLACEHOLDER" />
            <PasswordRules :password="form.password" />
          </el-form-item>
          <el-form-item label="角色" prop="role">
            <el-select v-model="form.role" style="width: 100%">
              <el-option v-for="(label, value) in roleOptions" :key="value" :label="label" :value="value" />
            </el-select>
          </el-form-item>
          <!-- 店長建立帳號時固定是自己的分店，不用選 -->
          <el-form-item v-if="authStore.isHeadquarters" label="分店" prop="branchId">
            <el-select v-model="form.branchId" placeholder="請選擇分店" style="width: 100%">
              <el-option v-for="b in branches" :key="b.id" :label="b.name" :value="b.id" />
            </el-select>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">建立</el-button>
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import AdminNav from '@/components/AdminNav.vue'
import { listAccounts, createAccount, updateAccountStatus } from '@/api/account'
import { resetAccountTotp } from '@/api/totp'
import { listAllBranches, listBranches } from '@/api/branch'
import { useAdminAuthStore } from '@/store/auth'
import PasswordRules from '@/components/PasswordRules.vue'
import { getAdminBranchId } from '@/utils/branchContext'
import { PASSWORD_REGEX, PASSWORD_PLACEHOLDER } from '@/utils/password'

const ROLE_LABEL = { ADMIN: '管理員（總部）', MANAGER: '店長', STAFF: '後台人員', EMPLOYEE: '員工' }

const authStore = useAdminAuthStore()
const accounts = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const formRef = ref(null)
const branches = ref([])
const form = reactive({ username: '', password: '', role: 'EMPLOYEE', branchId: null })

// 店長只能建立後台人員與員工；總部可再建立店長；總部管理員不開放從後台建立
const roleOptions = computed(() => {
  const { MANAGER, STAFF, EMPLOYEE } = ROLE_LABEL
  return authStore.isHeadquarters ? { MANAGER, STAFF, EMPLOYEE } : { STAFF, EMPLOYEE }
})

function branchName(id) {
  return branches.value.find((b) => b.id === id)?.name || `分店 ${id}`
}

const rules = {
  username: [{ required: true, min: 3, max: 50, message: '帳號需為 3~50 字', trigger: 'blur' }],
  password: [
    { required: true, message: '請輸入密碼', trigger: 'blur' },
    { pattern: PASSWORD_REGEX, message: '密碼不符合下方規則', trigger: 'blur' }
  ],
  role: [{ required: true, message: '請選擇角色', trigger: 'change' }],
  branchId: [{ required: true, message: '請選擇分店', trigger: 'change' }]
}

async function fetchAccounts() {
  loading.value = true
  try {
    accounts.value = await listAccounts()
  } finally {
    loading.value = false
  }
}

function openDialog() {
  // 總部在上方切到某間分店時，預設就是那間
  Object.assign(form, { username: '', password: '', role: 'EMPLOYEE', branchId: getAdminBranchId() })
  dialogVisible.value = true
}

async function handleSave() {
  await formRef.value.validate()
  saving.value = true
  try {
    await createAccount({ ...form })
    ElMessage.success('帳號建立成功')
    dialogVisible.value = false
    await fetchAccounts()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  await ElMessageBox.confirm(`確定要${next === 1 ? '啟用' : '停用'}帳號「${row.username}」嗎？`, '確認', { type: 'warning', confirmButtonType: next === 1 ? 'primary' : 'danger' })
  await updateAccountStatus(row.id, next)
  ElMessage.success('已更新')
  await fetchAccounts()
}

async function resetTotp(row) {
  await ElMessageBox.confirm(
    `確定要重置帳號「${row.username}」的兩步驟驗證嗎？重置後對方只用帳密就能登入，需要重新設定。請先確認是本人手機遺失。`,
    '重置兩步驟驗證', { type: 'warning', confirmButtonType: 'danger' })
  await resetAccountTotp(row.id)
  ElMessage.success('已重置')
  await fetchAccounts()
}

onMounted(async () => {
  try {
    branches.value = authStore.isHeadquarters ? await listAllBranches() : await listBranches()
  } catch {
    // 取不到分店名稱時列表改顯示分店編號
  }
  await fetchAccounts()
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
.header-row {
  margin-bottom: 12px;
}
.field-rule {
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
</style>
