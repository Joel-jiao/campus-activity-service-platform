<template>
  <view class="login">
    <view class="title">账号登录</view>
    <view class="field">
      <text class="label">账号</text>
      <wd-input v-model="account" placeholder="学号 / 账号" clearable />
    </view>
    <view class="field">
      <text class="label">密码</text>
      <wd-input v-model="password" placeholder="请输入密码" :show-password="true" />
    </view>
    <view class="btns">
      <wd-button type="primary" size="large" block @click="onLogin">登录</wd-button>
      <!-- #ifdef MP-WEIXIN -->
      <wd-button type="info" size="large" block class="wx-btn" @click="onWxLogin">微信登录</wd-button>
      <!-- #endif -->
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { userLogin } from '@/api/modules/user'
import { login as wxLogin } from '@/api/modules/wx'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { ApiError } from '@/api/types'
import { handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import type { LoginUserVO } from '@/api/generated'

const account = ref('')
const password = ref('')

async function onLogin(): Promise<void> {
  if (!account.value || !password.value) {
    handleAuthError(new ApiError(40000, '请输入账号和密码'))
    return
  }
  try {
    const user = await userLogin({
      userAccount: account.value,
      userPassword: password.value,
    })
    if (user.loginToken) {
      tokenStore.set(user.loginToken)
    }
    useUserStore().setLogin(user)
    successToast('登录成功')
    uni.reLaunch({ url: '/pages/activity/index' })
  } catch (err) {
    handleAuthError(err)
  }
}

async function onWxLogin(): Promise<void> {
  try {
    const loginRes = await uni.login()
    const code = (loginRes as { code?: string }).code
    if (!code) {
      handleAuthError(new ApiError(40000, '未获取到微信登录凭证'))
      return
    }
    const res = await wxLogin({ code })
    if (res.loginToken) {
      tokenStore.set(res.loginToken)
    }
    const store = useUserStore()
    store.setNeedBind(Boolean(res.needBind))
    if (res.userInfo) {
      store.setLogin(res.userInfo as LoginUserVO)
    }
    if (res.needBind) {
      // 微信登录后必须绑定系统内已有学号账号才能进入系统
      uni.reLaunch({ url: '/pages/wx-login/index' })
      return
    }
    await store.restore()
    uni.reLaunch({ url: '/pages/activity/index' })
  } catch (err) {
    handleAuthError(err, true)
  }
}
</script>

<style>
.login { padding: 32rpx; font-size: 28rpx; color: #1d1d1f; }
.title { font-size: 40rpx; font-weight: bold; margin-bottom: 32rpx; }
.field { display: flex; align-items: center; margin-bottom: 20rpx; }
.label { width: 100rpx; color: #6e6e73; }
.input { flex: 1; height: 76rpx; line-height: 76rpx; border: 1px solid #d2d2d7; border-radius: 8rpx; padding: 0 16rpx; }
.login .field .wd-input { flex: 1; min-width: 0; display: flex; align-items: center; box-sizing: border-box; height: 44px; padding: 0 12px; background: var(--casp-bg-card); border: 1px solid var(--casp-border-strong); border-radius: var(--casp-radius-md); }
.login .field .wd-input::after { display: none; }
.btns { margin-top: 32rpx; }
.primary { background: #0071e3; color: #fff; }
.wx-btn { margin-top: 20rpx; }
</style>
