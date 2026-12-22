<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { login as wxLogin } from '@/api/modules/wx'
import type { LoginUserVO } from '@/api/generated'

/**
 * F2 登录态恢复：仅在有 token 时用 getLoginUser() 恢复用户镜像态；
 * 小程序无 token 时静默 wx.login 换取会话（不强制跳页，由首页引导）。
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
      store.state.restored = true
      return
    }
    // #endif
    await store.restore()
  } catch {
    // 恢复失败不阻塞启动：清态即可（http.ts 已处理 40100 清 token）
    tokenStore.clear()
    store.clear()
    store.state.restored = true
  }
})
</script>

<style>
/*每个页面公共css */
</style>
