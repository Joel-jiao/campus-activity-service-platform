<template>
  <view class="login">
    <view class="title">账号登录</view>
    <view class="field">
      <text class="label">账号</text>
      <wd-input v-model="account" placeholder="学号 / 账号" clearable />
    </view>
    <view class="field">
      <text class="label">口令</text>
      <wd-input v-model="password" placeholder="请输入口令" :show-password="true" />
    </view>
    <view class="btns">
      <wd-button type="primary" size="large" block @click="onLogin">登录</wd-button>
      <text class="hint">注册入口预留（F2 不调用写接口）</text>
    </view>
    <view class="result" v-if="last.code !== '-'">
      <view>code: {{ last.code }}</view>
      <view>message: {{ last.message }}</view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { userLogin } from '@/api/modules/user'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { ApiError } from '@/api/types'
import { handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'

const account = ref('')
const password = ref('')
const last = reactive<{ code: string; message: string }>({ code: '-', message: '-' })

async function onLogin(): Promise<void> {
  if (!account.value || !password.value) {
    handleAuthError(new ApiError(40000, '请输入账号和口令'))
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
    last.code = '0'
    last.message = 'ok'
    successToast('登录成功')
    uni.reLaunch({ url: '/pages/activity/index' })
  } catch (err) {
    if (err instanceof ApiError) {
      last.code = String(err.code)
      last.message = err.message
    }
    handleAuthError(err)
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
.hint { display: block; color: #6e6e73; font-size: 24rpx; margin-top: 16rpx; }
.result { margin-top: 24rpx; padding: 16rpx; background: #f5f5f7; border-radius: 8rpx; word-break: break-all; }
</style>
