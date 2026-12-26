<template>
  <header ref="navEl" class="nav" :class="{ 'nav--member': authStore.isLoggedIn, 'nav--home': route.name === 'Home', 'nav--small': header.small, 'nav--hidden': header.hidden }">
    <router-link to="/" class="nav__brand">洗享快</router-link>

    <MemberMenu v-if="authStore.isLoggedIn" :coupon-count="unusedCoupons" class="nav__member-menu" />

    <div class="nav__spacer" />

    <BranchSelect compact :locked="authStore.isLoggedIn" reload class="nav__branch" />
    <span v-if="authStore.isLoggedIn" class="nav__user">{{ authStore.username }}</span>
    <button v-if="authStore.isLoggedIn" type="button" class="nav__logout" @click="handleLogout">
      <svg class="nav__logout-icon" viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
        <path d="M16 17l5-5-5-5" />
        <path d="M21 12H9" />
      </svg>
      <span class="nav__logout-text">登出</span>
    </button>
    <button v-else type="button" class="nav__login" @click="go('/login')"><span class="nav__login-lead">立即</span>登入</button>
    <ThemeToggle />
    <button type="button" class="nav__menu-btn" aria-label="開啟選單" @click="menuOpen = true">
      <span class="nav__menu-icon" />
    </button>

    <el-drawer v-model="menuOpen" direction="rtl" :size="drawerSize" :with-header="false" class="nav-drawer">
      <div class="menu">
        <div class="menu__top">
          <strong>選單</strong>
          <button type="button" class="menu__close" aria-label="關閉選單" @click="menuOpen = false">✕</button>
        </div>

        <div v-if="authStore.isLoggedIn" class="menu__user">
          <span class="menu__user-label">目前登入</span>
          <strong class="menu__user-name">{{ authStore.username }}</strong>
        </div>

        <nav class="menu__list" @click="menuOpen = false">
          <router-link to="/services">服務項目</router-link>
          <router-link v-if="authStore.isLoggedIn" to="/reservations">我的預約</router-link>
          <router-link v-if="authStore.isLoggedIn" to="/vehicles">我的車輛</router-link>
          <router-link v-if="authStore.isLoggedIn" to="/coupons">
            優惠券<template v-if="unusedCoupons > 0">(<span class="menu__count">{{ unusedCoupons }}</span>)</template>
          </router-link>
          <router-link to="/customer-reviews">顧客評價</router-link>
          <router-link v-if="authStore.isLoggedIn" to="/reviews">我的評價</router-link>
          <router-link to="/#about">關於我們</router-link>
          <router-link v-if="authStore.isLoggedIn" to="/profile">個人資料</router-link>
        </nav>

        <div class="menu__auth">
          <template v-if="authStore.isLoggedIn">
            <el-button size="large" class="menu__btn" @click="handleLogout">登出</el-button>
          </template>
          <template v-else>
            <el-button size="large" class="menu__btn" @click="go('/login')">登入</el-button>
            <el-button size="large" type="primary" class="menu__btn" @click="go('/register')">立即註冊</el-button>
          </template>
        </div>
      </div>
    </el-drawer>
  </header>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/store/auth'
import { useAlignNavWithPage } from '@/composables/useAlignNavWithPage'
import BranchSelect from '@/components/BranchSelect.vue'
import MemberMenu from '@/components/MemberMenu.vue'
import ThemeToggle from '@/components/ThemeToggle.vue'
import { useUnusedCoupons } from '@/composables/useUnusedCoupons'
import { useSmartHeader } from '@/composables/useSmartHeader'

const router = useRouter()
const authStore = useAuthStore()
const menuOpen = ref(false)
const navEl = ref(null)
useAlignNavWithPage(navEl)
const route = useRoute()
const header = useSmartHeader(navEl, computed(() => route.name === 'Home'), menuOpen)
const { count: unusedCoupons } = useUnusedCoupons()

// 手機上選單佔大部分寬度，桌機固定 320px
const drawerSize = computed(() => (window.innerWidth <= 760 ? '78%' : '320px'))

function go(path) {
  menuOpen.value = false
  router.push(path)
}

function handleLogout() {
  menuOpen.value = false
  authStore.logout()
  router.push('/login')
}
</script>

<style scoped>
.nav {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px var(--nav-right, 40px) 16px var(--nav-left, 40px);
  background: var(--paper);
  border-bottom: 1px solid var(--paper-dim);
  position: sticky;
  top: 0;
  z-index: 100;
}

