<template>
  <div ref="root" class="ff" :class="{ 'ff--good': good, 'ff--bad': shownError, 'ff--password': type === 'password' }">
    <div class="ff__box">
      <!-- 原生 input：瀏覽器自動填入時 CSS 抓得到（:autofill），欄位名稱才不會疊在內容上 -->
      <input
          :id="id"
          ref="input"
          class="ff__input"
          placeholder=" "
          :type="inputType"
          :value="modelValue"
          v-bind="$attrs"
          :aria-invalid="!!shownError"
          :aria-describedby="`${id}-error${hint ? ` ${id}-hint` : ''}`"
          @input="onInput"
          @blur="onBlur"
      >
      <label :for="id" class="ff__label">{{ label }}</label>
      <svg v-if="good" class="ff__tick" viewBox="0 0 24 24" aria-hidden="true"><path pathLength="1" d="M4 13l5 5L20 6" /></svg>
      <button
          v-if="type === 'password'"
          type="button"
          class="ff__eye"
          :aria-pressed="revealed"
          :aria-label="`顯示${label}`"
          @click="revealed = !revealed"
      >
        <el-icon><View v-if="!revealed" /><Hide v-else /></el-icon>
      </button>
    </div>
    <p :id="`${id}-error`" class="ff__error" aria-live="polite">{{ shownError }}</p>
    <p v-if="hint" :id="`${id}-hint`" class="ff__hint">{{ hint }}</p>
    <div v-if="$slots.default" class="ff__extra"><slot /></div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { View, Hide } from '@element-plus/icons-vue'

defineOptions({ inheritAttrs: false })

const props = defineProps({
  modelValue: { type: String, default: '' },
  label: { type: String, required: true },
  type: { type: String, default: 'text' },
  /** 回傳錯誤文字；沒給就不檢查也不打勾 */
  check: { type: Function, default: null },
  /** 登入頁不顯示綠色打勾 */
  showOk: { type: Boolean, default: true },
  hint: { type: String, default: '' },
  /** createFieldGroup()，送出時一起檢查 */
  group: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue'])

let seq = 0
const id = `ff-${Math.random().toString(36).slice(2, 8)}-${++seq}`
const root = ref(null)
const input = ref(null)
const revealed = ref(false)
const touched = ref(false)

const inputType = computed(() => (props.type === 'password' && revealed.value ? 'text' : props.type))
const error = computed(() => props.check?.(props.modelValue ?? '') ?? '')
const shownError = computed(() => (touched.value ? error.value : ''))
const good = computed(() => props.showOk && !!props.check && !!props.modelValue && !error.value)

function onInput(event) {
  emit('update:modelValue', event.target.value)
}
// 打字途中不催；離開欄位且有填東西才提示
function onBlur() {
  if (props.modelValue) touched.value = true
}

// 程式清空（例如密碼改完）就回到沒碰過的狀態
watch(() => props.modelValue, (value) => {
  if (!value && document.activeElement !== input.value) touched.value = false
})

function shake() {
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
  root.value?.animate([0, -10, 10, -6, 6, 0].map((x) => ({ transform: `translateX(${x}px)` })), 380)
}

const api = {
  validate() {
    touched.value = true
    if (!error.value) return true
    shake()
    return false
  },
  focus: () => input.value?.focus(),
  reset: () => {
    touched.value = false
    revealed.value = false
  }
}
const remove = props.group?.add(api)
onBeforeUnmount(() => remove?.())
defineExpose(api)
</script>

<style scoped>
.ff {
  width: 100%;
  margin-bottom: 4px;
}
.ff__box {
  position: relative;
}
.ff__input {
  box-sizing: border-box;
  width: 100%;
  height: 56px;
  padding: 22px 14px 6px;
  border: 1px solid var(--field-border);
  border-radius: var(--radius-md);
  background: var(--surface);
  color: var(--ink);
  font: inherit;
  font-size: 16px;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.ff__input:focus {
  outline: none;
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 2px var(--el-color-primary);
}
.ff__input:disabled {
  background: var(--paper-dim);
  color: var(--el-color-info);
}
.ff--good .ff__input,
.ff--password .ff__input {
  padding-right: 48px;
}
.ff--password.ff--good .ff__input {
  padding-right: 80px;
}
.ff--good .ff__input:not(:focus) {
  border-color: var(--el-color-success);
}
.ff--bad .ff__input {
  border-color: var(--el-color-danger);
}
.ff--bad .ff__input:focus {
  box-shadow: 0 0 0 2px var(--el-color-danger);
}
.ff__extra {
  margin-bottom: 14px;
}

.ff__label {
  position: absolute;
  left: 15px;
  top: 16px;
  max-width: calc(100% - 30px);
  overflow: hidden;
  white-space: nowrap;
  color: var(--el-color-info);
  font-size: 16px;
  line-height: 24px;
  transform-origin: left top;
  transition: transform 0.2s;
  pointer-events: none;
}
.ff__input:focus + .ff__label,
.ff__input:not(:placeholder-shown) + .ff__label {
  transform: translateY(-11px) scale(0.75);
}
/* 兩個選擇器分開寫：瀏覽器遇到不認得的會整條丟掉 */
.ff__input:autofill + .ff__label {
  transform: translateY(-11px) scale(0.75);
}
.ff__input:-webkit-autofill + .ff__label {
  transform: translateY(-11px) scale(0.75);
}

.ff__tick {
  position: absolute;
  right: 14px;
  top: 17px;
  width: 22px;
  height: 22px;
  fill: none;
  stroke: var(--el-color-success);
  stroke-width: 3;
  stroke-linecap: round;
  stroke-dasharray: 1;
  animation: ff-draw 0.35s ease;
  pointer-events: none;
}
.ff--password .ff__tick {
  right: 46px;
}
@keyframes ff-draw {
  from { stroke-dashoffset: 1; }
  to { stroke-dashoffset: 0; }
}

.ff__eye {
  position: absolute;
  right: 2px;
  top: 6px;
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border: 0;
  background: none;
  color: var(--el-color-info);
  font-size: 18px;
  cursor: pointer;
}
.ff__eye:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: -4px;
  border-radius: var(--radius-sm);
}

/* 錯誤訊息固定留一行：離開欄位時才出現，不能把下面的按鈕推走、害第一次點擊落空 */
.ff__error {
  min-height: 20px;
  margin: 0;
  color: var(--el-color-danger);
  font-size: 13px;
  line-height: 20px;
}
.ff__hint {
  margin: 0 0 4px;
  color: var(--el-color-info);
  font-size: 12px;
  line-height: 1.5;
}

@media (prefers-reduced-motion: reduce) {
  .ff__label,
  .ff__input {
    transition: none;
  }
  .ff__tick {
    animation: none;
  }
}
</style>
