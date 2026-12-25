<template>
  <el-dialog
      :model-value="modelValue" title="選擇付款方式" width="min(460px, 92vw)" align-center class="pay-method"
      @update:model-value="emit('update:modelValue', $event)"
  >
    <template v-if="reservation">
      <ReservationSummary :reservation="reservation" :extra="[['金額', money(reservation.totalAmount)]]" />
      <div class="ways">
        <button v-for="w in payWays(reservation)" :key="w.method" type="button" class="way" @click="emit('choose', w.method)">
          <span>
            <strong>{{ w.title }}</strong>
            <small>{{ w.hint }}</small>
          </span>
          <i aria-hidden="true" />
        </button>
      </div>
      <el-button class="later" @click="emit('update:modelValue', false)">先不付款</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import ReservationSummary from '@/components/reservation/ReservationSummary.vue'
import { payWays } from '@/composables/useReservationPay'
import { money } from '@/utils/reservationView'

defineProps({
  modelValue: { type: Boolean, default: false },
  reservation: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'choose'])
</script>

<style scoped>
.ways {
  display: grid;
  gap: 10px;
  margin: 16px 0;
}
.way {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  min-height: 66px;
  padding: 8px 16px;
  font: inherit;
  text-align: left;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--el-color-primary-light-3);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.way:hover {
  background: var(--el-color-primary-light-9);
}
.way:focus-visible,
.later:focus-visible {
  outline: 3px solid var(--rinse-deep);
  outline-offset: 2px;
}
.way strong,
.way small {
  display: block;
}
.way strong {
  font-size: 17px;
  color: var(--rinse-deep);
}
.way small {
  font-size: 15px;
  color: color-mix(in srgb, var(--ink) 72%, var(--surface));
}
.way i {
  flex: none;
  width: 9px;
  height: 9px;
  border: solid var(--rinse-deep);
  border-width: 2px 2px 0 0;
  transform: rotate(45deg);
}
.later {
  width: 100%;
  min-height: 44px;
  font-size: 16px;
}
</style>

<!-- el-dialog 掛在 body 底下，外框用專屬的 class 限定範圍 -->
<style>
.pay-method.el-dialog {
  max-width: 460px;
  padding: 24px;
  border-radius: var(--radius-md);
}
/* 蓋過 mobile.css 的彈窗位置，否則置中的視窗在手機、平板直向會被拉長到底；選擇器寫長是為了優先權高過它 */
.el-overlay .el-overlay-dialog .pay-method.el-dialog.is-align-center {
  margin: auto !important;
}
.pay-method .el-dialog__title {
  font-family: var(--font-display);
  font-size: 21px;
  font-weight: 700;
  color: var(--ink);
}
.pay-method .el-dialog__headerbtn {
  top: 14px;
  right: 14px;
  width: 44px;
  height: 44px;
  font-size: 20px;
}
@media (max-width: 380px) {
  .pay-method.el-dialog {
    padding: 18px;
  }
}
</style>
