<template>
  <div class="page-container">
    <div class="header-row">
      <h2>我的車輛</h2>
      <el-button type="primary" @click="openDialog()">新增車輛</el-button>
    </div>

    <el-table :data="vehicles" v-loading="loading">
      <el-table-column prop="plateNumber" label="車牌" />
      <el-table-column prop="brand" label="廠牌" />
      <el-table-column prop="model" label="車型" />
      <el-table-column prop="color" label="顏色" />
      <el-table-column label="操作">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDialog(row)">編輯</el-button>
          <el-button link type="danger" @click="handleDelete(row.id)">刪除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <VehicleFormDialog v-model="dialogVisible" :vehicle="editingVehicle" @saved="fetchVehicles" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { listVehicles, deleteVehicle } from '@/api/member'
import { useAuthStore } from '@/store/auth'
import VehicleFormDialog from '@/components/VehicleFormDialog.vue'

const authStore = useAuthStore()
const vehicles = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editingVehicle = ref(null)

async function fetchVehicles() {
  loading.value = true
  try {
    vehicles.value = await listVehicles(authStore.userId)
  } finally {
    loading.value = false
  }
}

function openDialog(row) {
  editingVehicle.value = row || null
  dialogVisible.value = true
}

async function handleDelete(vehicleId) {
  try {
    await ElMessageBox.confirm('確定要刪除這輛車嗎？', '刪除車輛', { type: 'warning', confirmButtonType: 'danger' })
  } catch {
    return
  }
  await deleteVehicle(authStore.userId, vehicleId)
  ElMessage.success('已刪除')
  fetchVehicles()
}

onMounted(fetchVehicles)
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
}
</style>
