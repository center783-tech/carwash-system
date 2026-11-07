<template>
  <div class="auth-page">
    <div class="auth-photo" :style="{ backgroundImage: `url(${heroImg})` }" aria-hidden="true" />
    <div class="auth-shade" aria-hidden="true" />

    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>
      <h2>會員登入</h2>
      <el-form :model="form" label-position="top" @submit.prevent="handleLogin">
        <el-form-item label="帳號">
          <el-input v-model="form.username" placeholder="請輸入帳號" />
        </el-form-item>
        <el-form-item label="密碼">
          <el-input v-model="form.password" type="password" placeholder="請輸入密碼" show-password />
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="remember">記住帳號</el-checkbox>
        </el-form-item>
        <el-button type="primary" :loading="loading" native-type="submit" round style="width: 100%">
          登入
        </el-button>
      </el-form>
      <div class="auth-divider"><span>或</span></div>
      <el-button class="line-btn" :loading="lineLoading" round @click="handleLineLogin">
        使用 LINE 登入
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
import { reactive, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login, getLineAuthorizeUrl } from '@/api/member'
import heroImg from '@/assets/images/hero-car-front.jpg'
import { useAuthStore } from '@/store/auth'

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
const loading = ref(false)

async function handleLogin() {
  loading.value = true
  try {
    const result = await login(form)
    saveRemembered(remember.value ? form.username.trim() : '')
    authStore.setAuth(result)
    ElMessage.success('登入成功')
    router.push(route.query.redirect || '/services')
  } finally {
    loading.value = false
  }
}

// LINE 登入：導到 LINE 授權頁，授權完成會回到 /line-callback；登入後要去的頁面先存起來
const LINE_REDIRECT_KEY = 'line_login_redirect'
const lineLoading = ref(false)

async function handleLineLogin() {
  lineLoading.value = true
  try {
    const url = await getLineAuthorizeUrl()
    try {
      sessionStorage.setItem(LINE_REDIRECT_KEY, route.query.redirect || '/services')
    } catch {
      // 無法儲存時登入後回到預設頁
    }
    window.location.href = url
  } catch {
    lineLoading.value = false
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
  background: var(--ink);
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
  background: linear-gradient(90deg, rgba(20, 32, 43, 0.92) 0%, rgba(20, 32, 43, 0.7) 35%, rgba(20, 32, 43, 0.15) 70%, rgba(20, 32, 43, 0.05) 100%);
}
.auth-card {
  position: relative;
  z-index: 1;
  width: 360px;
  /* 毛玻璃：白底約 60%，背景只透出柔和的色塊，不影響文字閱讀 */
  --el-card-bg-color: rgba(255, 255, 255, 0.6);
  background: rgba(255, 255, 255, 0.6);
  -webkit-backdrop-filter: blur(5px);
  backdrop-filter: blur(5px);
  border: 1px solid rgba(255, 255, 255, 0.6);
}
/* 輸入框維持實心白底 */
.auth-card :deep(.el-input__wrapper) {
  background: #fff;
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
  color: #ccc;
}
.auth-divider {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 14px 0;
  font-size: 13px;
  color: #888;
}
.auth-divider::before,
.auth-divider::after {
  content: '';
  flex: 1;
  border-top: 1px solid rgba(0, 0, 0, 0.12);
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
@media (max-width: 900px) {
  .auth-page { justify-content: center; padding: 0 16px; }
  /* 手機卡片置中，整體壓暗讓卡片四周對比一致 */
  .auth-shade { background: rgba(20, 32, 43, 0.45); }
  /* 手機的登入框縮小：變窄、內距與標題縮小 */
  .auth-card { width: min(300px, 100%); }
  .auth-card :deep(.el-card__body) { padding: 16px 18px; }
  .auth-card h2 { margin: 0 0 12px; font-size: 18px; }
  .auth-card :deep(.el-form-item) { margin-bottom: 14px; }
  .auth-card :deep(.el-form-item__label) { padding-bottom: 2px; }
}
</style>
