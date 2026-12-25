<template>
  <div class="page-container">
    <h2>建立預約</h2>

    <el-steps :active="activeStep" finish-status="success" style="margin-bottom: 24px">
      <el-step title="選擇服務" />
      <el-step title="選擇日期時段" />
      <el-step title="選擇車輛" />
      <el-step title="確認送出" />
    </el-steps>

    <!-- Step 1: 選服務 -->
    <div v-if="activeStep === 0">
      <div class="service-list" @pointermove="moveGlow">
        <button
            v-for="s in services"
            :key="s.id"
            type="button"
            class="service-card"
            :class="{ 'service-card--active': form.serviceIds.includes(s.id) }"
            :aria-pressed="form.serviceIds.includes(s.id)"
            @click="toggleService(s.id)"
        >
          <div class="service-card__head">
            <strong>{{ s.name }}</strong>
            <el-tag v-if="s.bundle" type="warning" size="small">組合優惠</el-tag>
          </div>
          <p v-if="s.description" class="service-card__desc">{{ s.description }}</p>
          <div class="service-card__meta">
            <span class="price-tag">{{ money(s.price) }}</span>
            <span>約 {{ s.durationMinutes }} 分鐘</span>
          </div>
        </button>
      </div>
      <div class="service-summary">
        <template v-if="selectedServices.length">
          <p v-if="fromQuickBook" class="service-summary__hint">
            已先幫你選好「{{ selectedServices[0].name }}」，可以再點選其他服務一起預約。
          </p>
          <p>已選 {{ selectedServices.length }} 項：{{ selectedServices.map((s) => s.name).join('、') }}</p>
          <p>
            合計 <span class="price-tag">{{ money(totalPrice) }}</span>・約 {{ totalMinutes }} 分鐘
          </p>
        </template>
        <p v-else class="service-summary__hint">請勾選要預約的服務（可複選）</p>
      </div>
      <div class="step-actions">
        <el-button type="primary" :disabled="!selectedServices.length" @click="activeStep = 1">下一步</el-button>
      </div>
    </div>

    <!-- Step 2: 選日期時段 -->
    <div v-else-if="activeStep === 1">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 16px">
        預約需在 12 小時前完成，目前最早可預約 {{ earliestLabel }}。
      </el-alert>

      <div class="date-picker-block">
        <label>1. 選擇月份</label>
        <el-date-picker
            v-model="selectedMonth"
            type="month"
            placeholder="選擇月份"
            value-format="YYYY-MM"
            :clearable="false"
            :editable="false"
            :disabled-date="isMonthDisabled"
            @change="form.reservationDate = null; form.timeSlotStart = null; form.zoneId = null"
        />
      </div>

      <template v-if="selectedMonth">
        <el-alert
            :type="closedInMonth.length ? 'warning' : 'success'"
            :closable="false"
            show-icon
            style="margin: 12px 0"
        >
          <template v-if="closedInMonth.length">
            本月休息日（無法預約）：
            <span v-for="c in closedInMonth" :key="c.id" class="closed-tag">
              {{ Number(c.closedDate.slice(8)) }} 號{{ c.reason ? `（${c.reason}）` : '' }}
            </span>
          </template>
          <template v-else>本月沒有休息日</template>
        </el-alert>

        <div class="date-picker-block">
          <label>2. 選擇幾號</label>
          <div class="day-grid">
            <button
                v-for="d in monthDays"
                :key="d.date"
                type="button"
                class="day-cell"
                :class="{ 'day-cell--active': form.reservationDate === d.date, 'day-cell--closed': d.closed }"
                :disabled="d.disabled"
                :title="d.closed ? '休息日' : ''"
                @click="selectDay(d.date)"
            >
              {{ d.day }}
              <small v-if="d.closed">休</small>
              <small v-else-if="d.half" class="day-cell__half">{{ d.half }}</small>
            </button>
          </div>
        </div>
      </template>

      <div class="date-picker-block" style="margin-top: 12px">
        <label>3. 選擇時段</label>
        <p v-if="!form.reservationDate" class="coupon-empty">請先選擇日期</p>
        <div v-else v-loading="slotsLoading" class="slot-grid">
          <button
              v-for="s in visibleSlots"
              :key="s.time"
              type="button"
              class="slot-cell"
              :class="{ 'slot-cell--active': form.timeSlotStart === s.time }"
              :disabled="s.available === 0"
              @click="form.timeSlotStart = s.time"
          >
            {{ s.time }}
            <small>{{ s.available === 0 ? '額滿' : `剩 ${s.available}` }}</small>
          </button>
        </div>
        <p v-if="form.reservationDate" class="coupon-empty">
          營業時間：上午班 08:00–12:00、下午班 13:00–17:00（有加開時另有晚班 19:00–22:00）。服務需在同一個班別內做完，不跨午休，所以耗時的服務不會開放太接近下班的時段{{ selectedServices.length ? `（${selectedServices.map((s) => s.name).join('、')}共約 ${totalMinutes} 分鐘）` : '' }}。
        </p>
        <p v-if="form.reservationDate && !slotsLoading && visibleSlots.length === 0" class="zone-full-hint">
          這天沒有可預約的時段，請改選其他日期
        </p>
        <p v-else-if="form.reservationDate && !slotsLoading && visibleSlots.every((s) => s.available === 0)" class="zone-full-hint">
          這天所有時段都已額滿，請改選其他日期
        </p>
      </div>
      <div v-if="form.reservationDate && form.timeSlotStart" class="zone-picker">
        <label>選擇車位區</label>
        <div v-loading="zonesLoading" class="zone-list">
          <button
              v-for="z in zones"
              :key="z.id"
              type="button"
              class="zone-card"
              :class="{ 'zone-card--active': form.zoneId === z.id, 'zone-card--full': z.available === 0 }"
              :disabled="z.available === 0"
              @click="form.zoneId = z.id"
          >
            <strong>{{ z.name }}</strong>
            <span>{{ z.available === 0 ? '已額滿' : `剩 ${z.available} 個車位` }}</span>
          </button>
        </div>
        <p v-if="!zonesLoading && zones.length === 0" class="coupon-empty">目前沒有開放預約的車位區</p>
        <p v-else-if="!zonesLoading && zones.every((z) => z.available === 0)" class="zone-full-hint">
          此時段所有車位區都已額滿，請改選其他日期或時段
        </p>
      </div>
      <div class="step-actions">
        <el-button @click="activeStep = 0">上一步</el-button>
        <el-button type="primary" :disabled="!form.reservationDate || !form.timeSlotStart || !form.zoneId" @click="activeStep = 2">
          下一步
        </el-button>
      </div>
    </div>

    <!-- Step 3: 選車輛 -->
    <div v-else-if="activeStep === 2">
      <el-select v-if="vehicles.length" v-model="form.vehicleId" placeholder="請選擇車輛" style="width: 100%">
        <el-option v-for="v in vehicles" :key="v.id" :label="`${v.plateNumber}（${v.brand} ${v.model}）`" :value="v.id" />
      </el-select>
      <el-empty v-else description="尚未新增車輛" />
      <el-button :type="vehicles.length ? 'default' : 'primary'" :link="vehicles.length > 0" style="margin-top: 12px" @click="vehicleDialogVisible = true">
        ＋ 新增車輛
      </el-button>
      <VehicleFormDialog v-model="vehicleDialogVisible" @saved="onVehicleSaved" />
      <div class="step-actions">
        <el-button @click="activeStep = 1">上一步</el-button>
        <el-button type="primary" :disabled="!form.vehicleId" @click="activeStep = 3">下一步</el-button>
      </div>
    </div>

    <!-- Step 4: 確認送出 -->
    <div v-else-if="activeStep === 3">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="服務項目">{{ selectedServices.map((s) => s.name).join('、') }}</el-descriptions-item>
        <el-descriptions-item label="日期">{{ form.reservationDate }}</el-descriptions-item>
        <el-descriptions-item label="時段">{{ timeRangeText }}</el-descriptions-item>
        <el-descriptions-item label="車位區">{{ selectedZone?.name }}</el-descriptions-item>
        <el-descriptions-item label="原價">
          <span :class="{ 'price-original--struck': selectedCoupon }">{{ money(totalPrice) }}</span>
        </el-descriptions-item>
        <el-descriptions-item v-if="selectedCoupon" label="折扣後金額">
          <span class="price-tag">{{ money(estimatedTotal) }}</span>
        </el-descriptions-item>
      </el-descriptions>

      <div class="coupon-picker">
        <label>使用優惠券</label>
        <el-select v-model="form.couponId" placeholder="不使用優惠券" clearable popper-class="coupon-popper" :popper-options="COUPON_POPPER" style="width: 100%">
          <el-option
              v-for="c in usableCoupons"
              :key="c.id"
              :value="c.id"
              :label="couponLabel(c)"
              :disabled="!!blockReason(c)"
          >
            <div class="coupon-option">
              <div class="coupon-option__main">
                <strong>{{ c.couponCode }}</strong>
                <span>{{ discountText(c) }}</span>
              </div>
              <div class="coupon-option__sub">
                <span>{{ minAmountText(c) }}</span>
                <span>有效至 {{ formatDate(c.endDate) }}</span>
                <span v-if="blockReason(c)" class="coupon-option__warn">{{ blockReason(c) }}</span>
              </div>
            </div>
          </el-option>
        </el-select>
        <p v-if="usableCoupons.length === 0" class="coupon-empty">目前沒有可使用的優惠券</p>
        <p v-else-if="usableCoupons.some((c) => blockReason(c))" class="coupon-empty">
          灰色選項這次還不能用，原因寫在選項裡
        </p>
        <p v-if="selectedCoupon" class="coupon-threshold-hint">
          這張優惠券{{ minAmountText(selectedCoupon) }}
        </p>
        <p v-if="selectedCoupon" class="coupon-estimate-hint">
          折扣金額以實際送出結果為準，這裡顯示的是預估金額
        </p>
      </div>

      <el-input v-model="form.remark" placeholder="備註（選填）" style="margin-top: 16px" />

      <el-alert v-if="selfCancelRule" type="info" :closable="false" show-icon style="margin-top: 16px">
        {{ selfCancelRule }}
      </el-alert>

      <div class="step-actions">
        <el-button @click="activeStep = 2">上一步</el-button>
        <SubmitButton type="button" :state="submit.state.value" @click="handleSubmit">送出預約</SubmitButton>
      </div>
    </div>

    <!-- LINE／Google 登入的會員沒有手機：送出前在這裡補填，存到會員資料後直接送出預約 -->
    <el-dialog v-model="phoneDialogVisible" title="請填寫聯絡手機" width="min(420px, 92vw)">
      <p class="pay-dialog__hint">預約需要聯絡手機，店家有狀況（例如延誤、改時段）時才能聯絡您。填寫後會存到個人資料，下次不用再填。</p>
      <FloatField v-model="phoneInput" label="手機" autocomplete="tel" inputmode="tel" maxlength="20" :group="phoneFields"
                  :check="phoneRule" hint="09 開頭共 10 碼" @keyup.enter="savePhoneAndSubmit" />
      <template #footer>
        <el-button @click="phoneDialogVisible = false">取消</el-button>
        <SubmitButton type="button" class="phone-dialog__go" :state="phoneSubmit.state.value" @click="savePhoneAndSubmit">儲存並送出預約</SubmitButton>
      </template>
    </el-dialog>

    <el-dialog v-model="payDialogVisible" title="選擇付款方式" width="min(420px, 92vw)" :show-close="true" @closed="pickPayMethod(null)">
      <p class="pay-dialog__hint">預約已建立。線上付款成功後預約會自動確認；選「稍後再付」可之後到「我的預約」付款。</p>
      <div class="pay-dialog__actions">
        <el-button type="primary" size="large" @click="pickPayMethod('CREDIT_CARD')">信用卡付款</el-button>
        <el-button type="success" size="large" @click="pickPayMethod('LINE_PAY')">LINE Pay 付款</el-button>
        <el-button size="large" @click="pickPayMethod('CASH')">現場付現</el-button>
        <el-button size="large" text @click="pickPayMethod(null)">稍後再付</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listServices } from '@/api/service'
