<template>
  <div class="auth-page">
    <div class="auth-photo" :style="{ backgroundImage: `url(${heroImg})` }" aria-hidden="true" />
    <div class="auth-shade" aria-hidden="true" />
    <el-card class="auth-card">
      <h2>後台管理登入</h2>
      <!-- 第二步：帳密正確且已啟用兩步驟驗證 -->
      <el-form v-if="challengeToken" label-position="top" @submit.prevent="handleVerify">
        <p class="totp-hint">
          {{ useBackup ? '請輸入一組尚未使用的備用碼。' : '請開啟 Google Authenticator，輸入目前顯示的 6 位數驗證碼。' }}
        </p>
        <el-form-item :label="useBackup ? '備用碼' : '驗證碼'">
          <el-input
            ref="codeInput"
            v-model="code"
            :maxlength="useBackup ? 16 : 6"
            :inputmode="useBackup ? 'text' : 'numeric'"
            autocomplete="one-time-code"
            :placeholder="useBackup ? 'XXXXX-XXXXX' : '000000'"
            class="totp-code"
          />
        </el-form-item>
        <el-button type="primary" :loading="loading" :disabled="!codeReady" native-type="submit" style="width: 100%">
          驗證並登入
        </el-button>
        <div class="totp-links">
          <el-button link type="primary" @click="toggleBackup">{{ useBackup ? '改用驗證碼' : '使用備用碼' }}</el-button>
          <el-button link @click="backToPassword">返回</el-button>
        </div>
      </el-form>
      <el-form v-else :model="form" label-position="top" @submit.prevent="handleLogin">
        <el-form-item label="帳號">
          <el-input v-model="form.username" />
        </el-form-item>
        <el-form-item label="密碼">
          <el-input v-model="form.password" type="password" show-password />
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="remember">記住帳號</el-checkbox>
        </el-form-item>
        <el-button type="primary" :loading="loading" native-type="submit" style="width: 100%">
          登入
        </el-button>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { computed, nextTick, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { adminLogin } from '@/api/admin'
import { totpVerify } from '@/api/totp'
import { useAdminAuthStore } from '@/store/auth'
import heroImg from '@/assets/images/hero-car-front.jpg'

const router = useRouter()
const authStore = useAdminAuthStore()
// 只記帳號，不記密碼；瀏覽器禁用儲存時忽略錯誤
const REMEMBER_KEY = 'admin_remembered_username'
function readRemembered() {
  try {
    return localStorage.getItem(REMEMBER_KEY) || ''
  } catch {
    return ''
  }
}
function saveRemembered(username) {
  try {
    if (username) localStorage.setItem(REMEMBER_KEY, username)
    else localStorage.removeItem(REMEMBER_KEY)
  } catch {
    // 無法儲存時略過
  }
}

const saved = readRemembered()
const form = reactive({ username: saved, password: '' })
const remember = ref(!!saved)
const loading = ref(false)

// 兩步驟驗證：challengeToken 只存在這個元件的記憶體，不寫進 localStorage，也不輸出到 console
const challengeToken = ref('')
const code = ref('')
const useBackup = ref(false)
const codeInput = ref(null)
const codeReady = computed(() =>
  useBackup.value ? code.value.replace(/[-\s]/g, '').length === 10 : /^\d{6}$/.test(code.value)
)

function finishLogin(result) {
  saveRemembered(remember.value ? form.username.trim() : '')
  authStore.setAuth(result)
  ElMessage.success('登入成功')
  // 政策要求先啟用兩步驟驗證：先帶去設定頁（其他後台 API 在設定完成前都會回 403）
  if (result.totpSetupRequired) {
    router.push('/admin/security')
    return
  }
  // 一般員工只能看班表，直接進總班表
  router.push(result.role === 'EMPLOYEE' ? '/admin/schedule' : '/admin/dashboard')
}

async function handleLogin() {
  loading.value = true
  try {
    const result = await adminLogin(form)
    if (result.status === 'TOTP_REQUIRED') {
      challengeToken.value = result.challengeToken
      code.value = ''
      useBackup.value = false
      form.password = ''
      await nextTick()
      codeInput.value?.focus()
      return
    }
    finishLogin(result)
  } finally {
    loading.value = false
  }
}

async function handleVerify() {
  if (!codeReady.value) return
  loading.value = true
  try {
    finishLogin(await totpVerify({ challengeToken: challengeToken.value, code: code.value.trim() }))
  } catch (e) {
    // 登入逾時（challengeToken 過期）就回到帳密步驟；其他錯誤（驗證碼錯誤、被鎖定）訊息已由 request.js 顯示
    if (String(e?.response?.data?.message || '').includes('逾時')) backToPassword()
    code.value = ''
  } finally {
    loading.value = false
  }
}

function toggleBackup() {
  useBackup.value = !useBackup.value
  code.value = ''
  nextTick(() => codeInput.value?.focus())
}

function backToPassword() {
  challengeToken.value = ''
  code.value = ''
  useBackup.value = false
}
</script>

<style scoped>
.auth-page {
  position: relative;
  display: flex;
  justify-content: flex-start;
  align-items: center;
  height: 100vh;
  background: var(--login-bg, #1f2937);
  padding: 0 8vw;
  overflow: hidden;
}
.auth-photo {
  position: absolute;
  inset: 0;
  background-size: cover;
  background-position: 70% 40%;
  background-repeat: no-repeat;
}
.auth-shade {
  position: absolute;
  inset: 0;
  background: var(--login-shade, linear-gradient(90deg, rgba(20, 32, 43, 0.92) 0%, rgba(20, 32, 43, 0.7) 35%, rgba(20, 32, 43, 0.15) 70%, rgba(20, 32, 43, 0.05) 100%));
}
.auth-card {
  position: relative;
  z-index: 1;
  width: 360px;
  /* 毛玻璃：白底約 60%，背景只透出柔和的色塊，不影響文字閱讀 */
  --el-card-bg-color: var(--login-glass, rgba(255, 255, 255, 0.6));
  background: var(--login-glass, rgba(255, 255, 255, 0.6));
  -webkit-backdrop-filter: blur(5px);
  backdrop-filter: blur(5px);
  border: 1px solid var(--login-glass, rgba(255, 255, 255, 0.6));
}
.totp-hint {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--login-hint-text, #475569);
}
.totp-code :deep(input) {
  font-size: 20px;
  letter-spacing: 0.3em;
  text-align: center;
}
.totp-links {
  display: flex;
  justify-content: space-between;
  margin-top: 8px;
}
/* 輸入框維持實心白底 */
.auth-card :deep(.el-input__wrapper) {
  background: var(--surface, #fff);
}
@media (max-width: 900px) {
  .auth-page { justify-content: center; padding: 0 16px; }
  /* 手機卡片置中，整體壓暗讓卡片四周對比一致 */
  .auth-shade { background: var(--login-shade-narrow, rgba(20, 32, 43, 0.45)); }
  /* 手機的登入框縮小：變窄、內距與標題縮小 */
  .auth-card { width: min(300px, 100%); }
  .auth-card :deep(.el-card__body) { padding: 16px 18px; }
  .auth-card h2 { margin: 0 0 12px; font-size: 18px; }
  .auth-card :deep(.el-form-item) { margin-bottom: 14px; }
  .auth-card :deep(.el-form-item__label) { padding-bottom: 2px; }
}
</style>