/* 首頁往下捲：縮小（少掉的高度用 margin 補回來，內容才不會跳），再捲就收起 */
.nav {
  transition: transform 0.35s, padding-top 0.3s, padding-bottom 0.3s, margin-bottom 0.3s;
}
.nav--small {
  padding-top: 8px;
  padding-bottom: 8px;
  margin-bottom: 16px;
  box-shadow: var(--shadow-card);
}
.nav--small .nav__brand {
  font-size: 19px;
}
/* 只有收起時才加 transform：平常加了會讓裡面的手機選單跟著定位錯掉 */
.nav--hidden {
  transform: translateY(-100%);
}
@media (prefers-reduced-motion: reduce) {
  .nav {
    transition: none;
  }
}

.nav__brand {
  font-family: var(--font-display);
  font-size: 22px;
  font-weight: 700;
  color: var(--ink);
  text-decoration: none;
  letter-spacing: 0.02em;
}
/* 空間不夠時只縮短分店名與帳號（加刪節號），標誌和按鈕不縮、不折行 */
.nav__brand,
.nav__login,
.nav__logout,
.nav__menu-btn {
  flex: none;
  white-space: nowrap;
}
.nav__branch {
  flex: 0 1 150px;
  min-width: 0;
}
.nav__branch :deep(.branch-select__name) {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
}

.nav__spacer {
  flex: 1;
}

.nav__user {
  color: var(--ink);
  font-weight: 500;
  min-width: 0;
  max-width: 40vw;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nav__logout {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding: 0 18px;
  font: inherit;
  font-size: 15px;
  letter-spacing: 0.04em;
  color: var(--ink);
  background: transparent;
  border: 1px solid color-mix(in srgb, var(--ink) 35%, transparent);
  border-radius: 999px;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}
.nav__logout-icon {
  transition: transform 0.2s ease;
}
.nav__logout:hover {
  color: var(--paper);
  background: var(--ink);
  border-color: var(--ink);
  box-shadow: 0 4px 12px color-mix(in srgb, var(--ink) 22%, transparent);
}
.nav__logout:hover .nav__logout-icon {
  transform: translateX(2px);
}
.nav__logout:focus-visible {
  outline: 2px solid var(--rinse-deep);
  outline-offset: 2px;
}
@media (prefers-reduced-motion: reduce) {
  .nav__logout,
  .nav__logout-icon {
    transition: none;
  }
}

/* 未登入時的主要動作，用品牌色實心按鈕跟「選單」區隔 */
.nav__login {
  min-height: 44px;
  padding: 0 18px;
  font: inherit;
  font-size: 15px;
  font-weight: 600;
  color: #fff;
  background: var(--brand-fill);
  border: 1px solid var(--brand-fill);
  border-radius: 999px;
  cursor: pointer;
  white-space: nowrap;
}
.nav__login:hover {
  filter: brightness(1.08);
}

.nav__menu-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 44px;
  min-height: 44px;
  padding: 0 14px;
  font: inherit;
  font-size: 15px;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: 999px;
  cursor: pointer;
}

/* 三條線的選單圖示 */
.nav__menu-icon,
.nav__menu-icon::before,
.nav__menu-icon::after {
  display: block;
  width: 16px;
  height: 2px;
  background: currentColor;
  border-radius: 2px;
}
.nav__menu-icon {
  position: relative;
}
.nav__menu-icon::before,
.nav__menu-icon::after {
  content: '';
  position: absolute;
  left: 0;
}
.nav__menu-icon::before {
  top: -5px;
}
.nav__menu-icon::after {
  top: 5px;
}

.menu {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.menu__top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 18px;
  margin-bottom: 8px;
}

.menu__close {
  width: 44px;
  height: 44px;
  font-size: 18px;
  color: var(--ink);
  background: none;
  border: none;
  cursor: pointer;
}

.menu__list {
  display: flex;
  flex-direction: column;
  flex: 1;
}

/* 每個選項至少 52px 高，手指好點 */
.menu__list a {
  display: flex;
  align-items: center;
  min-height: 52px;
  padding: 0 8px;
  font-size: 17px;
  color: var(--ink);
  text-decoration: none;
  border-bottom: 1px solid var(--paper-dim);
}

.menu__list a.router-link-exact-active {
  color: var(--rinse-deep);
  font-weight: 600;
}

