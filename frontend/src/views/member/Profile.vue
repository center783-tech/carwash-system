<template>
  <div class="page-container">
    <h2>個人資料</h2>

    <el-card style="margin-bottom: 16px">
      <el-form :model="profileForm" label-width="100px" @submit.prevent="handleUpdateProfile">
        <el-form-item label="帳號">
          <el-input v-model="profileForm.username" disabled />
        </el-form-item>
        <el-form-item label="Email">
          <el-input v-model="profileForm.email" disabled />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="profileForm.realName" />
        </el-form-item>
        <el-form-item label="手機">
          <el-input v-model="profileForm.phone" placeholder="0912345678" maxlength="20" />
          <div class="code-hint">09 開頭共 10 碼；預約前必須填寫，店家才能聯絡您</div>
        </el-form-item>
        <el-button type="primary" :loading="savingProfile" native-type="submit">儲存變更</el-button>
      </el-form>
    </el-card>

    <el-card>
      <h3>修改密碼</h3>
      <el-form :model="pwForm" label-width="100px" @submit.prevent="handleChangePassword">
        <el-form-item label="原密碼">
          <el-input v-model="pwForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密碼">
          <el-input v-model="pwForm.newPassword" type="password" show-password :placeholder="PASSWORD_PLACEHOLDER" />
          <PasswordRules :password="pwForm.newPassword" />
        </el-form-item>
        <el-form-item label="確認新密碼">
          <el-input v-model="pwForm.confirmPassword" type="password" show-password placeholder="請再輸入一次新密碼" />
          <p v-if="confirmationError" class="field-rule field-error">{{ confirmationError }}</p>
        </el-form-item>
        <el-form-item label="驗證碼">
          <div class="code-row">
            <el-input v-model="pwForm.verificationCode" maxlength="6" placeholder="6 位數 Email 驗證碼" />
            <el-button :loading="sendingCode" :disabled="cooldown > 0" @click="handleSendCode">
              {{ cooldown > 0 ? `${cooldown} 秒後可重寄` : '寄送驗證碼' }}
            </el-button>
          </div>
          <div class="code-hint">驗證碼會寄到 {{ profileForm.email || '您的註冊信箱' }}，5 分鐘內有效</div>
        </el-form-item>
        <el-button type="primary" :loading="savingPassword" native-type="submit">修改密碼</el-button>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { computed, reactive, ref, onMounted, onBeforeUnmount } from 'vue'
import { getMember, updateProfile, changePassword, sendPasswordCode } from '@/api/member'
import { useAuthStore } from '@/store/auth'
import PasswordRules from '@/components/PasswordRules.vue'
import { isValidPassword, PASSWORD_MESSAGE, PASSWORD_PLACEHOLDER } from '@/utils/password'
import { getPasswordConfirmationError } from '@/utils/passwordConfirmation'
import { isValidPhone, PHONE_MESSAGE } from '@/utils/phone'

const CODE_COOLDOWN_SECONDS = 60

const authStore = useAuthStore()
const profileForm = reactive({ username: '', email: '', realName: '', phone: '' })
const pwForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '', verificationCode: '' })
const confirmationError = computed(() =>
  pwForm.confirmPassword && pwForm.newPassword !== pwForm.confirmPassword
    ? getPasswordConfirmationError(pwForm.newPassword, pwForm.confirmPassword)
    : ''
)
const savingProfile = ref(false)
const savingPassword = ref(false)
const sendingCode = ref(false)
const cooldown = ref(0)
let cooldownTimer = null

async function fetchProfile() {
  const member = await getMember(authStore.userId)
  Object.assign(profileForm, member)
}

async function handleUpdateProfile() {
  if (profileForm.phone && !isValidPhone(profileForm.phone)) {
    ElMessage.warning(PHONE_MESSAGE)
    return
  }
  savingProfile.value = true
  try {
    // 後端會整筆覆蓋，頭像也要帶上，不然會被清掉
    const saved = await updateProfile(authStore.userId, {
      realName: profileForm.realName,
      phone: profileForm.phone,
      avatarUrl: profileForm.avatarUrl
    })
    profileForm.phone = saved?.phone ?? profileForm.phone
    ElMessage.success('個人資料已更新')
  } finally {
    savingProfile.value = false
  }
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
  const passwordConfirmationError = getPasswordConfirmationError(pwForm.newPassword, pwForm.confirmPassword)
  if (passwordConfirmationError) {
    ElMessage.warning(passwordConfirmationError)
    return
  }
  if (!isValidPassword(pwForm.newPassword)) {
    ElMessage.warning(PASSWORD_MESSAGE)
    return
  }
  savingPassword.value = true
  try {
    await changePassword(authStore.userId, {
      oldPassword: pwForm.oldPassword,
      newPassword: pwForm.newPassword,
      verificationCode: pwForm.verificationCode
    })
    ElMessage.success('密碼已修改')
    pwForm.oldPassword = ''
    pwForm.newPassword = ''
    pwForm.confirmPassword = ''
    pwForm.verificationCode = ''
  } finally {
    savingPassword.value = false
  }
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

.code-row {
  display: flex;
  gap: 8px;
  width: 100%;
}

.code-hint {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
}

.field-error {
  color: #e02424;
}
</style>
