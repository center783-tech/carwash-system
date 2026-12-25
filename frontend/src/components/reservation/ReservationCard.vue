<template>
  <article
      class="booking" :class="{ 'booking--off': r.status === 'CANCELLED' }"
      :aria-label="`${name}，${r.plateNumber}`"
  >
    <div class="booking__date">
      <strong>{{ day.day }}<small>{{ day.week }}</small></strong>
      <span><small v-if="day.year">{{ day.year }}</small>{{ timeRange(r) }}</span>
    </div>

    <div class="booking__main">
      <div class="booking__info">
        <h4>{{ r.serviceName }}</h4>
        <p class="booking__meta">
          <template v-for="(item, i) in meta" :key="item"><template v-if="i">・</template><span>{{ item }}</span></template>
        </p>
        <p v-if="r.staffMessage" class="booking__message"><b>店家留言：</b>{{ r.staffMessage }}</p>
      </div>
      <div v-if="hasMore" class="booking__more">
        <el-button
            v-if="canSelfCancel(r)" type="danger" link class="link"
            :loading="cancelling" :disabled="paying" :aria-label="`取消預約，${name}`" @click="emit('cancel')"
        >
          取消預約
        </el-button>
        <p v-else-if="isSelfCancelClosed(r)" class="booking__closed">{{ selfCancelRuleText(r.selfCancelHours) }}</p>
        <el-button
            v-if="r.hasPhotos || r.staffMessage" type="primary" link class="link"
            :aria-label="`${photoText}，${name}`" @click="emit('photos')"
        >
          {{ photoText }}
        </el-button>
      </div>
    </div>

    <div class="booking__next">
      <strong class="booking__amount">{{ money(r.totalAmount) }}</strong>
      <span v-for="line in paymentSummary(r)" :key="line">{{ line }}</span>
      <el-button
          v-if="canPay(r)" type="primary" :plain="choseCash(r)" class="action" :class="{ 'action--main': !choseCash(r) }"
          :loading="paying" :disabled="payLocked || cancelling" :aria-label="`${payText}，${name}`" @click="emit('pay')"
      >
        {{ payText }}
      </el-button>
      <template v-if="r.status === 'COMPLETED'">
        <el-button v-if="r.reviewed" type="primary" link class="link" :aria-label="`已評價，${name}`" @click="emit('review')">
          已評價
        </el-button>
        <el-button v-else type="primary" plain class="action" :aria-label="`評價這筆訂單，${name}`" @click="emit('review')">
          評價這筆訂單
        </el-button>
      </template>
    </div>
  </article>
</template>

<script setup>
import { computed } from 'vue'
import { canPay, choseCash, dayParts, dayText, money, paymentSummary, timeRange } from '@/utils/reservationView'
import { canSelfCancel, isSelfCancelClosed, selfCancelRuleText } from '@/utils/selfCancel'

const props = defineProps({
  r: { type: Object, required: true },
  /** 這一筆正在付款／正在取消 */
  paying: { type: Boolean, default: false },
  cancelling: { type: Boolean, default: false },
  /** 任何一筆正在付款：全部的付款按鈕都先鎖住 */
  payLocked: { type: Boolean, default: false }
})
const emit = defineEmits(['pay', 'cancel', 'photos', 'review'])

const day = computed(() => dayParts(props.r.reservationDate))
// 每張卡片的按鈕文字都一樣，給螢幕報讀器分辨是哪一筆
const name = computed(() => `${dayText(props.r.reservationDate)} ${props.r.serviceName}`)
const meta = computed(() => [props.r.plateNumber, props.r.zoneName, props.r.orderNo && `編號 ${props.r.orderNo}`].filter(Boolean))
const payText = computed(() => (choseCash(props.r) ? '改用線上付款' : '立即付款'))
const photoText = computed(() => (props.r.hasPhotos ? '洗車前照片' : '店家留言'))
const hasMore = computed(() =>
  canSelfCancel(props.r) || isSelfCancelClosed(props.r) || props.r.hasPhotos || !!props.r.staffMessage)
</script>

