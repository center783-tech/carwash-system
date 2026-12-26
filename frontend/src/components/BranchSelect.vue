<template>
  <!-- 只有一間營業中的分店時不顯示；已登入的會員帳號屬於某間分店，只顯示名稱不能切換 -->
  <div v-if="branches.length > 1" class="branch-select" :class="{ 'branch-select--compact': compact }">
    <span v-if="locked" class="branch-select__name">{{ currentName }}</span>
    <el-select
      v-else
      :model-value="selected"
      :size="compact ? 'default' : 'large'"
      :popper-class="compact ? 'branch-popper' : ''"
      :show-arrow="!compact"
      aria-label="選擇分店"
      @change="onChange"
    >
      <el-option v-for="b in branches" :key="b.id" :label="b.name" :value="b.id" />
    </el-select>
    <p v-if="!compact && !locked && current?.address" class="branch-select__hint">{{ current.address }}</p>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { listBranches } from '@/api/branch'
import { getMemberBranchId, setMemberBranchId } from '@/utils/branchContext'

const props = defineProps({
  // 縮小版（導覽列用）
  compact: { type: Boolean, default: false },
  // 已登入：只顯示自己的分店
  locked: { type: Boolean, default: false },
  // 換分店後整頁重新載入（導覽列用，讓頁面資料換成新分店的）
  reload: { type: Boolean, default: false }
})
const emit = defineEmits(['change'])

const branches = ref([])
const selected = ref(getMemberBranchId())
const current = computed(() => branches.value.find((b) => b.id === selected.value))
const currentName = computed(() => current.value?.name || '')

onMounted(async () => {
  try {
    branches.value = await listBranches()
  } catch {
    return
  }
  // 沒選過、或選過的分店已停用：預設第一間（總店排序最前面）
  if (branches.value.length && !branches.value.some((b) => b.id === selected.value)) {
    selected.value = branches.value[0].id
    setMemberBranchId(selected.value)
    emit('change', selected.value)
  }
})

function onChange(id) {
  selected.value = id
  setMemberBranchId(id)
  emit('change', id)
  if (props.reload) window.location.reload()
}
</script>

<style scoped>
.branch-select {
  width: 100%;
  margin-bottom: 16px;
}
.branch-select--compact {
  width: 150px;
  margin-bottom: 0;
}
.branch-select__name {
  color: var(--ink);
  white-space: nowrap;
}
.branch-select__hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

<!-- 下拉面板掛在 body 底下，scoped 樣式碰不到 -->
<style>
html .el-popper.branch-popper {
  --el-bg-color-overlay: var(--surface);
  --el-fill-color-light: transparent;
  --el-border-radius-base: 0;
  border: 0;
  border-radius: 0;
  background: var(--surface);
}
html .branch-popper .el-select-dropdown__item.is-hovering {
  background: none;
  color: var(--rinse-deep);
  text-decoration: underline;
  text-underline-offset: 3px;
}
</style>
