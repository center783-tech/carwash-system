<template>
  <header ref="navEl" class="nav" :class="{ 'nav--member': authStore.isLoggedIn, 'nav--home': route.name === 'Home', 'nav--solid': header.solid, 'nav--small': header.small, 'nav--hidden': header.hidden }">
    <div class="nav__lead">
      <router-link to="/" class="nav__brand">洗享快</router-link>
      <BranchSelect compact :locked="authStore.isLoggedIn" reload class="nav__branch" />
    </div>

    <div class="nav__spacer" />

    <MemberMenu v-if="authStore.isLoggedIn" :coupon-count="unusedCoupons" class="nav__member-menu" />
    <span v-if="authStore.isLoggedIn" class="nav__user">{{ authStore.username }}</span>
    <ThemeToggle class="nav__theme" />
    <button v-if="authStore.isLoggedIn" type="button" class="nav__btn nav-wash nav__logout" @click="handleLogout">登出</button>
    <button v-else type="button" class="nav__btn nav-wash nav__login" @click="go('/login')"><span class="nav__login-lead">立即</span>登入</button>
    <button type="button" class="nav__btn nav-wash nav__menu-btn" aria-label="開啟選單" @click="menuOpen = true">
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
/* 最頂端沒有底色，離開最頂端（nav--solid）才有。字色、滑過的底色都由下面的變數決定，選單與開關跟著用 */
.nav {
  --nav-hover: rgba(20, 96, 110, 0.12);
  --nav-hover-flat: #dbe7e9;
  /* 開關：透明底、細框，球與月亮和字同色（只改導覽列裡的，後台與登入頁不受影響） */
  --toggle-track: transparent;
  --toggle-edge: currentColor;
  --toggle-sun: currentColor;
  --toggle-moon: currentColor;
  --toggle-focus: currentColor;

  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px var(--nav-right, 40px) 16px var(--nav-left, 40px);
  color: var(--ink);
  background-color: transparent;
  position: sticky;
  top: 0;
  z-index: 100;
  transition: transform 0.35s, padding-top 0.3s, padding-bottom 0.3s, color 0.25s, background-color 0.25s, box-shadow 0.25s;
}
html.dark .nav {
  --nav-hover: rgba(255, 255, 255, 0.14);
  --nav-hover-flat: #2b3a47;
}
/* 首頁：浮在主圖上，不佔版面高度，主圖才會延伸到後面；縮小時內容也不會跳 */
.nav--home {
  position: fixed;
  left: 0;
  right: 0;
}
html .nav--home:not(.nav--solid) {
  --nav-hover: rgba(255, 255, 255, 0.2);
  --nav-hover-flat: #3d5257;
  color: #fff;
}
.nav--solid {
  background-color: var(--paper);
  box-shadow: var(--shadow-card);
}
/* 首頁往下捲：縮小，再捲就收起 */
.nav--small {
  padding-top: 8px;
  padding-bottom: 8px;
}
.nav--small .nav__brand {
  font-size: 19px;
}
/* 只有收起時才加 transform：平常加了會讓裡面的手機選單跟著定位錯掉 */
.nav--hidden {
  transform: translateY(-100%);
}
/* 切換深淺色時有自己的畫圓轉場，導覽列要和頁面同時換色 */
html:active-view-transition .nav {
  transition: none;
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
  color: inherit;
  text-decoration: none;
  letter-spacing: 0.02em;
}
/* 空間不夠時只縮短分店名與帳號（加刪節號），標誌和按鈕不縮、不折行 */
.nav__brand,
.nav__btn {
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
  color: inherit;
  text-overflow: ellipsis;
}
/* 訪客的分店下拉：透明底、細框線，字和箭頭跟著導覽列 */
.nav__branch :deep(.el-select__wrapper) {
  background-color: transparent;
  border-radius: 0;
  box-shadow: 0 0 0 1px currentColor inset;
  color: inherit;
}
.nav__branch :deep(.el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 2px currentColor inset;
}
.nav__branch :deep(.el-select__placeholder),
.nav__branch :deep(.el-select__suffix),
.nav__branch :deep(.el-select__caret) {
  color: inherit;
}

.nav__spacer {
  flex: 1;
}

/* 手機與平板：這一層不存在，店名和分店照原本的方式排 */
.nav__lead {
  display: contents;
}

