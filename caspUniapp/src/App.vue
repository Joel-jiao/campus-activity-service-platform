<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { login as wxLogin, session as wxSession } from '@/api/modules/wx'
import type { LoginUserVO } from '@/api/generated'

/**
 * F2 登录态恢复 + CORE D-11 登录强制：
 * - 有 token 时用 getLoginUser() 恢复用户镜像态；
 * - 小程序无 token 时先尝试静默 wx.login 换取会话；
 * - 静默登录仍未取得 token（H5 无 token / 小程序未绑定或失败）→ reLaunch 登录页，未登录不可进入系统。
 * 不读写浏览器 Cookie / 会话 ID —— 双端统一 X-Login-Token 主链路。
 */
onLaunch(async () => {
  const store = useUserStore()
  try {
    // #ifdef MP-WEIXIN
    if (!tokenStore.get()) {
      const loginRes = await uni.login()
      const code = (loginRes as { code?: string }).code
      if (code) {
        const wxResult = await wxLogin({ code })
        if (wxResult.loginToken) {
          tokenStore.set(wxResult.loginToken)
        }
        store.setNeedBind(Boolean(wxResult.needBind))
        if (wxResult.userInfo) {
          store.setLogin(wxResult.userInfo as LoginUserVO)
        }
      }
    }
    if (tokenStore.get()) {
      const sess = await wxSession()
      store.setNeedBind(Boolean(sess.needBind))
    }
    // #endif
    if (tokenStore.get()) {
      await store.restore()
    } else {
      store.state.restored = true
    }
  } catch {
    // 恢复失败不阻塞启动：清态即可（http.ts 已处理 40100 清 token）
    tokenStore.clear()
    store.clear()
    store.state.restored = true
  }
  // CORE D-11：无 token（且小程序静默登录未成功）→ 强制进入登录页
  if (!tokenStore.get()) {
    const pages = getCurrentPages()
    const current = pages.length > 0 ? pages[pages.length - 1].route : ''
    if (current !== 'pages/login/index' && current !== 'pages/wx-login/index') {
      uni.reLaunch({ url: '/pages/login/index' })
    }
  } else if (store.state.needBind) {
    // 小程序微信用户未绑定学号 → 进入绑定学号流程
    const pages = getCurrentPages()
    const current = pages.length > 0 ? pages[pages.length - 1].route : ''
    if (current !== 'pages/wx-login/index') {
      uni.reLaunch({ url: '/pages/wx-login/index' })
    }
  }
})
</script>

<style>
/*每个页面公共css */
</style>
