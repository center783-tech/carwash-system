<template>
  <nav class="amenu" :class="{ 'amenu--mini': mini }" aria-label="後台功能">
    <div v-for="group in groups" :key="group.id" class="amenu__group">
      <button
        v-if="!mini"
        type="button"
        class="amenu__head"
        :class="{ 'is-current': isCurrentGroup(group, route.path) }"
        :aria-expanded="isOpen(group)"
        :aria-controls="`${uid}-${group.id}`"
        @click="emit('toggle', group.id)"
      >
        <span class="amenu__head-text">{{ group.label }}</span>
        <span v-if="isCurrentGroup(group, route.path)" class="amenu__here">目前位置</span>
        <el-icon class="amenu__arrow"><ArrowDown /></el-icon>
      </button>
      <ul v-show="mini || isOpen(group)" :id="`${uid}-${group.id}`" class="amenu__list">
        <li v-for="item in group.items" :key="item.to">
          <!-- 收窄時只剩圖示：滑鼠移上去或鍵盤聚焦顯示名稱 -->
          <el-tooltip :content="item.label" placement="right" :disabled="!mini" :trigger="['hover', 'focus']">
            <router-link :to="item.to" class="amenu__link" :aria-label="mini ? item.label : undefined" @click="emit('navigate')">
              <el-icon class="amenu__icon"><component :is="ICONS[item.icon]" /></el-icon>
              <span v-if="!mini">{{ item.label }}</span>
            </router-link>
          </el-tooltip>
        </li>
      </ul>
    </div>
  </nav>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import {
  ArrowDown, Calendar, CircleClose, DataBoard, Discount, Lock, OfficeBuilding,
  SetUp, Tickets, Timer, TrendCharts, User, UserFilled, Van
} from '@element-plus/icons-vue'
import { useAdminAuthStore } from '@/store/auth'
import { visibleMenu, isCurrentGroup } from '@/utils/adminMenu'

const ICONS = {
  Calendar, CircleClose, DataBoard, Discount, Lock, OfficeBuilding,
  SetUp, Tickets, Timer, TrendCharts, User, UserFilled, Van
}

const props = defineProps({
  mini: { type: Boolean, default: false },
  closed: { type: Array, required: true },
  uid: { type: String, required: true }
})
const emit = defineEmits(['toggle', 'navigate'])

const route = useRoute()
const authStore = useAdminAuthStore()
const groups = computed(() => visibleMenu(authStore))
const isOpen = (group) => !props.closed.includes(group.id)
</script>

<style scoped>
.amenu__group + .amenu__group {
  margin-top: 4px;
}
.amenu--mini .amenu__group + .amenu__group {
  padding-top: 4px;
  border-top: 1px solid var(--paper-dim);
}
.amenu__head {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-height: 44px;
  padding: 0 10px;
  font: inherit;
  font-size: 13px;
  letter-spacing: 0.08em;
  color: var(--el-color-info);
  text-align: left;
  background: none;
  border: none;
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.amenu__head.is-current {
  color: var(--rinse-deep);
  font-weight: 700;
}
.amenu__head-text {
  flex: 1;
}
.amenu__here {
  font-size: 11px;
  letter-spacing: 0;
  padding: 1px 6px;
  border: 1px solid currentColor;
  border-radius: 999px;
}
.amenu__arrow {
  transition: transform 0.2s ease;
}
.amenu__head[aria-expanded='false'] .amenu__arrow {
  transform: rotate(-90deg);
}
.amenu__list {
  margin: 0;
  padding: 0;
  list-style: none;
}
.amenu__link {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 44px;
  padding: 0 12px;
  color: var(--ink);
  text-decoration: none;
  white-space: nowrap;
  border-radius: var(--radius-sm);
}
.amenu--mini .amenu__link {
  justify-content: center;
  padding: 0;
}
.amenu__icon {
  flex-shrink: 0;
  font-size: 19px;
}
.amenu__link:hover,
.amenu__head:hover {
  background: var(--paper);
}
.amenu__link.router-link-active {
  color: var(--rinse-deep);
  font-weight: 700;
  background: var(--el-color-primary-light-9);
}
.amenu__link:focus-visible,
.amenu__head:focus-visible {
  outline: 2px solid var(--rinse-deep);
  outline-offset: -2px;
}
@media (prefers-reduced-motion: reduce) {
  .amenu__arrow {
    transition: none;
  }
}
</style>
