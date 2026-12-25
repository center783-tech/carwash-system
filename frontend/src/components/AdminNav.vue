<template>
  <!-- 寬螢幕：固定在左側的選單；平板與手機改用下面右側滑出的選單 -->
  <aside v-if="isWide" class="admin-side" :class="{ 'admin-side--mini': menu.mini }">
    <button
      type="button"
      class="admin-side__toggle"
      :aria-expanded="!menu.mini"
      :aria-label="menu.mini ? '展開選單' : '收窄選單'"
      :title="menu.mini ? '展開選單' : '收窄選單'"
      @click="toggleMini"
    >
      <el-icon><Expand v-if="menu.mini" /><Fold v-else /></el-icon>
      <span v-if="!menu.mini">收窄選單</span>
    </button>
    <AdminMenu class="admin-side__menu" uid="side" :mini="menu.mini" :closed="menu.closed" @toggle="toggleGroup" />
  </aside>

  <header ref="navEl" class="admin-nav">
    <router-link :to="authStore.isAdmin ? '/admin/dashboard' : '/admin/schedule'" class="admin-nav__brand">洗享快．後台</router-link>

    <div class="admin-nav__spacer" />

    <!-- 總部可切換分店（換了整頁重新載入，各頁資料都會依新的分店重抓）；店長與店員固定自己的分店 -->
    <el-select
      v-if="authStore.isHeadquarters && branches.length"
      :model-value="selectedBranch"
      class="admin-nav__branch"
      size="large"
      aria-label="切換分店"
      @change="changeBranch"
    >
      <el-option :value="0" label="全部分店" />
      <el-option v-for="b in branches" :key="b.id" :value="b.id" :label="b.name" />
    </el-select>
    <span v-else-if="ownBranchName" class="admin-nav__user">{{ ownBranchName }}</span>

    <span v-if="authStore.username" class="admin-nav__user">{{ authStore.username }}</span>
    <ThemeToggle />
    <button type="button" class="admin-nav__logout" @click="handleLogout">
      <svg class="admin-nav__logout-icon" viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
        <path d="M16 17l5-5-5-5" />
        <path d="M21 12H9" />
      </svg>
      <span class="admin-nav__logout-text">登出</span>
    </button>
    <button type="button" class="admin-nav__menu-btn" aria-label="開啟選單" @click="menuOpen = true">
      <span class="admin-nav__menu-icon" />
    </button>

    <el-drawer v-model="menuOpen" direction="rtl" :size="drawerSize" :with-header="false">
      <div class="menu">
        <div class="menu__top">
          <strong>後台選單</strong>
          <button type="button" class="menu__close" aria-label="關閉選單" @click="menuOpen = false">✕</button>
        </div>

        <div v-if="authStore.username" class="menu__user">
          <span class="menu__user-label">目前登入</span>
          <strong class="menu__user-name">{{ authStore.username }}</strong>
          <span v-if="authStore.isHeadquarters" class="menu__user-label">總部</span>
          <span v-else-if="ownBranchName" class="menu__user-label">{{ ownBranchName }}</span>
        </div>

        <AdminMenu class="menu__list" uid="drawer" :closed="menu.closed" @toggle="toggleGroup" @navigate="menuOpen = false" />

        <el-button size="large" class="menu__btn" @click="handleLogout">登出</el-button>
      </div>
    </el-drawer>
  </header>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { Expand, Fold } from '@element-plus/icons-vue'
import AdminMenu from '@/components/admin/AdminMenu.vue'
import ThemeToggle from '@/components/ThemeToggle.vue'
import { readMenuState, writeMenuState } from '@/utils/adminMenu'
import { useAdminAuthStore } from '@/store/auth'
import { useAlignNavWithPage } from '@/composables/useAlignNavWithPage'
import { listAllBranches, listBranches } from '@/api/branch'
import { getAdminBranchId, setAdminBranchId } from '@/utils/branchContext'

const router = useRouter()
const authStore = useAdminAuthStore()
const menuOpen = ref(false)
const navEl = ref(null)
useAlignNavWithPage(navEl)

const branches = ref([])
// 0 = 全部分店（el-select 不能用 null 當選項值）
const selectedBranch = ref(getAdminBranchId() ?? 0)
const ownBranchName = computed(() => branches.value.find((b) => b.id === authStore.branchId)?.name || '')

// 開合狀態：換頁（每頁各自掛一個 AdminNav）與重新整理後都從儲存讀回
const menu = reactive(readMenuState())

function toggleMini() {
  menu.mini = !menu.mini
  writeMenuState(menu)
  // 內容寬度變了，讓導覽列對齊與報表圖表重新量一次
  setTimeout(() => window.dispatchEvent(new Event('resize')), 250)
}

function toggleGroup(id) {
  menu.closed = menu.closed.includes(id) ? menu.closed.filter((x) => x !== id) : [...menu.closed, id]
  writeMenuState(menu)
}

// 1024px（含）以下的平板、手機維持原本的滑出選單
const wideQuery = window.matchMedia('(min-width: 1025px)')
const isWide = ref(wideQuery.matches)
function onWideChange(e) {
  isWide.value = e.matches
  if (e.matches) menuOpen.value = false
}
wideQuery.addEventListener('change', onWideChange)
onBeforeUnmount(() => wideQuery.removeEventListener('change', onWideChange))

