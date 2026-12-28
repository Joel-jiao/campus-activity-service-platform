<template>
  <!-- #ifdef MP-WEIXIN -->
  <view class="wxlogin">
    <view class="title">小程序登录与绑定</view>
    <view class="card">
      <view class="row"><text class="k">会话状态</text><text class="v">{{ sessionText }}</text></view>
      <view class="row"><text class="k">needBind</text><text class="v">{{ needBind ? '是' : '否' }}</text></view>
      <view class="row"><text class="k">最近 code</text><text class="v">{{ last.code }}</text></view>
      <view class="row"><text class="k">最近 message</text><text class="v">{{ last.message }}</text></view>
    </view>

    <view class="btns">
      <wd-button size="small" type="primary" @click="onWxLogin">微信登录</wd-button>
      <wd-button size="small" type="info" @click="onCheckSession">校验会话</wd-button>
      <wd-button size="small" type="info" @click="onWxLogout">登出</wd-button>
    </view>

    <view class="bind" v-if="needBind">
      <view class="subtitle">绑定学号</view>
      <wd-input v-model="studentNo" placeholder="学号" clearable />
      <wd-input v-model="password" placeholder="口令" :show-password="true" />
      <wd-button type="primary" size="large" block @click="onBind">绑定</wd-button>
    </view>

    <!-- 手机号入口占位：隐私协议未声明、真机 getPhoneNumber code 未联调，补测并入 F6 §6.3 -->
    <view class="phone-slot" v-if="false">
      <wd-button type="info" @click="onPhone">获取手机号</wd-button>
    </view>
  </view>
  <!-- #endif -->
  <!-- #ifndef MP-WEIXIN -->
  <view class="wxlogin">
    <view class="title">小程序登录</view>
    <view class="hint">仅微信小程序可用，请在微信开发者工具 / 真机中打开。</view>
  </view>
  <!-- #endif -->
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { login as wxLogin, session as wxSession, bind as wxBind, logout as wxLogout } from '@/api/modules/wx'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { ApiError } from '@/api/types'
import { handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import type { LoginUserVO } from '@/api/generated'

const store = useUserStore()
const studentNo = ref('')
const password = ref('')
const last = reactive<{ code: string; message: string }>({ code: '-', message: '-' })
const needBind = computed(() => store.state.needBind)
const sessionText = computed(() => (tokenStore.get() ? '已登录(token)' : '未登录'))

function recordOk(message = 'ok'): void {
  last.code = '0'
  last.message = message
}

function recordErr(err: unknown): void {
  if (err instanceof ApiError) {
    last.code = String(err.code)
    last.message = err.message
  }
  handleAuthError(err, true)
}

async function onWxLogin(): Promise<void> {
  try {
    const loginRes = await uni.login()
    const code = (loginRes as { code?: string }).code
    if (!code) {
      throw new ApiError(40000, '未获取到 wx.login code')
    }
    const res = await wxLogin({ code })
    if (res.loginToken) {
      tokenStore.set(res.loginToken)
    }
    store.setNeedBind(Boolean(res.needBind))
    if (res.userInfo) {
      store.setLogin(res.userInfo as LoginUserVO)
    }
    recordOk()
    successToast('微信登录成功')
  } catch (err) {
    recordErr(err)
  }
}

async function onCheckSession(): Promise<void> {
  try {
    const res = await wxSession()
    store.setNeedBind(Boolean(res.needBind))
    recordOk()
  } catch (err) {
    recordErr(err)
  }
}

async function onBind(): Promise<void> {
  if (!studentNo.value || !password.value) {
    handleAuthError(new ApiError(40000, '请输入学号和口令'))
    return
  }
  try {
    const res = await wxBind({ studentNo: studentNo.value, password: password.value })
    store.setNeedBind(false)
    // 绑定成功后按 session 复核 needBind=false
    const sess = await wxSession()
    store.setNeedBind(Boolean(sess.needBind))
    recordOk(`userId=${res.userId ?? '-'}`)
    successToast('绑定成功')
    await store.restore()
    if (!sess.needBind) {
      uni.reLaunch({ url: '/pages/activity/index' })
    }
  } catch (err) {
    recordErr(err)
  }
}

async function onWxLogout(): Promise<void> {
  try {
    await wxLogout()
    tokenStore.clear()
    store.clear()
    recordOk()
    successToast('已登出')
    uni.reLaunch({ url: '/pages/login/index' })
  } catch (err) {
    recordErr(err)
  }
}

// 手机号入口占位（F2 不调用；隐私协议与真机 code 未就绪，补测并入 F6）
// eslint-disable-next-line @typescript-eslint/no-unused-vars
async function onPhone(): Promise<void> {
  return
}
</script>

<style>
.wxlogin { padding: 32rpx; font-size: 28rpx; color: #1d1d1f; }
.title { font-size: 40rpx; font-weight: bold; margin-bottom: 24rpx; }
.subtitle { font-size: 32rpx; font-weight: bold; margin: 24rpx 0 12rpx; }
.card { padding: 16rpx; background: #f5f5f7; border-radius: 8rpx; margin-bottom: 24rpx; }
.row { display: flex; margin-bottom: 8rpx; }
.k { width: 200rpx; color: #6e6e73; }
.v { flex: 1; word-break: break-all; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; }
.bind { margin-top: 24rpx; }
.input { height: 76rpx; line-height: 76rpx; border: 1px solid #d2d2d7; border-radius: 8rpx; padding: 0 16rpx; margin-bottom: 12rpx; }
.wxlogin .bind .wd-input { display: flex; align-items: center; box-sizing: border-box; height: 44px; margin-bottom: 12px; padding: 0 12px; background: var(--casp-bg-card); border: 1px solid var(--casp-border-strong); border-radius: var(--casp-radius-md); }
.wxlogin .bind .wd-input::after { display: none; }
.primary { background: #0071e3; color: #fff; margin-top: 12rpx; }
.hint { color: #6e6e73; margin-top: 24rpx; }
</style>
