<template>
  <div>
    <AdminNav />
    <div class="page-container">
      <h2>帳號管理</h2>
      <p class="hint">
        管理員：全部功能；後台人員：除營收報表外的後台功能；員工：只能登入查看總班表。
      </p>

      <div class="header-row">
        <el-button type="primary" @click="openDialog">新增帳號</el-button>
      </div>

      <el-table :data="accounts" v-loading="loading" empty-text="尚無帳號">
        <el-table-column prop="username" label="帳號" />
        <el-table-column label="角色" width="120">
          <template #default="{ row }">{{ ROLE_LABEL[row.role] || row.role }}</template>
        </el-table-column>
        <el-table-column label="狀態" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '啟用' : '已停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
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
            <el-input v-model="form.password" type="password" show-password placeholder="至少 8 碼，含大小寫英文與數字" />
            <!-- 邊打邊打勾，不用等送出才知道哪一條沒符合 -->
            <ul class="pw-rules">
              <li v-for="r in PASSWORD_RULES" :key="r.text" :class="{ ok: r.test(form.password) }">
                {{ r.test(form.password) ? '✓' : '・' }} {{ r.text }}
              </li>
            </ul>
          </el-form-item>
          <el-form-item label="角色" prop="role">
            <el-select v-model="form.role" style="width: 100%">
              <el-option v-for="(label, value) in ROLE_LABEL" :key="value" :label="label" :value="value" />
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
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminNav from '@/components/AdminNav.vue'
import { listAccounts, createAccount, updateAccountStatus } from '@/api/account'
import { useAdminAuthStore } from '@/store/auth'

const ROLE_LABEL = { ADMIN: '管理員', STAFF: '後台人員', EMPLOYEE: '員工' }

const authStore = useAdminAuthStore()
const accounts = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const formRef = ref(null)
const form = reactive({ username: '', password: '', role: 'EMPLOYEE' })

// 和後端 RegexConstants.ADMIN_PASSWORD_REGEX 相同
const PASSWORD_REGEX = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)[A-Za-z\d@$!%*#?&]{8,}$/
const PASSWORD_RULES = [
  { text: '至少 8 碼', test: (v) => v.length >= 8 },
  { text: '包含大寫英文字母（A~Z）', test: (v) => /[A-Z]/.test(v) },
  { text: '包含小寫英文字母（a~z）', test: (v) => /[a-z]/.test(v) },
  { text: '包含數字（0~9）', test: (v) => /\d/.test(v) },
  { text: '只能用英文、數字與符號 @$!%*#?&（不能有空白或中文）', test: (v) => /^[A-Za-z\d@$!%*#?&]+$/.test(v) }
]

const rules = {
  username: [{ required: true, min: 3, max: 50, message: '帳號需為 3~50 字', trigger: 'blur' }],
  password: [
    { required: true, message: '請輸入密碼', trigger: 'blur' },
    { pattern: PASSWORD_REGEX, message: '密碼不符合下方規則', trigger: 'blur' }
  ],
  role: [{ required: true, message: '請選擇角色', trigger: 'change' }]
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
  Object.assign(form, { username: '', password: '', role: 'EMPLOYEE' })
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
  await ElMessageBox.confirm(`確定要${next === 1 ? '啟用' : '停用'}帳號「${row.username}」嗎？`, '確認', { type: 'warning' })
  await updateAccountStatus(row.id, next)
  ElMessage.success('已更新')
  await fetchAccounts()
}

onMounted(fetchAccounts)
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
.pw-rules {
  margin: 4px 0 0;
  padding: 0;
  list-style: none;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}
.pw-rules .ok { color: var(--el-color-success); }
</style>
