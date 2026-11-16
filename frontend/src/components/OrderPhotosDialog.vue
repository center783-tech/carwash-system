<template>
  <el-dialog
      :model-value="modelValue"
      :title="`洗車前照片・${title}`"
      width="min(760px, 94vw)"
      top="6vh"
      @update:model-value="emit('update:modelValue', $event)"
      @open="load"
  >
    <div v-loading="loading">
      <section v-for="c in CATEGORIES" :key="c.code" class="photo-section">
        <div class="photo-section__head">
          <strong>{{ c.label }}（{{ photosOf(c.code).length }}/{{ MAX_PER_CATEGORY }}）</strong>
          <el-button
              size="small" type="primary" plain
              :loading="uploading[c.code]"
              :disabled="photosOf(c.code).length >= MAX_PER_CATEGORY"
              @click="pick(c.code)"
          >
            上傳{{ c.label }}照片
          </el-button>
        </div>
        <div v-if="photosOf(c.code).length" class="photo-grid">
          <div v-for="p in photosOf(c.code)" :key="p.id" class="photo-item">
            <el-image
                :src="p.url"
                fit="cover"
                :preview-src-list="photosOf(c.code).map((x) => x.url)"
                :initial-index="photosOf(c.code).indexOf(p)"
                preview-teleported
                class="photo-img"
            />
            <el-button class="photo-del" circle size="small" type="danger" @click="remove(p)">✕</el-button>
            <div class="photo-meta">{{ formatTime(p.createdAt) }}<template v-if="p.employeeName">・{{ p.employeeName }}</template></div>
          </div>
        </div>
        <p v-else class="photo-empty">尚未上傳{{ c.label }}照片</p>
      </section>
    </div>
    <input ref="fileInput" type="file" accept="image/*" multiple hidden @change="onFiles" />
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">關閉</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listOrderPhotos, uploadOrderPhoto, deleteOrderPhoto } from '@/api/photo'

// type：'reservations'（線上預約）或 'walk-in-orders'（現場單）
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  type: { type: String, required: true },
  orderId: { type: Number, default: null },
  title: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue'])

const CATEGORIES = [
  { code: 'EXTERIOR', label: '車外' },
  { code: 'INTERIOR', label: '車內' }
]
// 與後端 FileConstants.MAX_ORDER_PHOTOS_PER_CATEGORY 相同
const MAX_PER_CATEGORY = 10
// 上傳前縮小：後端上限 5MB，手機原圖常常超過
const MAX_SIDE = 1600
const QUALITY = 0.8

const photos = ref([])
const loading = ref(false)
const uploading = reactive({ EXTERIOR: false, INTERIOR: false })
const fileInput = ref(null)
let pickingCategory = null

const photosOf = (code) => photos.value.filter((p) => p.category === code)

async function load() {
  photos.value = []
  if (props.orderId == null) return
  loading.value = true
  try {
    photos.value = await listOrderPhotos(props.type, props.orderId)
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  } finally {
    loading.value = false
  }
}

function pick(code) {
  pickingCategory = code
  fileInput.value.value = ''
  fileInput.value.click()
}

async function onFiles(e) {
  const code = pickingCategory
  let files = Array.from(e.target.files || [])
  if (!code || files.length === 0) return
  const remaining = MAX_PER_CATEGORY - photosOf(code).length
  const label = CATEGORIES.find((c) => c.code === code).label
  if (files.length > remaining) {
    ElMessage.warning(`${label}照片最多 ${MAX_PER_CATEGORY} 張，只上傳前 ${remaining} 張`)
    files = files.slice(0, remaining)
  }
  // 上傳途中關掉視窗再開別筆訂單，結果不能加到別筆的列表
  const orderId = props.orderId
  uploading[code] = true
  try {
    for (const f of files) {
      const { blob, name } = await shrink(f)
      const photo = await uploadOrderPhoto(props.type, orderId, code, blob, name)
      if (props.orderId === orderId) photos.value.push(photo)
    }
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  } finally {
    uploading[code] = false
  }
}

/** 等比縮到最長邊 MAX_SIDE 並轉成 JPEG；瀏覽器讀不了的格式就原檔上傳，交給後端檢查 */
async function shrink(file) {
  try {
    const img = await loadImage(file)
    const scale = Math.min(1, MAX_SIDE / Math.max(img.naturalWidth, img.naturalHeight))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(img.naturalWidth * scale)
    canvas.height = Math.round(img.naturalHeight * scale)
    canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height)
    const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', QUALITY))
    if (!blob) throw new Error('toBlob failed')
    return { blob, name: file.name.replace(/\.[^.]*$/, '') + '.jpg' }
  } catch {
    return { blob: file, name: file.name }
  }
}

function loadImage(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => { URL.revokeObjectURL(url); resolve(img) }
    img.onerror = (err) => { URL.revokeObjectURL(url); reject(err) }
    img.src = url
  })
}

async function remove(photo) {
  const label = CATEGORIES.find((c) => c.code === photo.category)?.label || ''
  try {
    await ElMessageBox.confirm(`確定要刪除這張${label}照片嗎？`, '刪除照片', {
      type: 'warning', confirmButtonText: '刪除', cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteOrderPhoto(photo.id)
    photos.value = photos.value.filter((p) => p.id !== photo.id)
    ElMessage.success('照片已刪除')
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  }
}

function formatTime(t) {
  return t ? t.replace('T', ' ').slice(5, 16) : ''
}
</script>

<style scoped>
.photo-section + .photo-section {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--el-border-color-lighter);
}
.photo-section__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}
.photo-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
  gap: 10px;
}
.photo-item {
  position: relative;
}
.photo-img {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 6px;
  display: block;
}
.photo-del {
  position: absolute;
  top: 4px;
  right: 4px;
}
.photo-meta {
  margin-top: 2px;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.photo-empty {
  margin: 0;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
</style>