<style scoped>
.booking {
  --text-soft: color-mix(in srgb, var(--ink) 72%, var(--surface));
  display: grid;
  grid-template-columns: 172px minmax(0, 1fr) 248px;
  overflow: hidden;
  font-size: 16px;
  line-height: 1.55;
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}
.booking + .booking {
  margin-top: 12px;
}
.booking h4,
.booking p {
  margin: 0;
}

.booking__date {
  padding: 20px;
  background: color-mix(in srgb, var(--ink) 8%, var(--surface));
  font-variant-numeric: tabular-nums;
}
.booking__date strong {
  display: block;
  font-family: var(--font-display);
  font-size: 27px;
  line-height: 1.2;
  white-space: nowrap;
}
.booking__date strong small {
  margin-left: 8px;
  font-family: var(--font-body);
  font-size: 16px;
  font-weight: 500;
}
.booking__date span {
  display: block;
  margin-top: 6px;
  font-size: 17px;
  font-weight: 700;
  white-space: nowrap;
}
.booking__date span small {
  display: block;
  font-size: 15px;
  font-weight: 500;
}

.booking__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: 18px 24px 12px;
}
.booking__info h4 {
  font-size: 18px;
  line-height: 1.45;
  overflow-wrap: anywhere;
}
.booking__meta {
  font-size: 15px;
  color: var(--text-soft);
}
.booking__meta span {
  display: inline-block;
  overflow-wrap: anywhere;
}
.booking__info .booking__message {
  margin-top: 8px;
  font-size: 15px;
  color: var(--text-soft);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.booking__message b {
  font-weight: 500;
  color: var(--ink);
}
.booking__more {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0 28px;
  margin-top: auto;
  padding-top: 6px;
}
.booking__more .booking__closed {
  padding: 6px 0;
  font-size: 14px;
  color: var(--text-soft);
}

.booking__next {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  min-width: 0;
  padding: 18px 20px;
  font-size: 15px;
  color: var(--text-soft);
  border-left: 1px solid var(--paper-dim);
}
.booking__amount {
  font-size: 23px;
  line-height: 1.3;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.action {
  width: 100%;
  min-height: 44px;
  margin: 10px 0 0;
  font-size: 16px;
}
.action:not(.action--main) {
  --el-button-bg-color: var(--surface);
}
.action--main {
  min-height: 50px;
  font-size: 18px;
}
.link {
  min-height: 44px;
  margin: 0;
  padding: 0;
  font-size: 16px;
  text-decoration: underline;
  text-decoration-thickness: 1px;
  text-underline-offset: 4px;
}
.booking__next .link {
  align-self: flex-start;
}
.action:focus-visible,
.link:focus-visible {
  outline: 3px solid var(--rinse-deep);
  outline-offset: 2px;
}

.booking--off .booking__date,
.booking--off .booking__info h4,
.booking--off .booking__amount {
  color: var(--text-soft);
}
.booking--off .booking__date {
  background: color-mix(in srgb, var(--ink) 5%, var(--surface));
}

/* 平板直向：同樣排法，左右欄收窄 */
@media (max-width: 959px) {
  .booking {
    grid-template-columns: 148px minmax(0, 1fr) 214px;
  }
  .booking__date {
    padding: 18px 14px;
  }
  .booking__date strong {
    font-size: 24px;
  }
  .booking__date span {
    font-size: 16px;
  }
  .booking__main {
    padding: 16px 18px 10px;
  }
  .booking__next {
    padding: 16px;
  }
}

/* 手機：日期 → 內容 → 金額與付款 → 取消、照片，取消和付款之間有分隔線 */
@media (max-width: 639px) {
  .booking {
    display: flex;
    flex-direction: column;
  }
  .booking__date {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    justify-content: space-between;
    gap: 0 12px;
    padding: 12px 16px;
  }
  .booking__date strong {
    font-size: 23px;
  }
  .booking__date span {
    margin: 0;
  }
  .booking__date span small {
    display: inline;
    margin-right: 8px;
  }
  .booking__main {
    display: contents;
  }
  .booking__info {
    padding: 14px 16px 0;
  }
  .booking__next {
    order: 2;
    padding: 8px 16px 14px;
    border: 0;
  }
  .booking__more {
    order: 3;
    margin: 0 16px;
    padding: 8px 0;
    border-top: 1px solid var(--paper-dim);
  }
}
</style>
