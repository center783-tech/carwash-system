<template>
  <div class="auth-page">
    <div class="auth-photo" :style="{ backgroundImage: `url(${heroImg})` }" aria-hidden="true" />
    <div class="auth-shade" aria-hidden="true" />

    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>
      <h2>會員登入</h2>
      <BranchSelect />
      <el-form :model="form" label-position="top" @submit.prevent="handleLogin">
        <FloatField v-model="form.username" label="帳號" autocomplete="username" :group="fields"
                    :check="required('請輸入帳號')" :show-ok="false" />
        <FloatField v-model="form.password" label="密碼" type="password" autocomplete="current-password" :group="fields"
                    :check="required('請輸入密碼')" :show-ok="false" />
        <el-form-item>
          <el-checkbox v-model="remember">記住帳號</el-checkbox>
        </el-form-item>
        <SubmitButton :state="submit.state.value" block>登入</SubmitButton>
      </el-form>
      <div class="auth-divider"><span>或</span></div>
      <el-button class="line-btn" :loading="oauthLoading === 'line'" round @click="startOAuth('line')">
        使用 LINE 登入
      </el-button>
      <!-- Google 禁止在 App 內建瀏覽器登入（會出現 403 disallowed_useragent），在 LINE 裡就不顯示 -->
      <el-button v-if="!inLineApp" class="google-btn" :loading="oauthLoading === 'google'" round
                 @click="startOAuth('google')">
        <svg class="google-logo" viewBox="0 0 48 48" aria-hidden="true">
          <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
          <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
          <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
          <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
        </svg>
        使用 Google 登入
      </el-button>
      <div class="auth-links">
        <router-link to="/forgot-username">忘記帳號？</router-link>
        <span class="sep">|</span>
        <router-link to="/forgot-password">忘記密碼？</router-link>
      </div>
      <div class="auth-links">
        <router-link to="/register">還沒有帳號？立即註冊</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import BranchSelect from '@/components/BranchSelect.vue'
import { reactive, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { login, getLineAuthorizeUrl, getGoogleAuthorizeUrl } from '@/api/member'
import { isInLineApp } from '@/utils/liff'
import heroImg from '@/assets/images/hero-car-front.jpg'
import { useAuthStore } from '@/store/auth'
import FloatField from '@/components/FloatField.vue'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'
import { createFieldGroup, required } from '@/utils/fieldGroup'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

// 只記帳號，不記密碼；瀏覽器禁用儲存時忽略錯誤
const REMEMBER_KEY = 'member_remembered_username'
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
const submit = useSubmitState()
const fields = createFieldGroup()

async function handleLogin() {
  if (submit.busy.value || !fields.validate()) return
  const result = await submit.run(() => login(form), { keep: true })
  saveRemembered(remember.value ? form.username.trim() : '')
  authStore.setAuth(result)
  ElMessage.success('登入成功')
  await submit.hold()
  router.push(route.query.redirect || '/services')
}

// LINE / Google 登入：導到授權頁，授權完成會回到 /line-callback 或 /google-callback；登入後要去的頁面先存起來
const OAUTH_REDIRECT_KEY = 'oauth_login_redirect'
const AUTHORIZE_URL_APIS = { line: getLineAuthorizeUrl, google: getGoogleAuthorizeUrl }
const inLineApp = isInLineApp()
const oauthLoading = ref('')

async function startOAuth(provider) {
  oauthLoading.value = provider
  try {
    const url = await AUTHORIZE_URL_APIS[provider]()
    try {
      sessionStorage.setItem(OAUTH_REDIRECT_KEY, route.query.redirect || '/services')
    } catch {
      // 無法儲存時登入後回到預設頁
    }
    window.location.href = url
  } catch {
    oauthLoading.value = ''
  }
}
</script>

<style scoped>
.auth-page {
  position: relative;
  display: flex;
  justify-content: flex-start;
  align-items: center;
  height: 100vh;
  background: var(--chrome-bg);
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
  background: var(--login-shade);
}
.auth-card {
  position: relative;
  z-index: 1;
  width: 360px;
  /* 毛玻璃：白底約 60%，背景只透出柔和的色塊，不影響文字閱讀 */
  --el-card-bg-color: var(--login-glass);
  background: var(--login-glass);
  -webkit-backdrop-filter: blur(5px);
  backdrop-filter: blur(5px);
  border: 1px solid var(--login-glass);
}
/* 輸入框維持實心白底 */
.auth-card :deep(.el-input__wrapper) {
  background: var(--surface);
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
.auth-links {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
}
.sep {
  margin: 0 8px;
  color: var(--sep, #ccc);
}
.auth-divider {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 14px 0;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.auth-divider::before,
.auth-divider::after {
  content: '';
  flex: 1;
  border-top: 1px solid var(--divider, rgba(0, 0, 0, 0.12));
}
/* LINE 品牌綠 */
.line-btn {
  width: 100%;
  --el-button-bg-color: #06c755;
  --el-button-border-color: #06c755;
  --el-button-text-color: #fff;
  --el-button-hover-bg-color: #05b34c;
  --el-button-hover-border-color: #05b34c;
  --el-button-hover-text-color: #fff;
  --el-button-active-bg-color: #049f43;
  --el-button-active-border-color: #049f43;
}
/* Google 官方樣式：白底、灰框、彩色 G 標誌 */
.google-btn {
  width: 100%;
  margin: 10px 0 0;
  --el-button-bg-color: #fff;
  --el-button-border-color: #dadce0;
  --el-button-text-color: #3c4043;
  --el-button-hover-bg-color: #f8f9fa;
  --el-button-hover-border-color: #d2e3fc;
  --el-button-hover-text-color: #3c4043;
}
.google-logo {
  width: 18px;
  height: 18px;
  margin-right: 8px;
}
@media (max-width: 900px) {
  .auth-page { justify-content: center; padding: 0 16px; }
  /* 手機卡片置中，整體壓暗讓卡片四周對比一致 */
  .auth-shade { background: var(--login-shade-narrow); }
  /* 手機的登入框縮小：變窄、內距與標題縮小 */
  .auth-card { width: min(300px, 100%); }
  .auth-card :deep(.el-card__body) { padding: 16px 18px; }
  .auth-card h2 { margin: 0 0 12px; font-size: 18px; }
  .auth-card :deep(.el-form-item) { margin-bottom: 14px; }
  .auth-card :deep(.el-form-item__label) { padding-bottom: 2px; }
}
</style>
