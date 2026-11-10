<template>
  <!-- 邊打邊打勾，不用等送出才知道哪一條沒符合 -->
  <ul class="pw-rules">
    <li v-for="r in PASSWORD_RULES" :key="r.text" :class="{ ok: r.test(password || '') }">
      {{ r.test(password || '') ? '✓' : '・' }} {{ r.text }}
    </li>
  </ul>
</template>

<script setup>
import { PASSWORD_RULES } from '@/utils/password'

defineProps({ password: { type: String, default: '' } })
</script>

<style scoped>
.pw-rules {
  width: 100%;
  margin: 4px 0 0;
  padding: 0;
  list-style: none;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}
.pw-rules .ok { color: var(--el-color-success); }
</style>
