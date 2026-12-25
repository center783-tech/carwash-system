<template>
  <el-dialog v-model="visible" :title="vehicle ? '編輯車輛' : '新增車輛'" width="min(520px, 94vw)" @open="onOpen">
    <!-- 欄位名稱只放在框裡，四個欄位同一種樣式 -->
    <el-form ref="formRef" :model="form" :rules="rules">
      <el-form-item>
        <el-radio-group v-model="plateType" class="plate-type" aria-label="車牌格式" @change="onPlateTypeChange">
          <el-radio-button value="NEW">新式</el-radio-button>
          <el-radio-button value="OLD">舊式</el-radio-button>
        </el-radio-group>
        <FloatField
            :model-value="form.plateNumber"
            label="車牌"
            maxlength="8"
            autocapitalize="characters"
            autocomplete="off"
            :group="fields"
            :check="plateRule"
            :hint="`${plateType === 'NEW' ? '3 碼英文 + 4 碼數字，例如 ABC-1234' : '例如 AB-1234、1234-AB、ABC-123、123-ABC'}，連字號會自動補上`"
            @update:model-value="onPlateInput"
        />
      </el-form-item>
      <el-form-item prop="brand">
        <div class="pick" :class="{ 'pick--filled': brandChoice }">
          <el-select v-model="brandChoice" placeholder=" " aria-label="廠牌" :filterable="!isTouchDevice" @change="onBrandChange">
            <el-option v-for="b in brandOptions" :key="b" :label="b" :value="b" />
            <el-option label="其他（手動輸入）" :value="OTHER" />
          </el-select>
          <span class="pick__label" aria-hidden="true">廠牌</span>
        </div>
        <FloatField v-if="brandChoice === OTHER" v-model="customBrand" label="其他廠牌" />
      </el-form-item>
      <el-form-item prop="model">
        <div class="pick" :class="{ 'pick--filled': modelChoice }">
          <el-select
              v-model="modelChoice"
              placeholder=" "
              :aria-label="brandChoice ? '車型' : '車型（請先選擇廠牌）'"
              :disabled="!brandChoice"
              :filterable="!isTouchDevice"
          >
            <el-option v-for="m in modelOptions" :key="m" :label="m" :value="m" />
            <el-option label="其他（手動輸入）" :value="OTHER" />
          </el-select>
          <span class="pick__label" aria-hidden="true">{{ brandChoice ? '車型' : '車型（請先選擇廠牌）' }}</span>
        </div>
        <FloatField v-if="modelChoice === OTHER" v-model="customModel" label="其他車型" />
      </el-form-item>
      <FloatField v-model="form.color" label="顏色" hint="例如：白色、珍珠白、消光黑" />
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <SubmitButton type="button" class="save-btn" :state="submit.state.value" @click="handleSave">儲存</SubmitButton>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { addVehicle, updateVehicle } from '@/api/member'
import { useAuthStore } from '@/store/auth'
import { vehicleCatalog, brandOptions, OTHER } from '@/data/vehicleCatalog'
import FloatField from '@/components/FloatField.vue'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'
import { createFieldGroup } from '@/utils/fieldGroup'

// vehicle 有值代表編輯，沒有代表新增；儲存成功後 emit('saved', 後端回傳的車輛)
const props = defineProps({ vehicle: { type: Object, default: null } })
const emit = defineEmits(['saved'])
const visible = defineModel({ type: Boolean, default: false })

// 觸控裝置關閉下拉搜尋，避免點選單時彈出鍵盤（想自己輸入可選「其他（手動輸入）」）
const isTouchDevice = window.matchMedia('(pointer: coarse)').matches

const authStore = useAuthStore()
const submit = useSubmitState()
const fields = createFieldGroup()

const formRef = ref(null)
const form = reactive({ plateNumber: '', color: '' })

// 廠牌／車型：先從清單選，沒有的才選「其他」手動輸入
const brandChoice = ref('')
const customBrand = ref('')
const modelChoice = ref('')
const customModel = ref('')

const modelOptions = computed(() => vehicleCatalog[brandChoice.value] || [])
const finalBrand = computed(() => (brandChoice.value === OTHER ? customBrand.value.trim() : brandChoice.value))
const finalModel = computed(() => (modelChoice.value === OTHER ? customModel.value.trim() : modelChoice.value))

// 車牌類型：新式 ABC-1234（3 碼英文 + 4 碼數字）；舊式如 AB-1234、1234-AB、ABC-123、123-ABC
const plateType = ref('NEW')
const NEW_PLATE = /^[A-Z]{3}-\d{4}$/
const OLD_PLATE = /^([A-Z]{2}-\d{3,4}|[A-Z]{3}-\d{3}|\d{3,4}-[A-Z]{2,3})$/

const plateRule = (value) => {
  if (!value) return '請輸入車牌'
  if (plateType.value === 'NEW') {
    return NEW_PLATE.test(value) ? '' : '新式車牌須為 3 碼英文 + 4 碼數字，例如 ABC-1234'
  }
  return OLD_PLATE.test(value) ? '' : '舊式車牌格式不正確，例如 AB-1234、1234-AB、ABC-123'
}

