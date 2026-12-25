<template>
  <div class="page-container">
    <div class="title-row">
      <h2>我的評價</h2>
      <router-link to="/customer-reviews">看所有顧客評價 ›</router-link>
    </div>

    <!-- 從「我的預約」點某筆訂單的「評價」進來：只評價這一筆 -->
    <el-card v-if="reservationId" v-loading="orderLoading" class="order-card">
      <h3>評價這筆訂單</h3>
      <div v-if="order" class="order-info">
        <span>{{ order.reservationDate }} {{ timeRange(order) }}</span>
        <span>{{ order.serviceName }}</span>
        <span v-if="order.plateNumber">{{ order.plateNumber }}</span>
      </div>

      <p v-if="order && order.reviewed" class="order-hint">這筆訂單已經評價過了，評價內容在下方列表。</p>
      <p v-else-if="order && order.status !== 'COMPLETED'" class="order-hint">訂單完成後才能評價。</p>
      <template v-else-if="order">
        <el-rate v-model="newReview.rating" size="large" show-text :texts="RATING_TEXTS" />
        <el-input
            v-model="newReview.comment"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="分享這次的服務體驗（選填）"
            class="order-comment"
        />
        <p class="order-hint">評價會公開在「顧客評價」頁，只顯示部分會員帳號（例如 me***1），不會顯示姓名與車牌。</p>
        <SubmitButton type="button" :state="submit.state.value" @click="handleSubmitReview">送出評價</SubmitButton>
      </template>
    </el-card>

    <div v-if="total > 0" class="pager">
      <el-button :disabled="page <= 0 || loading" @click="goPage(page - 1)">‹ 上一頁</el-button>
      <span class="pager__info">第 {{ page + 1 }} / {{ totalPages }} 頁・共 {{ total }} 筆</span>
      <el-button :disabled="page + 1 >= totalPages || loading" @click="goPage(page + 1)">下一頁 ›</el-button>
    </div>

    <div v-loading="loading" class="review-list">
      <el-card v-for="r in reviews" :key="r.id" shadow="never" class="review-card">
        <div class="review-card__order">
          訂單：{{ r.reservationDate }} {{ r.timeSlotStart?.slice(0, 5) }}・{{ r.serviceName }}
          <template v-if="r.plateNumber">・{{ r.plateNumber }}</template>
        </div>
        <el-rate :model-value="r.rating" disabled />
        <p v-if="r.comment" class="review-card__comment">{{ r.comment }}</p>
        <div class="review-card__time">評價於 {{ formatDateTime(r.createdAt) }}</div>
      </el-card>
      <el-empty v-if="!loading && reviews.length === 0" description="還沒有評價，訂單完成後可以在「我的預約」評價" />
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createReview, listReviewsByMember } from '@/api/review'
import { getReservation } from '@/api/reservation'
import { useAuthStore } from '@/store/auth'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'

const RATING_TEXTS = ['很差', '不太好', '普通', '滿意', '非常滿意']

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const reservationId = ref(route.query.reservationId ? Number(route.query.reservationId) : null)
const order = ref(null)
const orderLoading = ref(false)
const reviews = ref([])
const loading = ref(false)
const submit = useSubmitState()
const newReview = reactive({ rating: 5, comment: '' })
const page = ref(0)
const size = 10
const total = ref(0)
const totalPages = computed(() => Math.max(Math.ceil(total.value / size), 1))

function timeRange(row) {
  const start = row.timeSlotStart?.slice(0, 5) || ''
  const end = row.timeSlotEnd?.slice(0, 5)
  return end ? `${start}～${end}` : start
}

const formatDateTime = (v) => (v ? v.slice(0, 16).replace('T', ' ') : '')

async function fetchOrder() {
  if (!reservationId.value) return
  orderLoading.value = true
  try {
    order.value = await getReservation(reservationId.value)
  } catch {
    // 錯誤訊息已由 request 攔截器顯示；查不到就不顯示評價表單
    reservationId.value = null
  } finally {
    orderLoading.value = false
  }
}

async function fetchReviews() {
  loading.value = true
  try {
    const result = await listReviewsByMember(authStore.userId, page.value, size)
    reviews.value = result.content
    total.value = result.totalElements
  } finally {
    loading.value = false
  }
}

function goPage(p) {
  page.value = p
  fetchReviews()
}

async function handleSubmitReview() {
  if (submit.busy.value) return
  await submit.run(() => createReview({
    reservationId: reservationId.value,
    memberId: authStore.userId,
    rating: newReview.rating,
    comment: newReview.comment.trim()
  }), { keep: true })
  ElMessage.success('感謝您的評價')
  await submit.hold()
  // 這筆評完就收起表單，網址也拿掉 reservationId，重新整理不會再出現
  reservationId.value = null
  order.value = null
  router.replace('/reviews')
  page.value = 0
  fetchReviews()
}

onMounted(() => {
  fetchOrder()
  fetchReviews()
})
</script>

<style scoped>
.page-container {
  max-width: 800px;
  margin: 24px auto;
  padding: 0 16px;
}
.title-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.title-row a {
  color: var(--el-color-primary);
}
.order-card {
  margin-bottom: 16px;
}
.order-card h3 {
  margin: 0 0 8px;
}
.order-info {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-bottom: 12px;
  font-weight: 600;
  color: var(--ink);
}
.order-comment {
  margin: 12px 0 6px;
}
.order-hint {
  margin: 0 0 12px;
  font-size: 13px;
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
.review-card__order {
  font-weight: 600;
  margin-bottom: 4px;
}
.review-card__comment {
  margin: 6px 0;
  white-space: pre-wrap;
  word-break: break-word;
}
.review-card__time {
  font-size: 13px;
  color: var(--ink-text-secondary);
}
</style>