onMounted(async () => {
  try {
    branches.value = authStore.isHeadquarters ? await listAllBranches() : await listBranches()
    // 選過的分店已被刪除或不存在時退回全部
    if (selectedBranch.value && !branches.value.some((b) => b.id === selectedBranch.value)) {
      setAdminBranchId(null)
      selectedBranch.value = 0
    }
  } catch {
    // 取不到分店清單時只是不顯示切換器，不影響其他功能
  }
})

function changeBranch(id) {
  setAdminBranchId(id || null)
  selectedBranch.value = id
  window.location.reload()
}

const drawerSize = computed(() => (window.innerWidth <= 760 ? '78%' : '320px'))

function handleLogout() {
  menuOpen.value = false
  authStore.logout()
  router.push('/admin/login')
}
</script>

<style scoped>
.admin-nav {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px var(--nav-right, 40px) 16px var(--nav-left, 40px);
  background: var(--chrome-bg);
  position: sticky;
  top: 0;
  z-index: 100;
}

.admin-nav__brand {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--chrome-text);
  text-decoration: none;
  white-space: nowrap;
}

.admin-nav__spacer {
  flex: 1;
}

.admin-nav__user {
  color: var(--chrome-text);
  max-width: 40vw;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.admin-nav__branch {
  width: 150px;
}

.admin-nav__logout {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding: 0 18px;
  font: inherit;
  font-size: 15px;
  letter-spacing: 0.04em;
  color: var(--chrome-text);
  background: transparent;
  border: 1px solid var(--on-ink-muted, #b7c4c9);
  border-radius: 999px;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}
.admin-nav__logout-icon {
  transition: transform 0.2s ease;
}
.admin-nav__logout:hover {
  color: var(--chrome-bg);
  background: var(--chrome-text);
  border-color: var(--chrome-text);
  box-shadow: var(--shadow-nav-hover, 0 4px 12px rgba(0, 0, 0, 0.25));
}
.admin-nav__logout:hover .admin-nav__logout-icon {
  transform: translateX(2px);
}
.admin-nav__logout:focus-visible {
  outline: 2px solid var(--chrome-text);
  outline-offset: 2px;
}
@media (prefers-reduced-motion: reduce) {
  .admin-nav__logout,
  .admin-nav__logout-icon {
    transition: none;
  }
}

.admin-nav__menu-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 44px;
  min-height: 44px;
  padding: 0 14px;
  font: inherit;
  font-size: 15px;
  color: var(--chrome-text);
  background: transparent;
  border: 1px solid var(--on-ink-muted, #b7c4c9);
  border-radius: 999px;
  cursor: pointer;
}

.admin-nav__menu-icon,
.admin-nav__menu-icon::before,
.admin-nav__menu-icon::after {
  display: block;
  width: 16px;
  height: 2px;
  background: currentColor;
  border-radius: 2px;
}
.admin-nav__menu-icon {
  position: relative;
}
.admin-nav__menu-icon::before,
.admin-nav__menu-icon::after {
  content: '';
  position: absolute;
  left: 0;
}
.admin-nav__menu-icon::before {
  top: -5px;
}
.admin-nav__menu-icon::after {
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
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
.menu__list :deep(.amenu__link) {
  min-height: 52px;
  font-size: 17px;
}
.menu__list :deep(.amenu__head) {
  font-size: 14px;
}

.menu__btn {
  width: 100%;
  margin-top: 16px;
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
  color: var(--ink);
  opacity: 0.7;
}
.menu__user-name {
  color: var(--ink);
  word-break: break-all;
}

.admin-side {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: 101;
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  width: var(--admin-side-w, 216px);
  padding: 12px 10px;
  background: var(--surface, #fff);
  border-right: 1px solid var(--paper-dim);
}
.admin-side__toggle {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 44px;
  margin-bottom: 8px;
  font: inherit;
  font-size: 14px;
  color: var(--ink);
  background: var(--paper);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.admin-side__toggle:hover {
  border-color: var(--rinse);
}
.admin-side__toggle:focus-visible {
  outline: 2px solid var(--rinse-deep);
  outline-offset: 2px;
}
.admin-side__menu {
  flex: 1;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
}

@media (min-width: 1025px) {
  .admin-nav__menu-btn {
    display: none;
  }
}

@media (max-width: 760px) {
  .admin-nav {
    gap: 8px;
    padding: 12px var(--nav-right, 16px) 12px var(--nav-left, 16px);
  }
  /* 手機不放登出按鈕（空間讓給分店與帳號），改從選單登出 */
  .admin-nav__logout {
    display: none;
  }
  .admin-nav__brand {
    font-size: 16px;
  }
  .admin-nav__branch {
    width: 112px;
  }
  /* 帳號與分店名在右側選單裡看得到，上方空間留給分店切換與深淺色開關 */
  .admin-nav__user {
    display: none;
  }
}
</style>

<!-- 不加 scoped：側邊選單在時，整個頁面讓出左邊的寬度（收窄後右邊內容跟著變寬） -->
<style>
@media screen and (min-width: 1025px) {
  #app:has(.admin-side) {
    --admin-side-w: 216px;
    padding-left: var(--admin-side-w);
    transition: padding-left 0.2s ease;
  }
  #app:has(.admin-side--mini) {
    --admin-side-w: 68px;
  }
}
@media print {
  .admin-side {
    display: none !important;
  }
}
@media (prefers-reduced-motion: reduce) {
  #app:has(.admin-side) {
    transition: none;
  }
}
</style>
