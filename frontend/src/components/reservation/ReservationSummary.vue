<template>
  <div class="reservation-summary">
    <div v-if="warning" class="reservation-summary__warn">
      <strong>{{ warning }}</strong>
      <span>{{ warningText }}</span>
    </div>
    <dl>
      <div>
        <dt>時間</dt>
        <dd>{{ dayText(reservation.reservationDate) }} <span class="reservation-summary__time">{{ timeRange(reservation) }}</span></dd>
      </div>
      <div v-for="[label, value] in rows" :key="label">
        <dt>{{ label }}</dt>
        <dd>{{ value }}</dd>
      </div>
    </dl>
    <p v-if="note" class="reservation-summary__note">{{ note }}</p>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { dayText, timeRange } from '@/utils/reservationView'

// 確認視窗裡列出是哪一筆預約：付款方式、付款前提醒、取消確認共用
const props = defineProps({
  reservation: { type: Object, required: true },
  /** 其他要列的資料：[[標題, 內容], ...] */
  extra: { type: Array, default: () => [] },
  warning: { type: String, default: '' },
  warningText: { type: String, default: '' },
  note: { type: String, default: '' }
})

const rows = computed(() => [
  ['服務', props.reservation.serviceName],
  ['車牌', props.reservation.plateNumber],
  ...props.extra
])
</script>

<style scoped>
.reservation-summary {
  color: var(--ink);
  font-size: 16px;
  line-height: 1.55;
}
.reservation-summary dl {
  margin: 0;
  border-top: 1px solid var(--paper-dim);
}
.reservation-summary dl > div {
  display: flex;
  gap: 16px;
  padding: 9px 0;
  border-bottom: 1px solid var(--paper-dim);
}
.reservation-summary dt {
  flex: none;
  width: 60px;
  color: color-mix(in srgb, var(--ink) 72%, var(--surface));
}
.reservation-summary dd {
  min-width: 0;
  margin: 0;
  font-weight: 500;
  overflow-wrap: anywhere;
}
.reservation-summary__time {
  white-space: nowrap;
}
.reservation-summary__warn {
  margin-bottom: 14px;
  padding: 12px 14px;
  border-radius: var(--radius-sm);
  background: color-mix(in srgb, var(--wax) 16%, var(--surface));
}
.reservation-summary__warn strong {
  display: block;
}
.reservation-summary__note {
  margin: 14px 0 0;
  font-size: 15px;
  color: color-mix(in srgb, var(--ink) 72%, var(--surface));
}
</style>

<!-- 確認視窗由 ElMessageBox 掛在 body 底下，scoped 樣式蓋不到，用專屬的 class 限定範圍 -->
<style>
.reservation-box.el-message-box {
  width: 460px;
  max-width: min(460px, calc(100vw - 32px));
  padding: 24px;
  border-radius: var(--radius-md);
}
.reservation-box .el-message-box__header {
  padding-bottom: 14px;
}
.reservation-box .el-message-box__title {
  padding-right: 32px;
  font-family: var(--font-display);
  font-size: 21px;
  font-weight: 700;
  line-height: 1.35;
  color: var(--ink);
}
.reservation-box .el-message-box__headerbtn {
  top: 14px;
  right: 14px;
  width: 44px;
  height: 44px;
  font-size: 20px;
}
.reservation-box .el-message-box__message {
  width: 100%;
}
.reservation-box .el-message-box__btns {
  align-items: stretch;
  gap: 20px;
  padding-top: 24px;
}
.reservation-box .el-message-box__btns .el-button {
  flex: 1;
  min-width: 0;
  min-height: 44px;
  height: auto;
  margin: 0;
  padding: 8px 12px;
  font-size: 16px;
  white-space: normal;
  line-height: 1.3;
}
.reservation-box :focus-visible {
  outline: 3px solid var(--rinse-deep);
  outline-offset: 2px;
}
@media (max-width: 380px) {
  .reservation-box.el-message-box {
    padding: 18px;
  }
  .reservation-box .el-message-box__title {
    font-size: 19px;
  }
  .reservation-box .el-message-box__btns {
    gap: 12px;
  }
  .reservation-box .el-message-box__btns .el-button {
    padding: 8px 4px;
    font-size: 15px;
  }
}
</style>