/* 優惠券尚未使用的張數：全形括號包住的紅色數字，用 Arial、一般字重 */
.menu__count {
  font-family: Arial, sans-serif;
  font-weight: 400;
  color: var(--count-red, #c81e1e);
}

.menu__auth {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-top: 16px;
}

.menu__btn {
  width: 100%;
  margin: 0 !important;
}

.menu__user {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-bottom: 12px;
  padding: 12px 14px;
  background: var(--paper-dim);
  border-radius: 12px;
}
.menu__user-label {
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.menu__user-name {
  color: var(--ink);
  word-break: break-all;
}

/* 電腦版登入後用上方選單，取代右邊的抽屜按鈕；窄螢幕維持原本的手機選單 */
@media (min-width: 901px) {
  /* 首頁以外，電腦版每一頁的導覽列位置都一樣（不跟各頁內容寬度對齊），換頁時選單才不會跳 */
  /* 用視窗寬度算，有沒有捲軸都一樣；右邊扣掉捲軸寬（100vw - 100%），按鈕才不會左右移 */
  .nav {
    padding-left: max(24px, calc((100vw - 1100px) / 2));
    padding-right: calc(max(24px, (100vw - 1100px) / 2) - (100vw - 100%));
  }
  /* 首頁內容是滿版、左右各留 8vw（Home.vue 的 .hero、.section），導覽列跟著對齊 */
  .nav--home {
    padding-left: 8vw;
    padding-right: 8vw;
  }
  .nav__brand,
  .nav__member-menu,
  .nav__branch,
  .nav__login {
    flex: none;
    white-space: nowrap;
  }
  /* 帳號太長時只縮這一格 */
  .nav__user {
    min-width: 0;
    max-width: 16em;
  }
  .nav--member .nav__menu-btn {
    display: none;
  }
  .nav__member-menu {
    margin-left: 8px;
  }
}
/* 首頁留白比其他頁多，較窄的電腦畫面把間距收一點，帳號才不會被擠掉 */
@media (min-width: 901px) and (max-width: 1100px) {
  .nav--home.nav--member {
    gap: 10px;
  }
  .nav--home .nav__member-menu {
    margin-left: 0;
  }
  .nav--home .nav__member-menu :deep(.mm__tab) {
    padding: 0 16px;
  }
}
@media (max-width: 900px) {
  .nav__member-menu {
    display: none;
  }
}

@media (max-width: 760px) {
  .nav {
    gap: 8px;
    padding: 12px var(--nav-right, 16px) 12px var(--nav-left, 16px);
  }
  /* 手機的導覽列捲動後高度不變，不用補高度，補了內容反而會往下跳 */
  .nav--small {
    margin-bottom: 0;
  }
  /* 手機不放登出按鈕（空間讓給使用者名稱），改從選單登出 */
  .nav__logout {
    display: none;
  }
  .nav__brand {
    font-size: 19px;
    white-space: nowrap;
  }
  .nav__user {
    flex: 0 1 auto;
    min-width: 0;
    max-width: 28vw;
    font-size: 14px;
  }
  .nav__login {
    padding: 0 14px;
  }
  .nav__login-lead {
    display: none;
  }
  /* 會員的分店欄只佔名稱需要的寬度；不夠時先縮分店名（至少留一個字加刪節號），再縮帳號 */
  .nav--member .nav__branch {
    flex: 0 1000 auto;
    width: auto;
    min-width: 2.5em;
  }
}

/* 訪客的分店要能切換：間距與內距收一點，下拉裡的分店名才看得到 */
@media (max-width: 480px) {
  .nav:not(.nav--member) {
    gap: 4px;
  }
  /* 彈性空格本身也會多佔一個間距，改由分店欄往右推 */
  .nav:not(.nav--member) .nav__spacer {
    display: none;
  }
  .nav:not(.nav--member) .nav__branch {
    margin-left: auto;
  }
  .nav:not(.nav--member) .nav__login {
    padding: 0 8px;
    font-size: 14px;
  }
  /* 開關的軌道是 48px，只收掉外框左右的留白 */
  .nav:not(.nav--member) > .tt {
    width: 48px;
  }
  .nav__branch :deep(.el-select__wrapper) {
    gap: 4px;
    padding-left: 6px;
    padding-right: 6px;
    font-size: 13px;
  }
}

/* 很窄的手機：多了深淺色開關，間距收一點才不會超出畫面 */
@media (max-width: 360px) {
  .nav {
    gap: 4px;
    padding-left: 10px;
    padding-right: 10px;
  }
  .nav__login {
    padding: 0 10px;
    font-size: 14px;
  }
  .nav__menu-btn {
    padding: 0;
  }
}
</style>
