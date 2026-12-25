import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'

/** 測試用：把元件或 vnode 畫成純文字，不需要瀏覽器 */
export async function renderHtml(content, props) {
  const vnode = content?.__v_isVNode
  return renderToString(vnode ? createSSRApp({ render: () => content }) : createSSRApp(content, props))
}

export async function renderText(content, props) {
  return (await renderHtml(content, props)).replace(/<!--.*?-->/g, '').replace(/<[^>]+>/g, '')
}
