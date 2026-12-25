<template>
  <article class="flip" :class="{ 'flip--on': flipped }" @keydown.esc="show(false)">
    <div class="flip__inner">
      <!-- 正面：圖示、名稱、價格。整面是一顆按鈕 -->
      <div class="flip__face flip__front">
        <span v-if="item.category" class="flip__tag">{{ item.category }}</span>
        <div class="flip__icon"><ServiceIcon :name="item.name" :category="item.category" /></div>
        <h3>{{ item.name }}</h3>
        <span class="flip__price">{{ money(item.price) }}</span>
        <span class="flip__hint" aria-hidden="true">說明與預約 <b>↻</b></span>
        <button ref="openBtn" type="button" class="flip__cover" :aria-label="`${item.name}，${money(item.price)}，查看說明與預約`" @click="show(true)" />
      </div>

      <!-- 背面：說明、時間、預約。看不到時 visibility: hidden，Tab 不會選到 -->
      <div class="flip__face flip__back" @click.self="show(false)">
        <h3>{{ item.name }}</h3>
        <p>{{ item.description }}</p>
        <span class="flip__time">約 {{ item.durationMinutes }} 分鐘</span>
        <div class="flip__actions">
          <router-link ref="bookLink" class="flip__book" :to="{ path: '/reservations/create', query: { serviceId: item.id } }">
            立即預約
          </router-link>
          <button type="button" class="flip__return" @click="show(false)">翻回正面</button>
        </div>
      </div>
    </div>
  </article>
</template>

<script setup>
import { ref, nextTick } from 'vue'
import ServiceIcon from '@/components/ServiceIcon.vue'
import { money } from '@/utils/reservationView'

defineProps({ item: { type: Object, required: true } })

const flipped = ref(false)
const openBtn = ref(null)
const bookLink = ref(null)

// 翻面後把焦點帶到看得到的那一面，鍵盤使用者才不會掉回頁首
async function show(back) {
  if (flipped.value === back) return
  flipped.value = back
  await nextTick()
  const target = back ? bookLink.value?.$el : openBtn.value
  target?.focus({ preventScroll: true })
}
</script>

<style scoped>
.flip {
  perspective: 1200px;
}
/* 兩面疊在同一格，高度取較高的那一面，說明再長也不會被切掉 */
.flip__inner {
  display: grid;
  height: 100%;
  transform-style: preserve-3d;
  transition: transform 0.6s cubic-bezier(0.3, 1.2, 0.5, 1);
}
.flip--on .flip__inner {
  transform: rotateY(180deg);
}
.flip__face {
  grid-area: 1 / 1;
  position: relative;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 280px;
  padding: 32px;
  box-sizing: border-box;
  backface-visibility: hidden;
}
.flip__front {
  align-items: flex-start;
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-7);
  transition: visibility 0s, box-shadow 0.3s ease, border-color 0.3s ease;
}
.flip__front:hover {
  border-color: var(--rinse-deep);
  box-shadow: 0 16px 36px rgba(var(--el-color-primary-rgb), 0.25);
}
.flip__back {
  color: var(--on-brand);
  background: var(--brand-fill);
  transform: rotateY(180deg);
  visibility: hidden;
  transition: visibility 0s linear 0.3s;
}
.flip--on .flip__back {
  visibility: visible;
  transition-delay: 0s;
}
.flip--on .flip__front {
  visibility: hidden;
  transition: visibility 0s linear 0.3s;
}
.flip h3 {
  margin: 0 0 10px;
  font-size: 20px;
  letter-spacing: 0.15em;
}
.flip__front h3 {
  color: var(--g-head, #10454f);
}
.flip__tag {
  position: absolute;
  top: 22px;
  right: 22px;
  padding: 2px 12px;
  font-size: 12px;
  letter-spacing: 0.15em;
  color: var(--g-head, #10454f);
  border: 1px solid var(--g-pale, #cfdadc);
}
.flip__icon {
  width: 52px;
  height: 52px;
  padding: 11px;
  margin: 20px 0 18px;
  box-sizing: border-box;
  color: var(--g-head, #10454f);
  border: 1px solid var(--g-pale, #cfdadc);
  border-radius: 50%;
}
.flip__price {
  font-family: var(--font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--g-head, #10454f);
}
.flip__hint {
  margin-top: auto;
  padding-top: 18px;
  font-size: 13px;
  letter-spacing: 0.2em;
  color: var(--rinse-deep);
}
.flip__cover {
  position: absolute;
  inset: 0;
  width: 100%;
  background: transparent;
  border: 0;
  cursor: pointer;
}
.flip__cover:focus-visible {
  outline: 3px solid var(--rinse-deep);
  outline-offset: -3px;
}
.flip__back p {
  flex: 1;
  margin: 0 0 14px;
  font-size: 14px;
  line-height: 1.9;
  overflow-wrap: anywhere;
}
.flip__time {
  font-size: 14px;
}
.flip__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 18px;
}
.flip__book,
.flip__return {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  padding: 0 22px;
  font: inherit;
  font-size: 14px;
  letter-spacing: 0.1em;
  border: 1px solid var(--on-brand);
  border-radius: 999px;
  cursor: pointer;
}
.flip__book {
  color: var(--brand-fill);
  background: var(--on-brand);
  font-weight: 700;
  text-decoration: none;
}
.flip__return {
  color: var(--on-brand);
  background: transparent;
}
.flip__book:focus-visible,
.flip__return:focus-visible {
  outline: 3px solid var(--on-brand);
  outline-offset: 3px;
}
@media (prefers-reduced-motion: reduce) {
  .flip__inner,
  .flip__face,
  .flip--on .flip__front {
    transition: none;
  }
}
</style>