.nav__user {
  font-weight: 400;
  min-width: 0;
  max-width: 40vw;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nav__theme {
  color: inherit;
}

/* 登出、登入、手機選單：平常只有字，滑過或鍵盤聚焦才有模糊底（.nav-wash） */
.nav__btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 44px;
  min-height: 44px;
  padding: 0 14px;
  font: inherit;
  font-size: 15px;
  font-weight: 400;
  color: inherit;
  background: transparent;
  border: 0;
  border-radius: 0;
  cursor: pointer;
}
/* 按鈕沒有框，最右邊那顆的字要對齊頁面內容，不是對齊看不見的按鈕邊 */
.nav__btn:last-of-type {
  margin-right: -14px;
}
.nav__branch :deep(.el-select__wrapper:hover),
.nav__branch :deep(.el-select__wrapper.is-focused) {
  background-color: var(--nav-hover);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
}
.nav__btn:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: -2px;
}
/* 不支援模糊的瀏覽器改用實色，字才不會和照片混在一起 */
@supports not ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px))) {
  .nav,
  html.dark .nav,
  html .nav--home:not(.nav--solid) {
    --nav-hover: var(--nav-hover-flat);
  }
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
  color: var(--ink); /* 抽屜在 header 裡，不能跟著主圖上的白字 */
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
  .nav__branch {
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
  .nav__logout {
    margin-right: -14px;
  }
  .nav--member .nav__branch {
    width: auto;
  }
  /* 分店名和「洗享快」的字底切齊，不是上下置中 */
  .nav__lead {
    display: flex;
    flex: none;
    align-items: baseline;
    gap: inherit;
  }
  .nav {
    --brand-text: 22px;
  }
  .nav--small {
    --brand-text: 19px;
  }
  .nav__brand {
    line-height: 1.4;
  }
  /* 字的底緣在基線下方約 0.11 個字高，字級不同時光對齊基線會差 1～2px，用 top 補上；
     上下負邊距讓下拉框的高度不影響「洗享快」的位置 */
  .nav__branch {
    --branch-text: 16px;
    position: relative;
    top: calc((var(--brand-text) - var(--branch-text)) * 0.11);
    margin-block: -20px;
    font-size: var(--branch-text);
    line-height: 1.4;
  }
  .nav:not(.nav--member) .nav__branch {
    --branch-text: 14px;
  }
  .nav__branch :deep(.el-select__wrapper) {
    min-height: 40px;
    font-size: inherit;
    line-height: inherit;
  }
  .nav__branch :deep(.el-select) {
    display: block;
  }
  /* 顯示的分店名原本是絕對定位，不會被當成基線；放回一般排列才能和「洗享快」對齊 */
  .nav__branch :deep(.el-select__placeholder) {
    position: static;
    transform: none;
  }
}
/* 其他頁在較窄的電腦畫面，右邊扣掉捲軸只剩 9px，按鈕不能往外推超過這個寬度，否則整頁會多出橫向捲動 */
@media (min-width: 901px) and (max-width: 1160px) {
  .nav:not(.nav--home) .nav__btn:last-of-type,
  .nav:not(.nav--home) .nav__logout {
    margin-right: -8px;
  }
}
/* 電腦畫面的字級：1101px 起隨視窗放大，1440px 以上固定在最大；1100px 以下和手機維持原字級，才不會折行 */
@media (min-width: 1101px) {
  .nav {
    --grow: clamp(0px, 100vw - 1101px, 339px);
    --nav-brand: calc(24px + var(--grow) * 12 / 339); /* 24 → 36 */
    --nav-text: calc(17px + var(--grow) * 9 / 339); /* 17 → 26 */
    --nav-hit: calc(44px + var(--grow) * 6 / 339); /* 按鈕高度 44 → 50 */
  }
  .nav {
    --brand-text: var(--nav-brand);
  }
  .nav.nav--small {
    --brand-text: calc(var(--nav-brand) * 0.875);
  }
  .nav .nav__brand {
    font-size: var(--brand-text);
  }
  .nav__btn,
  .nav__user,
  .nav__member-menu :deep(.mm__tab) {
    font-size: var(--nav-text);
    line-height: 1.4;
  }
  /* 分店名：會員 16 → 20、訪客的下拉 14 → 20，起點和窄畫面相同才不會跳 */
  .nav--member .nav__branch {
    --branch-text: calc(16px + var(--grow) * 4 / 339);
  }
  .nav:not(.nav--member) .nav__branch {
    --branch-text: calc(14px + var(--grow) * 6 / 339);
  }
  .nav__btn,
  .nav__member-menu :deep(.mm__tab) {
    min-height: var(--nav-hit);
  }
}
/* 首頁留白比其他頁多，較窄的電腦畫面把間距收一點，帳號才不會被擠掉 */
@media (min-width: 901px) and (max-width: 1100px) {
  .nav--home.nav--member {
    gap: 10px;
  }
  .nav--home .nav__member-menu :deep(.mm__tab) {
    padding: 0 14px;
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
  .nav__btn:last-of-type {
    margin-right: -8px;
  }
}
</style>

<!-- 選單按鈕（MemberMenu）和登出、登入共用，所以不加 scoped -->
<style>
/* 模糊底由上往下蓋滿按鈕，離開時往上收 */
.nav-wash {
  position: relative;
  z-index: 0;
}
.nav-wash::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background: var(--nav-hover);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
  clip-path: inset(0 0 100% 0);
  transition: clip-path 0.18s ease-in;
}
.nav-wash:hover::before,
.nav-wash:focus-visible::before,
.nav-wash--on::before {
  clip-path: inset(0);
  transition: clip-path 0.25s ease-out;
}
@media (prefers-reduced-motion: reduce) {
  .nav-wash.nav-wash::before {
    transition: none;
  }
}
</style>