import { listVehicles, getMember, updateProfile } from '@/api/member'
import { listMyCoupons } from '@/api/coupon'
import { createReservation } from '@/api/reservation'
import { payByNewebPay, payByLinePay, chooseCashPayment } from '@/api/payment'
import { getZoneAvailability, getSlotAvailability, listClosedDates, listSessionOverrides } from '@/api/zone'
import { loadSelfCancelRuleText } from '@/utils/selfCancel'
import {
  bookingBlockReason, couponState, discountText, formatDate, isUsable, minAmountText, taipeiToday
} from '@/utils/coupon'
import { useAuthStore } from '@/store/auth'
import VehicleFormDialog from '@/components/VehicleFormDialog.vue'
import FloatField from '@/components/FloatField.vue'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'
import { createFieldGroup, phoneRule } from '@/utils/fieldGroup'
import { money } from '@/utils/reservationView'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

// 下拉選單離畫面左右邊緣至少 16px
const COUPON_POPPER = { modifiers: [{ name: 'preventOverflow', options: { padding: 16 } }] }

const activeStep = ref(0)
const services = ref([])
const vehicles = ref([])
const myCoupons = ref([])
const submit = useSubmitState()
const selfCancelRule = ref('') // 自行取消期限的說明，顯示在送出預約前
const zones = ref([])
const zonesLoading = ref(false)
const closedDates = ref([])
const sessionOverrides = ref([])
const slots = ref([])
const slotsLoading = ref(false)
const vehicleDialogVisible = ref(false)

