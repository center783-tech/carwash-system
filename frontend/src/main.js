import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'dayjs/locale/zh-tw'
// 一定要排在 App.vue 與 theme.css 之前：讓品牌色蓋過 Element Plus 的預設色，而不是反過來
import 'element-plus/theme-chalk/base.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import './assets/styles/theme.css'
import './assets/styles/mobile.css'
import { setupMobileTable } from './utils/mobileTable'
import { routeElMessage } from './utils/toast'
import { liffAutoLogin, applyLiffState } from './utils/liff'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './store/auth'

// 全站的 ElMessage.success / error / warning / info 改用角落通知（會員端與後台一起生效）
routeElMessage(ElMessage)

async function bootstrap() {
  const app = createApp(App)

  app.use(createPinia())
  // 在 LINE App 裡要先跑完 LIFF 自動登入，router 第一次導頁時才會是已登入狀態
  await liffAutoLogin(useAuthStore())
  applyLiffState()
  app.use(router)

  app.mount('#app')
  setupMobileTable()
}

bootstrap()
