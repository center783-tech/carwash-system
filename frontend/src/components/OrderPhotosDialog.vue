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
      <section class="photo-section">
        <div class="photo-section__head">
          <strong>給會員的留言</strong>
          <span v-if="savedMessage.updatedAt" class="photo-meta">更新於 {{ formatTime(savedMessage.updatedAt) }}</span>
        </div>
        <el-input
            ref="messageInput"
            v-model="messageDraft"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：車外圖2 右前門原本就有刮痕。點照片左上角的圖號可直接加進留言"
        />
        <div class="message-actions">
          <span class="message-hint">{{ messageHint }}</span>
          <el-button
              size="small" type="primary"
              :loading="savingMessage"
              :disabled="!messageChanged"
              @click="saveMessage"
          >
            {{ messageDraft.trim() || !savedMessage.message ? '儲存留言' : '刪除留言' }}
          </el-button>
        </div>
      </section>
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
          <div v-for="(p, i) in photosOf(c.code)" :key="p.id" class="photo-item">
            <el-image
                :src="p.url"
                fit="cover"
                :preview-src-list="photosOf(c.code).map((x) => x.url)"
                :initial-index="photosOf(c.code).indexOf(p)"
                preview-teleported
                class="photo-img"
            />
            <button
                type="button" class="photo-label" title="點一下把圖號加進留言"
                @click="insertLabel(c.label + photoLabel(i))"
            >
              {{ photoLabel(i) }}
            </button>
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
import { ref, reactive, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { photoLabel } from '@/utils/photoLabel'
import {
  listOrderPhotos, uploadOrderPhoto, deleteOrderPhoto, getOrderMessage, saveOrderMessage
} from '@/api/photo'

// type：'reservations'（線上預約）或 'walk-in-orders'（現場單）
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  type: { type: String, required: true },
  orderId: { type: Number, default: null },
  title: { type: String, default: '' },
  // 現場單有沒有對應到會員；沒有的話留言只存在後台，不會通知任何人
  hasMember: { type: Boolean, default: true }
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

const savedMessage = ref({ message: null, updatedAt: null })
const messageDraft = ref('')
const savingMessage = ref(false)
const messageInput = ref(null)
const messageChanged = computed(() => messageDraft.value.trim() !== (savedMessage.value.message || ''))
const messageHint = computed(() => {
  if (props.type === 'reservations') return '儲存後會員可在「我的預約」看到，並寄 Email 通知（會員有填 Email 才寄）'
  if (props.hasMember) return '儲存後寄 Email 通知會員（會員有填 Email 才寄）'
  return '這張現場單沒有對應會員，留言只會存在後台'
})

const photosOf = (code) => photos.value.filter((p) => p.category === code)

async function load() {
  photos.value = []
  savedMessage.value = { message: null, updatedAt: null }
  messageDraft.value = ''
  if (props.orderId == null) return
  loading.value = true
  try {
    const [list, msg] = await Promise.all([
      listOrderPhotos(props.type, props.orderId),
      getOrderMessage(props.type, props.orderId)
    ])
    photos.value = list
    savedMessage.value = msg
    messageDraft.value = msg.message || ''
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  } finally {
    loading.value = false
  }
}

/** 把「車外圖2」這類圖號插到留言游標位置（沒有游標就加在最後） */
function insertLabel(text) {
  const el = messageInput.value?.textarea
  const value = messageDraft.value
  const start = el && document.activeElement === el ? el.selectionStart : value.length
  const end = el && document.activeElement === el ? el.selectionEnd : value.length
  const next = (value.slice(0, start) + text + value.slice(end)).slice(0, 500)
  messageDraft.value = next
  const caret = Math.min(start + text.length, next.length)
  requestAnimationFrame(() => {
    el?.focus()
    el?.setSelectionRange(caret, caret)
  })
}

async function saveMessage() {
  const orderId = props.orderId
  savingMessage.value = true
  try {
    const msg = await saveOrderMessage(props.type, orderId, messageDraft.value.trim())
    if (props.orderId !== orderId) return
    savedMessage.value = msg
    messageDraft.value = msg.message || ''
    ElMessage.success(msg.message ? '留言已儲存' : '留言已刪除')
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  } finally {
    savingMessage.value = false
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
    const index = photosOf(photo.category).indexOf(photo)
    const shift = index < photosOf(photo.category).length - 1 && savedMessage.value.message
      ? `<br>刪除後後面照片的圖號會往前移，請記得檢查留言裡的圖號。`
      : ''
    await ElMessageBox.confirm(`確定要刪除${label}${photoLabel(index)}嗎？${shift}`, '刪除照片', {
      dangerouslyUseHTMLString: true,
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
.photo-label {
  position: absolute;
  top: 4px;
  left: 4px;
  padding: 2px 8px;
  border: none;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.65);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
  cursor: pointer;
}
.photo-label:hover {
  background: var(--el-color-primary);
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
.message-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 8px;
}
.message-hint {
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.photo-empty {
  margin: 0;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
</style>
