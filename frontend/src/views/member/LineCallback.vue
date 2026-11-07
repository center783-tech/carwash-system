<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>

      <!-- 與後端交換授權碼中 -->
      <div v-if="status === 'loading'" class="state" v-loading="true" element-loading-text="LINE 登入中…" />

      <!-- 失敗或取消授權 -->
      <template v-else-if="status === 'error'">
        <h2>LINE 登入未完成</h2>
        <p class="hint">{{ errorMessage }}</p>
        <el-button type="primary" round style="width: 100%" @click="router.replace('/login')">
          回到登入頁
        </el-button>
      </template>

      <!-- LINE 帳號尚未綁定會員 -->
      <template v-else-if="status === 'unlinked'">
        <h2>綁定會員帳號</h2>
        <div class="line-profile">
          <el-avatar v-if="profile.pictureUrl" :src="profile.pictureUrl" :size="40" />
          <span>{{ profile.displayName || 'LINE 使用者' }}，此 LINE 帳號尚未綁定會員</span>
        </div>
        <p class="hint">輸入既有的會員帳號密碼完成綁定，之後就能直接用 LINE 登入。</p>
        <el-form :model="form" label-position="top" @submit.prevent="handleBind">
          <el-form-item label="帳號">
            <el-input v-model="form.username" placeholder="請輸入帳號" />
          </el-form-item>
          <el-form-item label="密碼">
            <el-input v-model="form.password" type="password" placeholder="請輸入密碼" show-password />
          </el-form-item>
          <el-button type="primary" :loading="binding" native-type="submit" round style="width: 100%">
            綁定並登入
          </el-button>
        </el-form>
        <div class="auth-links">
          <router-link :to="{ path: '/register', query: { lineTicket: profile.bindTicket, realName: profile.displayName } }">
            還沒有帳號？註冊並綁定 LINE
          </router-link>
        </div>
      </template>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { lineLogin, lineBind } from '@/api/member'
import { useAuthStore } from '@/store/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const status = ref('loading') // loading / error / unlinked
const errorMessage = ref('')
const profile = reactive({ bindTicket: '', displayName: '', pictureUrl: '' })
const form = reactive({ username: '', password: '' })
const binding = ref(false)

// 登入頁點 LINE 登入前存下的目的頁；只接受站內路徑
const LINE_REDIRECT_KEY = 'line_login_redirect'
function takeRedirect() {
  let target = ''
  try {
    target = sessionStorage.getItem(LINE_REDIRECT_KEY) || ''
    sessionStorage.removeItem(LINE_REDIRECT_KEY)
  } catch {
    // 無法讀取時用預設頁
  }
  return target.startsWith('/') && !target.startsWith('//') ? target : '/services'
}

function finishLogin(result) {
  authStore.setAuth(result)
  ElMessage.success('登入成功')
  router.replace(takeRedirect())
}

function showUnlinked(result) {
  Object.assign(profile, {
    bindTicket: result.bindTicket,
    displayName: result.displayName,
    pictureUrl: result.pictureUrl
  })
  status.value = 'unlinked'
}

onMounted(async () => {
  // LIFF 自動登入發現尚未綁定時，main.js 會把結果放在 history.state 帶過來
  const fromLiff = window.history.state?.lineResult
  if (fromLiff?.bindTicket) {
    showUnlinked(fromLiff)
    return
  }

  const { code, state, error, error_description: errorDescription } = route.query
  if (error || !code || !state) {
    status.value = 'error'
    errorMessage.value = error === 'access_denied' ? '您已取消 LINE 授權' : (errorDescription || '缺少 LINE 授權資訊，請重新登入')
    return
  }
  // 授權碼只能用一次，先把網址上的參數清掉，避免重新整理時重送
  router.replace({ query: {} })
  try {
    const result = await lineLogin(code, state)
    if (result.linked) {
      finishLogin(result.login)
      return
    }
    showUnlinked(result)
  } catch (e) {
    status.value = 'error'
    errorMessage.value = e?.response?.data?.message || e?.message || 'LINE 登入失敗，請重新登入'
  }
})

async function handleBind() {
  binding.value = true
  try {
    const result = await lineBind({ ticket: profile.bindTicket, ...form })
    finishLogin(result)
  } finally {
    binding.value = false
  }
}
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
.line-profile {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 14px;
}
.hint {
  color: #666;
  font-size: 14px;
  margin: 12px 0 16px;
}
.auth-links {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
}
</style>
