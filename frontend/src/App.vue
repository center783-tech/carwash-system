<template>
  <el-config-provider :locale="zhTw">
    <NavBar v-if="showNavBar" />
    <router-view />
    <BubbleTrail v-if="showBubbleTrail" />
    <!-- 沒有導覽列的頁面（登入、註冊、忘記密碼等）開關固定在右上角；後台頁面的開關在 AdminNav -->
    <ThemeToggle v-if="floatingToggle" class="floating-toggle" />
    <ToastStack />
  </el-config-provider>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import zhTw from 'element-plus/es/locale/lang/zh-tw'
import NavBar from '@/components/NavBar.vue'
import ToastStack from '@/components/ToastStack.vue'
import ThemeToggle from '@/components/ThemeToggle.vue'
import BubbleTrail from '@/components/BubbleTrail.vue'
import { isBubbleTrailRoute } from '@/utils/bubbleTrail.js'

const route = useRoute()
// 登入/註冊頁跟後台（有自己的導覽列）不顯示這個會員端 NavBar
const showNavBar = computed(() => !route.meta.hideNavBar)
const floatingToggle = computed(() => route.meta.hideNavBar && !route.meta.requiresAuth)
const showBubbleTrail = computed(() => isBubbleTrailRoute(route.path, route.matched.length))
</script>

<style scoped>
.floating-toggle {
  position: absolute;
  top: calc(8px + env(safe-area-inset-top));
  right: 12px;
  z-index: 200;
  /* 按鈕本身透明，不在照片上蓋出一塊色塊 */
  --toggle-focus: #7fd0de;
}
</style>
