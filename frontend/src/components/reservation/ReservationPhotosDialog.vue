<template>
  <el-dialog
      :model-value="modelValue" :title="title" width="min(760px, 94vw)" top="6vh" class="reservation-photos"
      @update:model-value="emit('update:modelValue', $event)" @open="load"
  >
    <div v-loading="loading">
      <div v-if="message?.message" class="staff-message">
        <strong>店家留言</strong>
        <p>{{ message.message }}</p>
      </div>
      <section v-for="c in CATEGORIES" :key="c.code" class="photo-section">
        <strong>{{ c.label }}</strong>
        <div v-if="photosOf(c.code).length" class="photo-grid">
          <div v-for="(p, i) in photosOf(c.code)" :key="p.id" class="photo-item">
            <el-image
                :src="p.url" fit="cover" class="photo-img" :alt="`${c.label}${photoLabel(i)}`"
                :preview-src-list="photosOf(c.code).map((x) => x.url)" :initial-index="i" preview-teleported
            />
            <span class="photo-label">{{ c.label }}{{ photoLabel(i) }}</span>
          </div>
        </div>
        <p v-else class="photo-empty">沒有{{ c.label }}照片</p>
      </section>
    </div>
  </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { getMyReservationPhotos } from '@/api/photo'
import { photoLabel } from '@/utils/photoLabel'
import { timeRange } from '@/utils/reservationView'

// 洗車前照片與店家留言（唯讀）
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  reservation: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue'])

const CATEGORIES = [
  { code: 'EXTERIOR', label: '車外' },
  { code: 'INTERIOR', label: '車內' }
]
const loading = ref(false)
const message = ref(null)
const photos = ref([])
const photosOf = (code) => photos.value.filter((p) => p.category === code)

const title = computed(() => {
  const r = props.reservation
  return r ? `洗車前照片・${r.orderNo ? r.orderNo + '・' : ''}${r.reservationDate} ${timeRange(r)}` : '洗車前照片'
})

async function load() {
  const id = props.reservation.id
  loading.value = true
  message.value = null
  photos.value = []
  try {
    const result = await getMyReservationPhotos(id)
    if (props.reservation.id !== id) return // 已經改看別筆，舊的結果不要蓋掉
    message.value = result.message
    photos.value = result.photos
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  } finally {
    if (props.reservation.id === id) loading.value = false
  }
}
</script>

<style scoped>
.staff-message {
  padding: 12px;
  margin-bottom: 16px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
}
.staff-message p {
  margin: 6px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.photo-section + .photo-section {
  margin-top: 16px;
}
.photo-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
  gap: 10px;
  margin-top: 8px;
}
.photo-item {
  position: relative;
}
.photo-label {
  position: absolute;
  top: 4px;
  left: 4px;
  padding: 2px 8px;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.65);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
  pointer-events: none;
}
.photo-img {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 6px;
  display: block;
}
.photo-empty {
  margin: 6px 0 0;
  font-size: 14px;
  color: color-mix(in srgb, var(--ink) 72%, var(--surface));
}
</style>
