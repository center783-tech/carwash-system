<template>
  <!-- 先選小時、再選分鐘：一天有四、五十個時段，全部攤開在手機上會變成很長一片 -->
  <div class="slots">
    <div v-for="p in periods" :key="p.key" class="slots__period" role="group" :aria-label="`${p.label}時段`">
      <span class="slots__label" aria-hidden="true">{{ p.label }}</span>
      <div class="slots__hours">
        <button
          v-for="h in p.hours"
          :key="h.hour"
          type="button"
          class="slot"
          :class="{ 'slot--open': h.hour === hour }"
          :disabled="h.open === 0"
          :aria-expanded="h.hour === hour"
          @click="pickHour(h.hour)"
        >
          <strong>{{ Number(h.hour) }} 點</strong>
          <small>{{ h.open === 0 ? '額滿' : `${h.open} 個時段` }}</small>
        </button>
      </div>
      <!-- 分鐘緊接在所屬的小時下面，不用再往下找 -->
      <div v-if="openHour && p.hours.includes(openHour)" class="slots__minutes" role="group" :aria-label="`${Number(hour)} 點的開始時間`">
        <button
          v-for="s in openHour.slots"
          :key="s.time"
          type="button"
          class="slot slot--minute"
          :class="{ 'slot--active': s.time === modelValue }"
          :disabled="s.available === 0"
          :aria-pressed="s.time === modelValue"
          @click="emit('update:modelValue', s.time)"
        >
          <strong>{{ s.time }}</strong>
          <small>{{ s.available === 0 ? '額滿' : `剩 ${s.available} 位` }}</small>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { defaultHour, groupSlots } from '@/utils/slotPicker'

const props = defineProps({
  slots: { type: Array, required: true }, // [{ time: 'HH:mm', available }]
  modelValue: { type: String, default: null }
})
const emit = defineEmits(['update:modelValue'])

const periods = computed(() => groupSlots(props.slots))
const hour = ref(null)
const openHour = computed(() => periods.value.flatMap((p) => p.hours).find((h) => h.hour === hour.value))

// 換日期或服務後重新決定要展開哪個小時
watch(() => props.slots, (slots) => { hour.value = defaultHour(slots, props.modelValue) }, { immediate: true })

function pickHour(value) {
  if (value === hour.value) return
  hour.value = value
  // 原本選的時間會被收起來，一併清掉，免得看不到自己選了什麼
  if (props.modelValue) emit('update:modelValue', null)
}
</script>

<style scoped>
.slots {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.slots__period {
  display: grid;
  grid-template-columns: 44px minmax(0, 1fr);
  gap: 8px;
}
.slots__label {
  padding-top: 13px;
  font-size: 15px;
  font-weight: 700;
  color: var(--ink);
}
.slots__hours {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}
.slots__minutes {
  grid-column: 1 / -1;
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 8px;
  padding: 10px;
  background: var(--paper-dim);
  border-radius: var(--radius-md);
}
.slot {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  min-height: 52px;
  padding: 6px 2px;
  font: inherit;
  line-height: 1.3;
  cursor: pointer;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--field-border);
  border-radius: var(--radius-md);
}
.slot strong {
  font-size: 16px;
  white-space: nowrap;
}
.slot small {
  font-size: 12px;
  color: var(--ink-text-secondary);
  white-space: nowrap;
}
.slot:focus-visible {
  outline: 3px solid var(--el-color-primary);
  outline-offset: 2px;
}
.slot--open {
  --ink-text-secondary: var(--el-color-info); /* 底色變深，小灰字跟著加深才看得清楚 */
  border-color: var(--rinse);
  background: var(--el-color-primary-light-9);
  box-shadow: inset 0 0 0 1px var(--rinse);
}
.slot--active {
  --ink-text-secondary: var(--on-brand);
  color: var(--on-brand);
  border-color: var(--brand-fill);
  background: var(--brand-fill);
}
/* 額滿：換成灰底加虛線框，不用降低透明度，字才看得清楚 */
.slot:disabled {
  --ink-text-secondary: var(--disabled-text);
  cursor: not-allowed;
  color: var(--disabled-text);
  background: var(--disabled-bg);
  border-style: dashed;
}
@media (max-width: 560px) {
  .slots__period {
    grid-template-columns: minmax(0, 1fr);
  }
  .slots__label {
    padding-top: 0;
  }
  .slots__minutes {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
</style>
