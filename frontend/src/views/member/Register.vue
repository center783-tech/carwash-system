<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>
      <h2>會員註冊</h2>
      <BranchSelect />
      <p class="field-rule" style="margin: -8px 0 12px">會員帳號每間分店各自獨立，同一個 Email 可以在不同分店各註冊一次。</p>
      <el-form :model="form" label-position="top" @submit.prevent="handleRegister">
        <el-form-item label="帳號">
          <el-input v-model="form.username" placeholder="4~50 字元" maxlength="50" />
          <p class="field-rule">4~50 字元，不能和其他會員重複；登入時使用。</p>
        </el-form-item>
        <el-form-item label="密碼">
          <el-input v-model="form.password" type="password" :placeholder="PASSWORD_PLACEHOLDER" show-password />
          <PasswordRules :password="form.password" />
        </el-form-item>
        <el-form-item label="確認密碼">
          <el-input v-model="confirmPassword" type="password" placeholder="再輸入一次密碼" show-password />
          <p v-if="confirmPassword && confirmPassword !== form.password" class="field-rule" style="color: #e02424">
            兩次輸入的密碼不一致
          </p>
        </el-form-item>
        <el-form-item label="Email">
          <el-input v-model="form.email" placeholder="example@mail.com" />
          <p class="field-rule">必填，不能和其他會員重複；用來接收預約通知、找回帳號與重設密碼。</p>
        </el-form-item>
        <el-form-item label="手機">
          <el-input v-model="form.phone" placeholder="0912345678" maxlength="20" />
          <p class="field-rule">必填，09 開頭共 10 碼，例如 0912345678；方便店家聯絡您。</p>
        </el-form-item>
        <el-form-item label="姓名（選填）">
          <el-input v-model="form.realName" />
        </el-form-item>
        <el-button type="primary" :loading="loading" native-type="submit" round style="width: 100%">
          註冊
        </el-button>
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
      <p class="field-rule" style="text-align: center">第一次使用 LINE／Google 登入會自動建立會員。</p>
      <div class="auth-links">
        <router-link to="/login">已經有帳號？前往登入</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import BranchSelect from '@/components/BranchSelect.vue'
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { register, getLineAuthorizeUrl, getGoogleAuthorizeUrl } from '@/api/member'
import { isInLineApp } from '@/utils/liff'
import PasswordRules from '@/components/PasswordRules.vue'
import { isValidPassword, PASSWORD_MESSAGE, PASSWORD_PLACEHOLDER } from '@/utils/password'
import { isValidPhone, PHONE_MESSAGE } from '@/utils/phone'

const router = useRouter()
const form = reactive({ username: '', password: '', email: '', phone: '', realName: '' })
const confirmPassword = ref('')
const loading = ref(false)

async function handleRegister() {
  if (!isValidPassword(form.password)) {
    ElMessage.warning(PASSWORD_MESSAGE)
    return
  }
  if (form.password !== confirmPassword.value) {
    ElMessage.warning('兩次輸入的密碼不一致')
    return
  }
  if (!isValidPhone(form.phone)) {
    ElMessage.warning(PHONE_MESSAGE)
    return
  }
  loading.value = true
  try {
    await register(form)
    ElMessage.success('註冊成功，請登入')
    router.push('/login')
  } finally {
    loading.value = false
  }
}

// LINE / Google 登入：導到授權頁，授權完成會回到 /line-callback 或 /google-callback；沒有帳號會自動建立
const OAUTH_REDIRECT_KEY = 'oauth_login_redirect'
const AUTHORIZE_URL_APIS = { line: getLineAuthorizeUrl, google: getGoogleAuthorizeUrl }
const inLineApp = isInLineApp()
const oauthLoading = ref('')

async function startOAuth(provider) {
  oauthLoading.value = provider
  try {
    const url = await AUTHORIZE_URL_APIS[provider]()
    try {
      sessionStorage.setItem(OAUTH_REDIRECT_KEY, '/services')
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
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: var(--ink);
  padding: 32px 24px;
}
.auth-card {
  width: 400px;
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
.field-rule {
  width: 100%;
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
.auth-links {
  margin-top: 12px;
  text-align: center;
  font-size: 14px;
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
</style>
