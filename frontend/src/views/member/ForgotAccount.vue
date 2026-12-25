<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <router-link to="/" class="auth-brand">洗享快</router-link>
      <h2>{{ isPassword ? '忘記密碼' : '忘記帳號' }}</h2>

      <template v-if="!sent">
        <BranchSelect />
        <p class="hint">
          請輸入註冊時使用的 Email，我們會寄一封信給您，
          {{ isPassword ? '點開信中的連結即可設定新密碼。' : '點開信中的連結即可查看您的帳號。' }}
        </p>
        <el-form :model="form" label-position="top" novalidate @submit.prevent="handleSubmit">
          <FloatField v-model="form.email" label="註冊的 Email" type="email" autocomplete="email" :group="fields"
                      :check="emailRule" />
          <SubmitButton :state="submit.state.value" block>寄送連結</SubmitButton>
        </el-form>
      </template>

      <el-result v-else icon="success" title="信件已寄出">
        <template #sub-title>
          若此 Email 已註冊，您會收到一封信，連結 15 分鐘內有效。<br />
          沒收到請檢查垃圾郵件匣，或稍候再重新申請。
        </template>
      </el-result>

      <div class="auth-links">
        <router-link to="/login">返回登入</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import BranchSelect from '@/components/BranchSelect.vue'
import { computed, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { forgotPassword, forgotUsername } from '@/api/member'
import FloatField from '@/components/FloatField.vue'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'
import { createFieldGroup, emailRule } from '@/utils/fieldGroup'

const route = useRoute()
const isPassword = computed(() => route.name === 'ForgotPassword')

const form = reactive({ email: '' })
const submit = useSubmitState()
const fields = createFieldGroup()
const sent = ref(false)
watch(isPassword, () => {
  sent.value = false
  fields.reset()
})

async function handleSubmit() {
  if (submit.busy.value || !fields.validate()) return
  await submit.run(() => (isPassword.value ? forgotPassword : forgotUsername)(form.email.trim()), { keep: true })
  await submit.hold()
  sent.value = true
  submit.reset()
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
.hint {
  font-size: 14px;
  color: var(--ink-text-secondary);
  line-height: 1.6;
  margin-bottom: 16px;
}
.auth-links {
  margin-top: 16px;
  text-align: center;
  font-size: 14px;
}
</style>
