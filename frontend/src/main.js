import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhTw from 'element-plus/es/locale/lang/zh-tw'
import 'dayjs/locale/zh-tw'
import 'element-plus/dist/index.css'
import './assets/styles/theme.css'
import './assets/styles/mobile.css'
import { setupMobileTable } from './utils/mobileTable'
import { liffAutoLogin } from './utils/liff'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './store/auth'

async function bootstrap() {
  const app = createApp(App)

  app.use(createPinia())
  // 在 LINE App 裡要先跑完 LIFF 自動登入，router 第一次導頁時才會是已登入狀態
  const lineResult = await liffAutoLogin(useAuthStore())
  app.use(router)
  app.use(ElementPlus, { locale: zhTw })

  app.mount('#app')
  setupMobileTable()

  // LINE 帳號還沒綁定會員，且使用者要去需要登入的頁面（被導到登入頁）時，改去綁定頁
  if (lineResult && !lineResult.linked) {
    await router.isReady()
    const route = router.currentRoute.value
    if (route.name === 'Login') {
      try {
        sessionStorage.setItem('line_login_redirect', route.query.redirect || '/services')
      } catch {
        // 無法儲存時登入後回到預設頁
      }
      router.replace({ name: 'LineCallback', state: { lineResult: { ...lineResult } } })
    }
  }
}

bootstrap()