const rules = {
  brand: [{ validator: (_r, _v, cb) => (finalBrand.value ? cb() : cb(new Error('請選擇或輸入廠牌'))), trigger: 'change' }],
  model: [{ validator: (_r, _v, cb) => (finalModel.value ? cb() : cb(new Error('請選擇或輸入車型'))), trigger: 'change' }]
}

// 輸入時自動轉大寫、去掉非英數字，並自動補上連字號，不用手動打 -
// 新式：英文滿 3 碼就補上 -（ABC- 後面接 4 碼數字）
// 舊式：英文與數字交界處補上 -（英文在前或數字在前皆可）
function onPlateInput(value) {
  const raw = value.toUpperCase().replace(/[^A-Z0-9]/g, '')
  if (plateType.value === 'NEW') {
    const letters = raw.match(/^[A-Z]{0,3}/)[0]
    const digits = letters.length === 3 ? raw.slice(3).replace(/\D/g, '').slice(0, 4) : ''
    form.plateNumber = letters.length === 3 ? `${letters}-${digits}` : letters
    return
  }
  const m = raw.match(/^([A-Z]{1,3})(\d{0,4})/) || raw.match(/^(\d{1,4})([A-Z]{0,3})/)
  if (!m) {
    form.plateNumber = ''
    return
  }
  form.plateNumber = m[2] ? `${m[1]}-${m[2]}` : m[1]
}

// 切換新式／舊式時清空已輸入的車牌，避免格式混在一起
function onPlateTypeChange() {
  form.plateNumber = ''
  fields.reset()
}

function onBrandChange() {
  modelChoice.value = ''
  customModel.value = ''
}

// 編輯時把已存的廠牌／車型還原成下拉選項；不在清單內的視為手動輸入
function restoreChoices(brand, model) {
  if (brand && vehicleCatalog[brand]) {
    brandChoice.value = brand
    customBrand.value = ''
  } else if (brand) {
    brandChoice.value = OTHER
    customBrand.value = brand
  } else {
    brandChoice.value = ''
    customBrand.value = ''
  }
  if (model && vehicleCatalog[brand]?.includes(model)) {
    modelChoice.value = model
    customModel.value = ''
  } else if (model) {
    modelChoice.value = OTHER
    customModel.value = model
  } else {
    modelChoice.value = ''
    customModel.value = ''
  }
}

// 每次開啟時依 props.vehicle 重設表單
function onOpen() {
  const row = props.vehicle
  if (row) {
    Object.assign(form, { plateNumber: row.plateNumber, color: row.color || '' })
    plateType.value = NEW_PLATE.test(row.plateNumber) ? 'NEW' : 'OLD'
    restoreChoices(row.brand, row.model)
  } else {
    Object.assign(form, { plateNumber: '', color: '' })
    plateType.value = 'NEW'
    restoreChoices('', '')
  }
  formRef.value?.clearValidate()
  fields.reset()
  submit.reset()
}

async function handleSave() {
  if (submit.busy.value) return
  // 兩邊都要檢查，錯的欄位一次全部顯示
  const plateOk = fields.validate()
  const selectsOk = await formRef.value.validate().catch(() => false)
  if (!plateOk || !selectsOk) return
  const payload = { plateNumber: form.plateNumber, brand: finalBrand.value, model: finalModel.value, color: form.color.trim() }
  const saved = await submit.run(() => (props.vehicle
      ? updateVehicle(authStore.userId, props.vehicle.id, payload)
      : addVehicle(authStore.userId, payload)), { keep: true })
  ElMessage.success('儲存成功')
  await submit.hold()
  visible.value = false
  emit('saved', saved)
}
</script>

<style scoped>
.plate-type {
  margin-bottom: 8px;
}
/* 下拉欄位做成跟 FloatField 一樣的高度與浮動名稱 */
.pick {
  position: relative;
  width: 100%;
}
.pick :deep(.el-select) {
  width: 100%;
}
.pick :deep(.el-select__wrapper) {
  min-height: 56px;
  padding: 20px 14px 4px;
  border-radius: var(--radius-md);
  font-size: 16px;
}
.pick__label {
  position: absolute;
  left: 15px;
  top: 16px;
  color: var(--el-color-info);
  font-size: 16px;
  line-height: 24px;
  transform-origin: left top;
  transition: transform 0.2s;
  pointer-events: none;
}
.pick--filled .pick__label,
.pick:focus-within .pick__label {
  transform: translateY(-11px) scale(0.75);
}
.el-form-item :deep(.el-form-item__error) {
  position: static;
  width: 100%;
  font-size: 13px;
  line-height: 20px;
}
@media (prefers-reduced-motion: reduce) {
  .pick__label {
    transition: none;
  }
}
.save-btn {
  margin-left: 12px;
  vertical-align: middle;
}
</style>
