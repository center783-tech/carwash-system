<template>
  <div ref="layerEl" class="trail" aria-hidden="true" />
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { createBubbleTrailController } from '@/utils/bubbleTrail.js'

const layerEl = ref(null)
let controller

onMounted(() => {
  controller = createBubbleTrailController({ layer: layerEl.value })
  controller.start()
})

onBeforeUnmount(() => controller?.stop())
</script>

<style scoped>
.trail {
  position: fixed;
  inset: 0;
  z-index: 90;
  overflow: hidden;
  pointer-events: none;
}

/* 泡泡是程式產生的，拿不到 scoped 屬性，要用 :deep */
.trail :deep(.trail__bubble) {
  position: absolute;
  box-sizing: border-box;
  border: 1.5px solid var(--rinse);
  border-radius: 50%;
  background: radial-gradient(circle at 32% 30%, var(--surface, #fff) 0 12%, transparent 22%), var(--bubble-fill, rgba(255, 255, 255, 0.35));
}
</style>
