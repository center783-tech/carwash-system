<template>
  <div>
    <AdminNav />
    <div class="page-container">
      <h2>帳號安全</h2>
      <p class="hint">
        兩步驟驗證：登入時除了帳號密碼，還要輸入手機 Google Authenticator（或 Authy、Microsoft Authenticator）顯示的 6 位數驗證碼。
      </p>

      <el-alert
        v-if="status.required && !status.enabled"
        type="warning"
        show-icon
        :closable="false"
        title="系統要求總部管理員必須啟用兩步驟驗證，完成設定前其他後台功能都無法使用。"
        class="block"
      />

      <el-card v-loading="loading" class="block">
        <template #header>
          <div class="card-head">
            <span>目前狀態</span>
            <el-tag :type="status.enabled ? 'success' : 'info'">{{ status.enabled ? '已啟用' : '未啟用' }}</el-tag>
          </div>
        </template>

        <!-- 已啟用 -->
        <template v-if="status.enabled && !backupCodes.length">
          <p>剩餘備用碼：<b>{{ status.backupCodesRemaining }}</b> 組</p>
          <p v-if="status.backupCodesRemaining <= 2" class="warn">備用碼快用完了，建議重新產生。</p>
          <div class="actions">
            <el-button @click="openDialog('regenerate')">重新產生備用碼</el-button>
            <el-button v-if="!status.required" type="danger" plain @click="openDialog('disable')">關閉兩步驟驗證</el-button>
          </div>
          <p v-if="status.required" class="hint">依系統政策，總部管理員不能自行關閉；手機遺失請洽其他總部管理員重置。</p>
        </template>

        <!-- 未啟用，尚未開始 -->
        <template v-else-if="!status.enabled && !setup">
          <p>啟用前請先在手機安裝 Google Authenticator。</p>
          <el-button type="primary" :loading="working" @click="startSetup">開始設定</el-button>
        </template>

        <!-- 設定中：掃 QR、輸入第一組驗證碼 -->
        <template v-else-if="setup">
          <ol class="steps">
            <li>用手機的驗證器 App 掃描下方 QR code。</li>
            <li>
              無法掃描時，改為手動輸入密鑰（類型選「依時間」）：
              <code class="secret">{{ setup.secret }}</code>
              <el-button link type="primary" @click="copy(setup.secret, '密鑰')">複製</el-button>
            </li>
            <li>輸入 App 上顯示的 6 位數驗證碼，按「啟用」。</li>
          </ol>
          <img class="qr" :src="`data:image/png;base64,${setup.qrCodeBase64}`" alt="兩步驟驗證 QR code" />
          <el-form class="code-form" @submit.prevent="enable">
            <el-input v-model="code" maxlength="6" inputmode="numeric" autocomplete="one-time-code" placeholder="000000" />
            <el-button type="primary" :loading="working" :disabled="!/^\d{6}$/.test(code)" native-type="submit">啟用</el-button>
            <el-button @click="cancelSetup">取消</el-button>
          </el-form>
        </template>

        <!-- 啟用完成：備用碼只顯示這一次 -->
        <template v-if="backupCodes.length">
          <el-alert type="success" show-icon :closable="false" title="兩步驟驗證已啟用" />
          <p class="warn">
            下面的備用碼只會顯示這一次。手機遺失或無法取得驗證碼時，每組可用來登入一次，請截圖、抄下或下載後妥善保管。
          </p>
          <div class="codes">
            <code v-for="c in backupCodes" :key="c">{{ c }}</code>
          </div>
          <div class="actions">
            <el-button @click="copy(backupCodes.join('\n'), '備用碼')">複製全部</el-button>
            <el-button @click="downloadCodes">下載成文字檔</el-button>
          </div>
          <el-checkbox v-model="saved" class="saved">我已妥善保存備用碼</el-checkbox>
          <div>
            <el-button type="primary" :disabled="!saved" @click="finishCodes">完成</el-button>
          </div>
        </template>
      </el-card>

      <el-card class="block">
        <template #header>修改密碼</template>
        <el-form label-position="top" class="pw-form" @submit.prevent="submitPassword">
          <el-form-item label="目前密碼">
            <el-input v-model="pw.current" type="password" show-password autocomplete="current-password" />
          </el-form-item>
          <el-form-item label="新密碼">
            <el-input v-model="pw.next" type="password" show-password autocomplete="new-password" />
            <PasswordRules :password="pw.next" />
          </el-form-item>
          <el-form-item label="確認新密碼">
            <el-input v-model="pw.confirm" type="password" show-password autocomplete="new-password" />
          </el-form-item>
          <el-form-item v-if="status.enabled" label="驗證碼（或備用碼）">
            <el-input v-model="pw.code" maxlength="16" autocomplete="one-time-code" />
          </el-form-item>
          <el-button type="primary" :loading="working" :disabled="!passwordReady" native-type="submit">更新密碼</el-button>
          <p class="hint">更新後，其他已登入的裝置在登入期限內（最長 8 小時）仍可繼續使用。</p>
        </el-form>
      </el-card>

      <el-dialog v-model="dialog.visible" :title="dialog.type === 'disable' ? '關閉兩步驟驗證' : '重新產生備用碼'" width="420px">
        <p class="hint">
          {{ dialog.type === 'disable' ? '關閉後只用帳號密碼就能登入。' : '舊的備用碼會全部作廢。' }}請輸入目前密碼與驗證碼確認。
        </p>
        <el-form label-position="top" @submit.prevent="submitDialog">
          <el-form-item label="密碼">
            <el-input v-model="dialog.password" type="password" show-password autocomplete="current-password" />
          </el-form-item>
          <el-form-item label="驗證碼（或備用碼）">
            <el-input v-model="dialog.code" maxlength="16" autocomplete="one-time-code" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dialog.visible = false">取消</el-button>
          <el-button
            :type="dialog.type === 'disable' ? 'danger' : 'primary'"
            :loading="working"
            :disabled="!dialog.password || !dialog.code"
            @click="submitDialog"
          >
            確定
          </el-button>
        </template>
      </el-dialog>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import AdminNav from '@/components/AdminNav.vue'