const form = reactive({
  // 依選取順序，第一個是主要服務（從「立即預約」帶進來的那一項）
  serviceIds: route.query.serviceId ? [Number(route.query.serviceId)] : [],
  reservationDate: null,
  timeSlotStart: null,
  zoneId: null,
  vehicleId: null,
  couponId: null,
  remark: ''
})

const selectedZone = computed(() => zones.value.find((z) => z.id === form.zoneId))
// 從服務頁按「立即預約」進來：該項目先勾好，再讓會員加選其他服務
const fromQuickBook = !!route.query.serviceId
const selectedServices = computed(() =>
  form.serviceIds.map((id) => services.value.find((s) => s.id === id)).filter(Boolean)
)
const totalPrice = computed(() => selectedServices.value.reduce((sum, s) => sum + Number(s.price || 0), 0))
const totalMinutes = computed(() => selectedServices.value.reduce((sum, s) => sum + Number(s.durationMinutes || 0), 0))

// 確認頁的時段：開始 ～ 結束（結束 = 開始 + 所有服務時間加總，跟後端算法一致）
const timeRangeText = computed(() => {
  const start = form.timeSlotStart
  if (!start) return ''
  const [h, m] = start.split(':').map(Number)
  const endMin = h * 60 + m + totalMinutes.value
  const end = `${String(Math.floor(endMin / 60)).padStart(2, '0')}:${String(endMin % 60).padStart(2, '0')}`
  return `${start.slice(0, 5)} ～ ${end}（約 ${totalMinutes.value} 分鐘）`
})

