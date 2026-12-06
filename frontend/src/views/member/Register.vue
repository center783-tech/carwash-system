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
import { ElMessage } from 'element-plus'
import { register } from '@/api/member'
import PasswordRules from '@/components/PasswordRules.vue'
import { isValidPassword, PASSWORD_MESSAGE, PASSWORD_PLACEHOLDER } from '@/utils/password'
import { isValidPhone, PHONE_MESSAGE } from '@/utils/phone'

const router = useRouter()
const form = reactive({ username: '', password: '', email: '', phone: '', realName: '' })
const loading = ref(false)

async function handleRegister() {
  if (!isValidPassword(form.password)) {
    ElMessage.warning(PASSWORD_MESSAGE)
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
</style>