import PasswordRules from '@/components/PasswordRules.vue'
import { changeAdminPassword } from '@/api/admin'
import { isValidPassword } from '@/utils/password'
import {
  getTotpStatus,
  totpSetup,
  totpEnable,
  totpDisable,
  totpRegenerateBackupCodes
} from '@/api/totp'

const router = useRouter()
const loading = ref(false)
const working = ref(false)
const status = reactive({ enabled: false, required: false, backupCodesRemaining: 0 })
// 密鑰、備用碼只放在這個元件的記憶體，不寫 localStorage、不輸出 console
const setup = ref(null)
const code = ref('')
const backupCodes = ref([])
const saved = ref(false)
const dialog = reactive({ visible: false, type: 'disable', password: '', code: '' })
// 修改密碼：只放在這個元件的記憶體，送出後清空
const pw = reactive({ current: '', next: '', confirm: '', code: '' })
const passwordReady = computed(
  () =>
    !!pw.current &&
    isValidPassword(pw.next) &&
    pw.next === pw.confirm &&
    (!status.enabled || pw.code.trim().length > 0)
)

async function submitPassword() {
  if (!passwordReady.value) return
  working.value = true
  try {
    await changeAdminPassword({
      currentPassword: pw.current,
      newPassword: pw.next,
      code: status.enabled ? pw.code.trim() : undefined
    })
    ElMessage.success('密碼已更新')
    Object.assign(pw, { current: '', next: '', confirm: '', code: '' })
  } catch {
    // 錯誤訊息已由 request.js 顯示（目前密碼錯誤、驗證碼錯誤、被鎖定）
    pw.code = ''
  } finally {
    working.value = false
  }
}

async function loadStatus() {
  loading.value = true
  try {
    Object.assign(status, await getTotpStatus())
  } finally {
    loading.value = false
  }
}

async function startSetup() {
  working.value = true
  try {
    setup.value = await totpSetup()
    code.value = ''
  } finally {
    working.value = false
  }
}

function cancelSetup() {
  setup.value = null
  code.value = ''
}

async function enable() {
  if (!/^\d{6}$/.test(code.value)) return
  working.value = true
  try {
    const res = await totpEnable(code.value)
    backupCodes.value = res.backupCodes
    saved.value = false
    setup.value = null
    code.value = ''
    status.enabled = true
    status.backupCodesRemaining = res.backupCodes.length
  } catch {
    code.value = ''
  } finally {
    working.value = false
  }
}

function finishCodes() {
  backupCodes.value = []
  saved.value = false
  // 政策要求啟用的情況下，設定完成後其他功能才解鎖，直接回總覽
  if (status.required) router.push('/admin/dashboard')
  else loadStatus()
}

function openDialog(type) {
  Object.assign(dialog, { visible: true, type, password: '', code: '' })
}

async function submitDialog() {
  if (!dialog.password || !dialog.code) return
  working.value = true
  try {
    if (dialog.type === 'disable') {
      await totpDisable(dialog.password, dialog.code.trim())
      ElMessage.success('已關閉兩步驟驗證')
      dialog.visible = false
      await loadStatus()
    } else {
      const res = await totpRegenerateBackupCodes(dialog.password, dialog.code.trim())
      dialog.visible = false
      backupCodes.value = res.backupCodes
      saved.value = false
    }
  } catch {
    // 錯誤訊息已由 request.js 顯示（密碼錯誤、驗證碼錯誤、被鎖定）
    dialog.code = ''
  } finally {
    working.value = false
  }
}

async function copy(text, label) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(`已複製${label}`)
  } catch {
    ElMessage.warning('無法自動複製，請手動選取')
  }
}

function downloadCodes() {
  const text = `洗享快 後台備用碼（每組只能使用一次）\n\n${backupCodes.value.join('\n')}\n`
  const url = URL.createObjectURL(new Blob([text], { type: 'text/plain;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = 'carwash-backup-codes.txt'
  a.click()
  URL.revokeObjectURL(url)
}

onMounted(loadStatus)
</script>

<style scoped>
.page-container {
  max-width: 640px;
  margin: 24px auto;
  padding: 0 16px;
}
.hint {
  margin: 4px 0 16px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.block {
  margin-bottom: 16px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 12px 0;
}
.warn {
  color: var(--el-color-warning-dark-2);
  font-size: 13px;
}
.steps {
  padding-left: 20px;
  line-height: 1.9;
}
.secret {
  display: inline-block;
  padding: 2px 8px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  letter-spacing: 0.08em;
  word-break: break-all;
}
/* QR code 一律白底加留白，深色模式才掃得到 */
.qr {
  display: block;
  box-sizing: content-box;
  width: 200px;
  height: 200px;
  margin: 8px auto 16px;
  padding: 12px;
  border-radius: 8px;
  background: #fff;
}
.code-form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.code-form .el-input {
  width: 160px;
}
.codes {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
  margin: 12px 0;
}
.codes code {
  padding: 8px;
  text-align: center;
  font-size: 16px;
  letter-spacing: 0.1em;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}
.pw-form {
  max-width: 360px;
}
.saved {
  display: block;
  margin: 8px 0 12px;
}
</style>
