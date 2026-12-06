<template>
  <div>
    <AdminNav />
    <div class="page-container">
      <div class="header-row">
        <h2>分店管理</h2>
        <el-button type="primary" @click="openDialog()">新增分店</el-button>
      </div>
      <p class="hint">
        每間分店的會員、服務項目與價格、員工、車位、休息日、優惠券、評價都各自獨立。
        新增分店後，到「帳號管理」建立店長帳號；到「服務項目」選到該分店，可以從其他分店複製服務項目。
      </p>

      <el-table :data="branches" v-loading="loading" empty-text="尚無分店">
        <el-table-column prop="name" label="名稱" min-width="120" />
        <el-table-column prop="code" label="代碼" width="110" />
        <el-table-column prop="address" label="地址" min-width="160" />
        <el-table-column prop="phone" label="電話" width="130" />
        <el-table-column prop="sortOrder" label="排序" width="70" />
        <el-table-column label="狀態" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '營業中' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDialog(row)">編輯</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-dialog v-model="dialogVisible" :title="editing ? '編輯分店' : '新增分店'" width="min(480px, 94vw)">
        <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
          <el-form-item label="名稱" prop="name">
            <el-input v-model="form.name" maxlength="50" />
          </el-form-item>
          <el-form-item label="代碼" prop="code">
            <el-input v-model="form.code" :disabled="!!editing" maxlength="30" placeholder="例如 xinyi" />
            <p class="field-rule">小寫英文、數字、連字號，2~30 字；建立後不能修改。</p>
          </el-form-item>
          <el-form-item label="地址" prop="address">
            <el-input v-model="form.address" maxlength="200" />
          </el-form-item>
          <el-form-item label="電話" prop="phone">
            <el-input v-model="form.phone" maxlength="20" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="form.sortOrder" :min="0" :max="999" />
          </el-form-item>
          <el-form-item label="營業中">
            <el-switch v-model="form.open" :disabled="editing?.id === 1" />
            <p v-if="editing?.id === 1" class="field-rule">總店不能停用。</p>
            <p v-else class="field-rule">停用後會員看不到這間分店，也不能預約；既有資料不受影響。</p>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">儲存</el-button>
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import AdminNav from '@/components/AdminNav.vue'
import { listAllBranches, createBranch, updateBranch } from '@/api/branch'

const branches = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const editing = ref(null)
const formRef = ref(null)
const form = reactive({ name: '', code: '', address: '', phone: '', sortOrder: 0, open: true })

const rules = {
  name: [{ required: true, message: '請輸入分店名稱', trigger: 'blur' }],
  code: [{ required: true, pattern: /^[a-z0-9-]{2,30}$/, message: '小寫英文、數字、連字號，2~30 字', trigger: 'blur' }]
}

async function fetchBranches() {
  loading.value = true
  try {
    branches.value = await listAllBranches()
  } finally {
    loading.value = false
  }
}

function openDialog(row = null) {
  editing.value = row
  Object.assign(form, row
    ? { name: row.name, code: row.code, address: row.address || '', phone: row.phone || '', sortOrder: row.sortOrder ?? 0, open: row.status === 1 }
    : { name: '', code: '', address: '', phone: '', sortOrder: branches.value.length, open: true })
  dialogVisible.value = true
}

async function handleSave() {
  await formRef.value.validate()
  saving.value = true
  try {
    const data = {
      name: form.name.trim(),
      code: form.code,
      address: form.address.trim() || null,
      phone: form.phone.trim() || null,
      sortOrder: form.sortOrder,
      status: form.open ? 1 : 0
    }
    if (editing.value) await updateBranch(editing.value.id, data)
    else await createBranch(data)
    ElMessage.success('已儲存')
    dialogVisible.value = false
    await fetchBranches()
  } finally {
    saving.value = false
  }
}

onMounted(fetchBranches)
</script>

<style scoped>
.page-container {
  max-width: 900px;
  margin: 24px auto;
  padding: 0 16px;
}
.header-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.hint {
  margin: 4px 0 16px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.field-rule {
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
</style>
