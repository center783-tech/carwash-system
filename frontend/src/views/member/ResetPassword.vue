<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>
      <h2>重設密碼</h2>

      <el-result v-if="!token" icon="error" title="連結無效" sub-title="請由信件中的連結進入此頁。">
        <template #extra>
          <router-link to="/forgot-password">重新申請</router-link>
        </template>
      </el-result>

      <el-form v-else :model="form" label-position="top" @submit.prevent="handleSubmit">
        <FloatField v-model="form.newPassword" label="新密碼" type="password" autocomplete="new-password" :group="fields"
                    :check="passwordRule">
          <PasswordRules :password="form.newPassword" />
        </FloatField>
        <FloatField v-model="form.confirm" label="確認新密碼" type="password" autocomplete="new-password" :group="fields"
                    :check="confirmRule" />
        <SubmitButton :state="submit.state.value" block>重設密碼</SubmitButton>
      </el-form>

      <div class="auth-links">
        <router-link to="/login">返回登入</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { resetPassword } from '@/api/member'
import PasswordRules from '@/components/PasswordRules.vue'
import FloatField from '@/components/FloatField.vue'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'
import { createFieldGroup, passwordRule } from '@/utils/fieldGroup'

const route = useRoute()
const router = useRouter()
const token = route.query.token

const form = reactive({ newPassword: '', confirm: '' })
const submit = useSubmitState()
const fields = createFieldGroup()
const confirmRule = (v) => (v && v === form.newPassword ? '' : v ? '兩次輸入的密碼不一致' : '請再輸入一次新密碼')

async function handleSubmit() {
  if (submit.busy.value || !fields.validate()) return
  await submit.run(() => resetPassword(token, form.newPassword), { keep: true })
  ElMessage.success('密碼已重設，請使用新密碼登入')
  await submit.hold()
  router.push('/login')
}
</script>

<style scoped>
.auth-page {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: var(--chrome-bg);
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
.auth-links {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
}
</style>