// 邊框跟著滑鼠發光：把滑鼠在每張卡片上的相對位置寫成 CSS 變數（相鄰卡片的邊也會微微亮起）
function moveGlow(event) {
  if (event.pointerType !== 'mouse') return
  for (const card of event.currentTarget.children) {
    const rect = card.getBoundingClientRect()
    card.style.setProperty('--glow-x', `${event.clientX - rect.x}px`)
    card.style.setProperty('--glow-y', `${event.clientY - rect.y}px`)
  }
}

function toggleService(id) {
  const i = form.serviceIds.indexOf(id)
  if (i >= 0) form.serviceIds.splice(i, 1)
  else form.serviceIds.push(id)
}
// 已使用、出示中、已過期的不列出；尚未開始的列出但不能選
const usableCoupons = computed(() => {
  const today = taipeiToday()
  return myCoupons.value.filter((c) =>
    couponState(c, today) === 'upcoming' || (isUsable(c, today) && c.redeemRemainingSeconds == null)
  )
})
const selectedCoupon = computed(() => usableCoupons.value.find((c) => c.id === form.couponId))

// 前端先估算一次折扣後金額，公式跟後端 ReservationServiceImpl.applyDiscount() 一致：
// FIXED：原價 - 折扣金額（不能小於 0）；PERCENTAGE：原價 x 折扣率（discountValue 以 100 為基準，例如 90 代表 9 折）
// 這裡只是給使用者送出前的「預估」，實際金額仍以後端算出來、寫進訂單的結果為準
const estimatedTotal = computed(() => {
  const price = selectedServices.value.length ? totalPrice.value : null
  const coupon = selectedCoupon.value
  if (price == null || !coupon) return null

  if (coupon.discountType === 'FIXED') {
    return Math.max(price - coupon.discountValue, 0)
  }
  return Math.round(price * (coupon.discountValue / 100) * 10) / 10
})

