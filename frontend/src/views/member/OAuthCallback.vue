<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>

      <!-- 與後端交換授權碼中 -->
      <div v-if="!errorMessage" class="state" v-loading="true" :element-loading-text="`${providerName} 登入中…`" />

      <!-- 失敗或取消授權 -->
      <template v-else>
        <h2>{{ providerName }} 登入未完成</h2>
        <p class="hint">{{ errorMessage }}</p>
        <el-button type="primary" round style="width: 100%" @click="router.replace('/login')">
          回到登入頁
        </el-button>
      </template>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { lineLogin, googleLogin } from '@/api/member'
import { useAuthStore } from '@/store/auth'
import { remindMissingPhone } from '@/utils/phone'

// LINE 與 Google 授權完成後都導回這頁，差別只在呼叫哪支 API（由路由 meta.provider 決定）
const PROVIDERS = {
  line: { name: 'LINE', login: lineLogin },
  google: { name: 'Google', login: googleLogin }
}

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const provider = PROVIDERS[route.meta.provider] || PROVIDERS.line
const providerName = provider.name
const errorMessage = ref('')

// 登入頁點第三方登入前存下的目的頁；只接受站內路徑
const REDIRECT_KEY = 'oauth_login_redirect'
function takeRedirect() {
  let target = ''
  try {
    target = sessionStorage.getItem(REDIRECT_KEY) || ''
    sessionStorage.removeItem(REDIRECT_KEY)
  } catch {
    // 無法讀取時用預設頁
  }
  return target.startsWith('/') && !target.startsWith('//') ? target : '/services'
}

onMounted(async () => {
  const { code, state, error, error_description: errorDescription } = route.query
  if (error || !code || !state) {
    errorMessage.value = error === 'access_denied'
      ? `您已取消 ${providerName} 授權`
      : (errorDescription || `缺少 ${providerName} 授權資訊，請重新登入`)
    return
  }
  // 授權碼只能用一次，先把網址上的參數清掉，避免重新整理時重送
  router.replace({ query: {} })
  try {
    // 第三方帳號直接當會員帳號，第一次登入會自動建立
    authStore.setAuth(await provider.login(code, state))
    ElMessage.success('登入成功')
    router.replace(takeRedirect())
    remindMissingPhone(authStore.userId)
  } catch (e) {
    errorMessage.value = e?.response?.data?.message || e?.message || `${providerName} 登入失敗，請重新登入`
  }
})
</script>

<style scoped>
.auth-page {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: var(--ink);
  padding: 32px 16px;
}
.auth-card {
  width: 380px;
  max-width: 100%;
}
.auth-brand {
  display: block;
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 700;
  color: var(--rinse-deep);
  text-decoration: none;
  margin-bottom: 4px;
}
.state {
  height: 120px;
}
.hint {
  color: #666;
  font-size: 14px;
  margin: 12px 0 16px;
}
</style>
