<template>
  <div class="page-container">
    <h2>個人資料</h2>

    <el-card style="margin-bottom: 16px">
      <el-form :model="profileForm" @submit.prevent="handleUpdateProfile">
        <FloatField v-model="profileForm.username" label="帳號" disabled />
        <FloatField v-model="profileForm.email" label="Email" disabled />
        <FloatField v-model="profileForm.realName" label="姓名" autocomplete="name" />
        <FloatField v-model="profileForm.phone" label="手機" autocomplete="tel" inputmode="tel" maxlength="20"
                    :group="profileFields" :check="optionalPhoneRule" hint="09 開頭共 10 碼；預約前必須填寫，店家才能聯絡您" />
        <SubmitButton :state="profileSubmit.state.value">儲存變更</SubmitButton>
      </el-form>
    </el-card>

    <el-card>
      <h3>修改密碼</h3>
      <el-form :model="pwForm" @submit.prevent="handleChangePassword">
        <FloatField v-model="pwForm.oldPassword" label="原密碼" type="password" autocomplete="current-password"
                    :group="passwordFields" :check="required('請輸入原密碼')" :show-ok="false" />
        <FloatField v-model="pwForm.newPassword" label="新密碼" type="password" autocomplete="new-password"
                    :group="passwordFields" :check="passwordRule">
          <PasswordRules :password="pwForm.newPassword" />
        </FloatField>
        <FloatField v-model="pwForm.confirmPassword" label="確認新密碼" type="password" autocomplete="new-password"
                    :group="passwordFields" :check="confirmRule" />
        <div class="code-row">
          <FloatField v-model="pwForm.verificationCode" label="Email 驗證碼" autocomplete="one-time-code" inputmode="numeric"
                      maxlength="6" :group="passwordFields" :check="codeRule" />
          <el-button class="code-row__send" :loading="sendingCode" :disabled="cooldown > 0" @click="handleSendCode">
            {{ cooldown > 0 ? `${cooldown} 秒後可重寄` : '寄送驗證碼' }}
          </el-button>
        </div>
        <div class="code-hint">驗證碼會寄到 {{ profileForm.email || '您的註冊信箱' }}，5 分鐘內有效</div>
        <SubmitButton :state="passwordSubmit.state.value">修改密碼</SubmitButton>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted, onBeforeUnmount } from 'vue'
import { getMember, updateProfile, changePassword, sendPasswordCode } from '@/api/member'
import { useAuthStore } from '@/store/auth'
import PasswordRules from '@/components/PasswordRules.vue'
import { getPasswordConfirmationError } from '@/utils/passwordConfirmation'
import FloatField from '@/components/FloatField.vue'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'
import { createFieldGroup, required, passwordRule, optionalPhoneRule, codeRule } from '@/utils/fieldGroup'

const CODE_COOLDOWN_SECONDS = 60

const authStore = useAuthStore()
const profileForm = reactive({ username: '', email: '', realName: '', phone: '' })
const pwForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '', verificationCode: '' })
const confirmRule = (v) => getPasswordConfirmationError(pwForm.newPassword, v)
const profileSubmit = useSubmitState()
const passwordSubmit = useSubmitState()
const profileFields = createFieldGroup()
const passwordFields = createFieldGroup()
const sendingCode = ref(false)
const cooldown = ref(0)
let cooldownTimer = null

async function fetchProfile() {
  const member = await getMember(authStore.userId)
  Object.assign(profileForm, member, { realName: member.realName || '', phone: member.phone || '' })
}

async function handleUpdateProfile() {
  if (profileSubmit.busy.value || !profileFields.validate()) return
  // 後端會整筆覆蓋，頭像也要帶上，不然會被清掉
  const saved = await profileSubmit.run(() => updateProfile(authStore.userId, {
    realName: profileForm.realName,
    phone: profileForm.phone,
    avatarUrl: profileForm.avatarUrl
  }))
  profileForm.phone = saved?.phone ?? profileForm.phone
  ElMessage.success('個人資料已更新')
}

function startCooldown() {
  cooldown.value = CODE_COOLDOWN_SECONDS
  clearInterval(cooldownTimer)
  cooldownTimer = setInterval(() => {
    cooldown.value -= 1
    if (cooldown.value <= 0) clearInterval(cooldownTimer)
  }, 1000)
}

async function handleSendCode() {
  sendingCode.value = true
  try {
    await sendPasswordCode(authStore.userId)
    ElMessage.success('驗證碼已寄出，請至信箱查看')
    startCooldown()
  } finally {
    sendingCode.value = false
  }
}

async function handleChangePassword() {
  if (passwordSubmit.busy.value || !passwordFields.validate()) return
  await passwordSubmit.run(() => changePassword(authStore.userId, {
    oldPassword: pwForm.oldPassword,
    newPassword: pwForm.newPassword,
    verificationCode: pwForm.verificationCode
  }))
  ElMessage.success('密碼已修改')
  pwForm.oldPassword = ''
  pwForm.newPassword = ''
  pwForm.confirmPassword = ''
  pwForm.verificationCode = ''
  passwordFields.reset()
}

onMounted(fetchProfile)
onBeforeUnmount(() => {
  clearInterval(cooldownTimer)
  pwForm.oldPassword = ''
  pwForm.newPassword = ''
  pwForm.confirmPassword = ''
  pwForm.verificationCode = ''
})
</script>

<style scoped>
.page-container {
  max-width: 600px;
  margin: 24px auto;
  padding: 0 16px;
}

.el-form > .sb {
  margin-top: 12px;
}

.code-row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  width: 100%;
}
.code-row__send {
  flex: none;
  height: 56px;
}

.code-hint {
  margin: 0 0 16px;
  font-size: 12px;
  color: var(--el-color-info);
}
</style>