const blockReason = (c) => bookingBlockReason(c, totalPrice.value, taipeiToday())

function couponLabel(c) {
  return `${c.couponCode}（${discountText(c)}，${minAmountText(c)}，有效至 ${formatDate(c.endDate)}）`
}

// 把 Date 物件轉成「本地時區」的 YYYY-MM-DD 字串，不能用 toISOString()（那是 UTC，
// 台灣是 UTC+8，用 toISOString() 會把日期往前推一天，這正是先前那個 10/24 變 10/23 的 bug）
function toDateString(date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

// 「現在 + 12 小時」是最早可以預約的時間點，後端 ReservationServiceImpl 也會做同樣的檢查，
// 這裡只是提前在畫面上把不可能選到的日期/時段擋掉，避免使用者選到一半才被後端打回票
function earliestAllowed() {
  const d = new Date()
  d.setHours(d.getHours() + 12)
  return d
}

const earliestLabel = computed(() => {
  const d = earliestAllowed()
  const mm = String(d.getMinutes() <= 30 ? (d.getMinutes() === 0 ? 0 : 30) : 0).padStart(2, '0')
  const h = d.getMinutes() > 30 ? d.getHours() + 1 : d.getHours()
  return `${d.getMonth() + 1}/${d.getDate()} ${String(h).padStart(2, '0')}:${mm}`
})

// 營業時間最晚到 22:00（晚班加開時），如果連當天 22:00 都不滿 12 小時，這天就整天不能選
function isDateDisabled(date) {
  if (closedDates.value.some((c) => c.closedDate === toDateString(date))) return true
  const dayEnd = new Date(date)
  dayEnd.setHours(22, 0, 0, 0)
  return dayEnd < earliestAllowed()
}

const selectedMonth = ref(null) // 'YYYY-MM'

// 月份選擇器：整個月都已過期（最後一天 22:00 不滿 12 小時）就不能選
function isMonthDisabled(date) {
  const lastDay = new Date(date.getFullYear(), date.getMonth() + 1, 0, 22, 0, 0, 0)
  return lastDay < earliestAllowed()
}

const closedInMonth = computed(() =>
    closedDates.value.filter((c) => selectedMonth.value && c.closedDate.startsWith(selectedMonth.value))
)

const monthDays = computed(() => {
  if (!selectedMonth.value) return []
  const [y, m] = selectedMonth.value.split('-').map(Number)
  const count = new Date(y, m, 0).getDate()
  const closedSet = new Set(closedInMonth.value.map((c) => c.closedDate))
  return Array.from({ length: count }, (_, i) => {
    const date = `${selectedMonth.value}-${String(i + 1).padStart(2, '0')}`
    // 平常上午班、下午班營業、晚班不營業；後台對這天有特別設定才會和平常不同。
    // 一個班別都沒開 = 整天不能約；有調整的日子可選，但格子上會標示
    const open = { MORNING: true, AFTERNOON: true, EVENING: false }
    sessionOverrides.value.filter((o) => o.overrideDate === date).forEach((o) => { open[o.period] = o.open })
    const closed = closedSet.has(date) || !(open.MORNING || open.AFTERNOON || open.EVENING)
    const half = [!open.MORNING && '休上午', !open.AFTERNOON && '休下午', open.EVENING && '有晚班'].filter(Boolean).join(' ')
    return { day: i + 1, date, closed, half, disabled: closed || isDateDisabled(new Date(y, m - 1, i + 1)) }
  })
})

function selectDay(date) {
  form.reservationDate = date
  form.timeSlotStart = null
  form.zoneId = null
}

// 選到的那天如果剛好是「12 小時門檻」落在的那一天，時段選擇要限制最早可選時間；
// 之後的日期因為一整天都滿足 12 小時，不用再限制。
// form.reservationDate 現在已經是 value-format="YYYY-MM-DD" 給的字串，直接比對字串，
// 不要再包一層 new Date() 去解析，避免跟上面同樣的時區問題。
const minTimeForSelectedDate = computed(() => {
  if (!form.reservationDate) return undefined

  const earliest = earliestAllowed()
  if (form.reservationDate !== toDateString(earliest)) return undefined

  // 無條件進位到下一個 30 分鐘刻度，確保顯示出來的最早時段一定滿足 12 小時（不會因為無條件捨去而少算）
  let hours = earliest.getHours()
  let minutes = earliest.getMinutes()
  if (minutes === 0) {
    // 剛好整點不用進位
  } else if (minutes <= 30) {
    minutes = 30
  } else {
    minutes = 0
    hours += 1
  }
  return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`
})

// 太早（不滿 12 小時）的時段直接不顯示，剩下的時段會標示剩餘車位或「額滿」
const visibleSlots = computed(() => {
  const min = minTimeForSelectedDate.value
  return min ? slots.value.filter((s) => s.time >= min) : slots.value
})

// 選好服務與日期後，查當天每個時段的剩餘車位（所有車位區加總）
watch(
    () => [form.serviceIds.join(','), form.reservationDate],
    async ([serviceKey, date]) => {
      slots.value = []
      if (!serviceKey || !date) return
      slotsLoading.value = true
      try {
        const result = await getSlotAvailability(date, form.serviceIds)
        // 回來時使用者可能已改選別的日期或服務，過期的結果不要蓋掉
        if (form.serviceIds.join(',') === serviceKey && form.reservationDate === date) {
          slots.value = result
          // 換了服務後，原本選的時段可能已經額滿
          if (form.timeSlotStart && !result.some((s) => s.time === form.timeSlotStart && s.available > 0)) {
            form.timeSlotStart = null
            form.zoneId = null
          }
        }
      } finally {
        slotsLoading.value = false
      }
    }
)

// 選好服務、日期、時段後，查各車位區此時段的剩餘車位；沒有空位的區不能選。
// 使用者還沒選過車位區時，自動選第一個有空位的（想換再自己點別區）
watch(
    () => [form.serviceIds.join(','), form.reservationDate, form.timeSlotStart],
    async ([serviceKey, date, start]) => {
      zones.value = []
      if (!serviceKey || !date || !start) return
      zonesLoading.value = true
      try {
        const result = await getZoneAvailability(date, start, form.serviceIds)
        if (form.serviceIds.join(',') !== serviceKey || form.reservationDate !== date || form.timeSlotStart !== start) return
        zones.value = result
        if (!form.zoneId || !result.some((z) => z.id === form.zoneId && z.available > 0)) {
          form.zoneId = result.find((z) => z.available > 0)?.id ?? null
        }
      } finally {
        zonesLoading.value = false
      }
    }
)

// 在預約流程中新增車輛後，重新載入清單並直接選中新車
async function onVehicleSaved(saved) {
  vehicles.value = await listVehicles(authStore.userId)
  form.vehicleId = saved?.id ?? vehicles.value.at(-1)?.id ?? null
}

// 付款方式選擇視窗：回傳 CREDIT_CARD / LINE_PAY / CASH，或 null（稍後再付）
const payDialogVisible = ref(false)
let payResolve = null
function askPayMethod() {
  return new Promise((resolve) => {
    payResolve = resolve
    payDialogVisible.value = true
  })
}
function pickPayMethod(method) {
  if (!payResolve) return
  const resolve = payResolve
  payResolve = null
  payDialogVisible.value = false
  resolve(method)
}

// 會員資料（看有沒有手機）；進頁面時就載入，送出前才不用多等一次
const member = ref(null)
const phoneDialogVisible = ref(false)
const phoneInput = ref('')
const phoneSubmit = useSubmitState()
const phoneFields = createFieldGroup()

async function savePhoneAndSubmit() {
  if (phoneSubmit.busy.value || !phoneFields.validate()) return
  // 後端會整筆覆蓋，姓名、頭像照原本的帶回去
  member.value = await phoneSubmit.run(() => updateProfile(authStore.userId, {
    realName: member.value?.realName,
    phone: phoneInput.value,
    avatarUrl: member.value?.avatarUrl
  }), { keep: true })
  await phoneSubmit.hold()
  phoneDialogVisible.value = false
  handleSubmit()
}

async function handleSubmit() {
  if (submit.busy.value) return
  if (!member.value) {
    try {
      member.value = await getMember(authStore.userId)
    } catch {
      // 讀不到就照常送出，沒手機的話後端會擋下並顯示訊息
    }
  }
  if (member.value && !member.value.phone) {
    phoneInput.value = ''
    phoneFields.reset()
    phoneSubmit.reset()
    phoneDialogVisible.value = true
    return
  }
  // 建立成功後按鈕一直鎖住，避免同一筆重複送出
  const reservation = await submit.run(() => createReservation({
    memberId: authStore.userId,
    vehicleId: form.vehicleId,
    serviceIds: [...form.serviceIds],
    employeeId: null, // 不指定員工，後台再指派
    zoneId: form.zoneId,
    reservationDate: form.reservationDate, // 已經是 YYYY-MM-DD 字串，直接送出，不用再轉換
    timeSlotStart: form.timeSlotStart,
    couponId: form.couponId,
    remark: form.remark
  }), { keep: true })
  ElMessage.success('預約建立成功')
  // 預約建立後詢問付款方式；不付款也可以之後在「我的預約」補付
  const payMethod = await askPayMethod()
  // 付款只轉圈、不打勾：還沒付款
  if (payMethod) submit.loading()
  if (payMethod === 'CASH') {
    try {
      if (await chooseCashPayment(reservation.id)) ElMessage.success('已選擇現場付現，請於到場時付款')
    } catch {
      // 建立現金付款單失敗不影響預約，到場時店家仍可收款
    }
  } else if (payMethod) {
    try {
      if (payMethod === 'LINE_PAY') {
        // 手機會開 LINE App 付款，先切到「我的預約」顯示等待視窗；電腦則整頁跳到 LINE Pay
        if (await payByLinePay(reservation.id, () => router.push('/reservations'))) return
      } else if (await payByNewebPay(reservation.id, payMethod)) {
        return
      }
      // 在提醒視窗按了返回：預約保留、沒有付款，回預約列表
    } catch {
      // 付款表單建立失敗：預約已建立，回預約列表可再按付款按鈕重試
    }
  }
  router.push('/reservations')
}

// 從付款頁按上一頁時瀏覽器可能原樣還原這一頁：預約已經建立，直接到「我的預約」
const onPageShow = (e) => {
  if (e.persisted && submit.busy.value) router.push('/reservations')
}
window.addEventListener('pageshow', onPageShow)
onBeforeUnmount(() => window.removeEventListener('pageshow', onPageShow))

onMounted(async () => {
  getMember(authStore.userId).then((m) => { member.value = m }).catch(() => {})
  loadSelfCancelRuleText().then((text) => { selfCancelRule.value = text })
  services.value = await listServices()
  vehicles.value = await listVehicles(authStore.userId)
  // 只有一輛車就直接選好，少點一次
  if (vehicles.value.length === 1) form.vehicleId = vehicles.value[0].id
  myCoupons.value = await listMyCoupons(authStore.userId)
  closedDates.value = await listClosedDates()
  sessionOverrides.value = await listSessionOverrides()
  form.serviceIds = form.serviceIds.filter((id) => services.value.some((s) => s.id === id))
})
</script>

<style scoped>
.el-button {
  min-height: 44px;
}
.phone-dialog__go {
  margin-left: 12px;
  vertical-align: middle;
}
.pay-dialog__hint {
  margin: 0 0 16px;
  color: var(--ink-text-secondary);
}
.pay-dialog__actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.pay-dialog__actions .el-button {
  margin: 0;
}
/* 手機四個步驟名稱各排一行，字級隨螢幕寬度縮放 */
@media (max-width: 768px) {
  .el-steps :deep(.el-step__title) {
    font-size: clamp(12px, 3.7vw, 15px);
    white-space: nowrap;
  }
}
.page-container {
  max-width: 700px;
  margin: 24px auto;
  padding: 0 16px;
}
.step-actions {
  display: flex;
  justify-content: center;
  gap: 16px;
  margin-top: 24px;
}
.step-actions .el-button {
  flex: 0 1 140px;
  min-width: 110px;
  min-height: 44px;
  margin: 0;
}
.coupon-picker {
  margin-top: 16px;
}
.coupon-picker label {
  display: block;
  font-size: 13px;
  color: var(--ink-text-secondary);
  margin-bottom: 6px;
}
.coupon-empty {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.coupon-estimate-hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.coupon-threshold-hint {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--rinse-deep);
}
.coupon-option {
  display: flex;
  flex-direction: column;
  justify-content: center;
  line-height: 1.4;
  padding: 4px 0;
  height: auto;
}
.coupon-option__main {
  display: flex;
  gap: 8px;
  align-items: baseline;
}
.coupon-option__sub {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.coupon-option__warn {
  color: var(--danger);
}
.date-picker-block label {
  display: block;
  font-size: 13px;
  color: var(--ink-text-secondary);
  margin-bottom: 6px;
}
.day-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 6px;
}
.day-cell {
  min-height: 44px;
  padding: 8px 0;
  font: inherit;
  cursor: pointer;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
}
.day-cell small {
  margin-left: 2px;
  font-size: 11px;
}
.day-cell:disabled {
  cursor: not-allowed;
  opacity: 0.4;
}
.day-cell__half {
  display: block;
  margin: 0;
  color: var(--el-color-warning);
}
.day-cell--closed {
  background: var(--paper-dim);
  color: var(--danger);
}
.day-cell--active {
  border-color: var(--rinse);
  background: var(--el-color-primary-light-9);
}
.closed-tag {
  margin-right: 12px;
  white-space: nowrap;
}
/* 手機一排兩個、電腦一排三個 */
.service-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}
@media (min-width: 900px) {
  .service-list {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 10px;
  }
}
.service-card {
  padding: 8px 10px;
  text-align: left;
  font: inherit;
  cursor: pointer;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}
/* 選取狀態只用邊框與背景表示（不顯示打勾）；inset 陰影讓邊框變粗但不推動版面 */
.service-card--active {
  --ink-text-secondary: var(--el-color-info); /* 底色變深，小灰字跟著加深才看得清楚 */
  border-color: var(--rinse);
  background: var(--el-color-primary-light-9);
  box-shadow: inset 0 0 0 1px var(--rinse);
}
.service-card:focus-visible {
  outline: 3px solid var(--el-color-primary);
  outline-offset: 2px;
}
/* 只有滑鼠的裝置才發光；手機維持原樣 */
@media (hover: hover) and (pointer: fine) {
  .service-card {
    --glow-fill: var(--surface);
    --glow-edge: var(--paper-dim);
    padding: 7px 9px;
    border: 2px solid transparent;
    background:
      linear-gradient(var(--glow-fill), var(--glow-fill)) padding-box,
      radial-gradient(180px circle at var(--glow-x, -400px) var(--glow-y, -400px), var(--wax), var(--glow-edge) 72%) border-box;
  }
  .service-card--active {
    --glow-fill: var(--el-color-primary-light-9);
    --glow-edge: var(--rinse);
  }
}
.service-card__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 6px;
  font-size: 14px;
}
.service-summary {
  margin-top: 16px;
  padding: 12px 16px;
  background: var(--paper);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
}
.service-summary p {
  margin: 4px 0;
}
.service-summary__hint {
  color: var(--rinse-deep);
  font-size: 14px;
}
.service-card__desc {
  margin: 2px 0 0;
  font-size: 12px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  color: var(--ink-text-secondary);
}
.service-card__meta {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 2px 8px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.slot-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(84px, 1fr));
  gap: 8px;
  min-height: 24px;
}
.slot-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 8px 0;
  font: inherit;
  cursor: pointer;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
}
.slot-cell small {
  font-size: 11px;
  color: var(--ink-text-secondary);
}
.slot-cell:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
.slot-cell--active {
  --ink-text-secondary: var(--el-color-info); /* 底色變深，小灰字跟著加深才看得清楚 */
  border-color: var(--rinse);
  background: var(--el-color-primary-light-9);
}
.zone-picker {
  margin-top: 16px;
}
.zone-picker label {
  display: block;
  font-size: 13px;
  color: var(--ink-text-secondary);
  margin-bottom: 6px;
}
.zone-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  min-height: 24px;
}
.zone-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 110px;
  padding: 10px 16px;
  text-align: left;
  cursor: pointer;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
  font: inherit;
}
.zone-card span {
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.zone-card--active {
  --ink-text-secondary: var(--el-color-info); /* 底色變深，小灰字跟著加深才看得清楚 */
  border-color: var(--rinse);
  background: var(--el-color-primary-light-9);
}
.zone-card--full {
  cursor: not-allowed;
  opacity: 0.55;
}
.zone-full-hint {
  margin: 8px 0 0;
  font-size: 13px;
  color: var(--danger);
}
.price-original--struck {
  text-decoration: line-through;
  color: var(--ink-text-secondary);
}
</style>
