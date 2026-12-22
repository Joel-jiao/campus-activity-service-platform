<template>
  <view class="login">
    <view class="title">账号登录</view>
    <view class="field">
      <text class="label">账号</text>
      <input class="input" v-model="account" placeholder="学号 / 账号" />
    </view>
    <view class="field">
      <text class="label">口令</text>
      <input class="input" v-model="password" password placeholder="请输入口令" />
    </view>
    <view class="btns">
      <button class="primary" @click="onLogin">登录</button>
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
.login { padding: 32rpx; font-size: 28rpx; color: #333; }
.title { font-size: 40rpx; font-weight: bold; margin-bottom: 32rpx; }
.field { display: flex; align-items: center; margin-bottom: 20rpx; }
.label { width: 100rpx; color: #888; }
.input { flex: 1; height: 76rpx; line-height: 76rpx; border: 1px solid #ddd; border-radius: 8rpx; padding: 0 16rpx; }
.btns { margin-top: 32rpx; }
.primary { background: #007aff; color: #fff; }
.hint { display: block; color: #aaa; font-size: 24rpx; margin-top: 16rpx; }
.result { margin-top: 24rpx; padding: 16rpx; background: #f5f5f5; border-radius: 8rpx; word-break: break-all; }
</style>
