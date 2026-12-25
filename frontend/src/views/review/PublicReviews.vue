<template>
  <div class="page-container">
    <header class="page-header">
      <span class="eyebrow">REVIEWS</span>
      <h2>顧客評價</h2>
      <p>每則評價都來自一筆已完成的訂單，會員帳號只顯示部分字元。</p>
    </header>

    <!-- 平均分數與各星等分布 -->
    <section v-if="summary" class="summary">
      <div class="summary__score">
        <strong>{{ summary.totalCount ? summary.averageRating.toFixed(1) : '—' }}</strong>
        <el-rate :model-value="summary.averageRating" disabled allow-half />
        <span>共 {{ summary.totalCount }} 則評價</span>
      </div>
      <div class="summary__bars">
        <div v-for="star in [5, 4, 3, 2, 1]" :key="star" class="bar">
          <span class="bar__label">{{ star }} 星</span>
          <div class="bar__track"><div class="bar__fill" :style="{ width: percent(star) + '%' }" /></div>
          <span class="bar__count">{{ summary.ratingCounts[star] || 0 }}</span>
        </div>
      </div>
    </section>

    <div v-if="total > 0" class="pager">
      <el-button :disabled="page <= 0 || loading" @click="goPage(page - 1)">‹ 上一頁</el-button>
      <span class="pager__info">第 {{ page + 1 }} / {{ totalPages }} 頁</span>
      <el-button :disabled="page + 1 >= totalPages || loading" @click="goPage(page + 1)">下一頁 ›</el-button>
    </div>

    <div v-loading="loading" class="review-list">
      <article v-for="r in reviews" :key="r.id" class="review">
        <div class="review__head">
          <span class="review__user">{{ r.maskedUsername }}</span>
          <span class="review__time">{{ formatDate(r.createdAt) }}</span>
        </div>
        <el-rate :model-value="r.rating" disabled />
        <div v-if="r.serviceName" class="review__service">{{ r.serviceName }}</div>
        <p v-if="r.comment" class="review__comment">{{ r.comment }}</p>
        <el-image
            v-if="r.imageUrl" :src="r.imageUrl" fit="cover" class="review__img"
            :preview-src-list="[r.imageUrl]" preview-teleported
        />
      </article>
      <el-empty v-if="!loading && reviews.length === 0" description="目前還沒有評價" />
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { listPublicReviews, getPublicReviewSummary } from '@/api/review'

const reviews = ref([])
const summary = ref(null)
const loading = ref(false)
const page = ref(0)
const size = 10
const total = ref(0)
const totalPages = computed(() => Math.max(Math.ceil(total.value / size), 1))

const formatDate = (v) => (v ? v.slice(0, 10) : '')

function percent(star) {
  if (!summary.value?.totalCount) return 0
  return Math.round(((summary.value.ratingCounts[star] || 0) / summary.value.totalCount) * 100)
}

async function fetchReviews() {
  loading.value = true
  try {
    const result = await listPublicReviews(page.value, size)
    reviews.value = result.content
    total.value = result.totalElements
  } finally {
    loading.value = false
  }
}

function goPage(p) {
  page.value = p
  fetchReviews()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

onMounted(async () => {
  fetchReviews()
  summary.value = await getPublicReviewSummary()
})
</script>

<style scoped>
.page-container {
  max-width: 800px;
  margin: 0 auto;
  padding: 40px 24px 64px;
}
.page-header {
  margin-bottom: 20px;
  padding: 28px 28px 24px;
  border-radius: var(--radius-md);
  color: var(--chrome-text);
  background:
    radial-gradient(500px 200px at 100% 0%, rgba(63, 179, 194, 0.35), transparent 60%),
    var(--panel-dark-bg);
}
.eyebrow {
  display: block;
  font-size: 12px;
  letter-spacing: 0.18em;
  color: var(--wax);
  margin-bottom: 6px;
}
.page-header h2 {
  margin: 0 0 6px;
  color: #fff;
}
.page-header p {
  margin: 0;
  color: #b7c4c9;
}
.summary {
  display: flex;
  gap: 24px;
  align-items: center;
  flex-wrap: wrap;
  margin-bottom: 20px;
  padding: 20px;
  background: var(--surface);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}
.summary__score {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 140px;
}
.summary__score strong {
  font-family: var(--font-display);
  font-size: 44px;
  line-height: 1.1;
  color: var(--ink);
}
.summary__score span {
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.summary__bars {
  flex: 1;
  min-width: 200px;
}
.bar {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}
.bar + .bar {
  margin-top: 6px;
}
.bar__label {
  width: 32px;
  color: var(--ink-text-secondary);
}
.bar__track {
  flex: 1;
  height: 8px;
  background: var(--paper-dim);
  border-radius: 999px;
  overflow: hidden;
}
.bar__fill {
  height: 100%;
  background: var(--wax);
}
.bar__count {
  width: 32px;
  text-align: right;
  color: var(--ink-text-secondary);
}
.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 12px;
}
.pager__info {
  color: var(--ink-text-secondary);
  font-size: 14px;
}
.review-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}
.review {
  padding: 16px 20px;
  background: var(--surface);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}
.review__head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}
.review__user {
  font-weight: 600;
  color: var(--ink);
  letter-spacing: 0.04em;
}
.review__time {
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.review__service {
  font-size: 13px;
  color: var(--rinse);
}
.review__comment {
  margin: 8px 0 0;
  white-space: pre-wrap;
  word-break: break-word;
}
.review__img {
  width: 120px;
  height: 120px;
  margin-top: 10px;
  border-radius: var(--radius-sm);
}
@media (max-width: 760px) {
  .page-container {
    padding: 24px 16px 48px;
  }
}
</style>
