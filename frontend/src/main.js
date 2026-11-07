import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhTw from 'element-plus/es/locale/lang/zh-tw'
import 'dayjs/locale/zh-tw'
import 'element-plus/dist/index.css'
import './assets/styles/theme.css'
import './assets/styles/mobile.css'
import { setupMobileTable } from './utils/mobileTable'
import { liffAutoLogin, applyLiffState } from './utils/liff'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './store/auth'

async function bootstrap() {
  const app = createApp(App)

  app.use(createPinia())
  // 在 LINE App 裡要先跑完 LIFF 自動登入，router 第一次導頁時才會是已登入狀態
  await liffAutoLogin(useAuthStore())
  applyLiffState()
  app.use(router)
  app.use(ElementPlus, { locale: zhTw })

  app.mount('#app')
  setupMobileTable()
}

bootstrap()
