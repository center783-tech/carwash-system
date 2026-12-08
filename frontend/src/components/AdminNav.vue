<template>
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

        <nav class="menu__list" @click="menuOpen = false">
          <template v-if="authStore.isAdmin">
            <router-link to="/admin/reservations">預約管理</router-link>
            <router-link to="/admin/walk-in-orders">現場訂單</router-link>
            <router-link to="/admin/services">服務項目</router-link>
            <router-link to="/admin/employees">員工管理</router-link>
            <router-link to="/admin/zones">車位管理</router-link>
            <router-link to="/admin/closed-dates">休息日</router-link>
            <router-link to="/admin/coupons">優惠券</router-link>
            <router-link v-if="authStore.canManage" to="/admin/reports">營收報表</router-link>
            <router-link v-if="authStore.canManage" to="/admin/accounts">帳號管理</router-link>
            <router-link v-if="authStore.isHeadquarters" to="/admin/branches">分店管理</router-link>
          </template>
          <router-link v-else to="/admin/schedule">總班表</router-link>
        </nav>

        <el-button size="large" class="menu__btn" @click="handleLogout">登出</el-button>
      </div>
    </el-drawer>
  </header>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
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
  background: var(--ink);
  position: sticky;
  top: 0;
  z-index: 100;
}

.admin-nav__brand {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--paper);
  text-decoration: none;
  white-space: nowrap;
}

.admin-nav__spacer {
  flex: 1;
}

.admin-nav__user {
  color: var(--paper);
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
  color: var(--paper);
  background: transparent;
  border: 1px solid #b7c4c9;
  border-radius: 999px;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}
.admin-nav__logout-icon {
  transition: transform 0.2s ease;
}
.admin-nav__logout:hover {
  color: var(--ink);
  background: var(--paper);
  border-color: var(--paper);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.25);
}
.admin-nav__logout:hover .admin-nav__logout-icon {
  transform: translateX(2px);
}
.admin-nav__logout:focus-visible {
  outline: 2px solid var(--paper);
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
  color: var(--paper);
  background: transparent;
  border: 1px solid #b7c4c9;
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
  display: flex;
  flex-direction: column;
  flex: 1;
}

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

.menu__list a.router-link-active {
  color: var(--rinse-deep);
  font-weight: 600;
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

@media (max-width: 760px) {
  .admin-nav {
    gap: 8px;
    padding: 12px var(--nav-right, 16px) 12px var(--nav-left, 16px);
  }
  /* 手機寬度不夠：登出只留圖示，空間讓給分店與帳號；完整資訊在選單裡 */
  .admin-nav__logout {
    padding: 0 12px;
  }
  .admin-nav__logout-text {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip: rect(0 0 0 0);
  }
  .admin-nav__brand {
    font-size: 16px;
  }
  .admin-nav__branch {
    width: 112px;
  }
  .admin-nav__user {
    flex: 0 1 auto;
    min-width: 0;
    max-width: 22vw;
    font-size: 14px;
  }
}
</style>
