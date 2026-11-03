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
import { login } from '@/api/member'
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
