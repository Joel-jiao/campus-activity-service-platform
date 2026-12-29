<template>
  <!-- #ifdef MP-WEIXIN -->
  <view class="wxlogin">
    <view class="title">微信登录 · 绑定学号</view>
    <view class="hint">首次使用微信登录需绑定系统内已有学号账号，绑定成功后才能进入系统。</view>
    <view class="bind">
      <view class="field">
        <text class="label">学号</text>
        <wd-input v-model="studentNo" placeholder="请输入学号" clearable />
      </view>
      <view class="field">
        <text class="label">密码</text>
        <wd-input v-model="password" placeholder="请输入账号密码" :show-password="true" />
      </view>
      <view class="btns">
        <wd-button type="primary" size="large" block :disabled="submitting" @click="onBind">
          {{ submitting ? '绑定中...' : '绑定并进入系统' }}
        </wd-button>
      </view>
      <view class="error" v-if="errorText">{{ errorText }}</view>
      <view class="switch" @click="onSwitchAccount">使用账号密码登录</view>
    </view>
  </view>
  <!-- #endif -->
  <!-- #ifndef MP-WEIXIN -->
  <view class="wxlogin">
    <view class="title">微信登录</view>
    <view class="hint">仅微信小程序可用，请在微信开发者工具 / 真机中打开。</view>
  </view>
  <!-- #endif -->
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { bind as wxBind, session as wxSession } from '@/api/modules/wx'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { ApiError } from '@/api/types'
import { handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'

const store = useUserStore()
const studentNo = ref('')
const password = ref('')
const submitting = ref(false)
const errorText = ref('')

/** 进入绑定页先校验会话：未登录去登录页，已绑定直接进入系统 */
async function ensureSession(): Promise<void> {
  if (!tokenStore.get()) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  try {
    const sess = await wxSession()
    store.setNeedBind(Boolean(sess.needBind))
    if (!sess.needBind) {
      uni.reLaunch({ url: '/pages/activity/index' })
    }
  } catch (err) {
    handleAuthError(err, true)
  }
}

onLoad(() => {
  void ensureSession()
})

async function onBind(): Promise<void> {
  errorText.value = ''
  if (!studentNo.value.trim() || !password.value) {
    errorText.value = '请输入学号和密码'
    return
  }
  submitting.value = true
  try {
    await wxBind({ studentNo: studentNo.value.trim(), password: password.value })
    // 绑定成功后按 session 复核 needBind=false 才放行进入系统
    const sess = await wxSession()
    store.setNeedBind(Boolean(sess.needBind))
    if (sess.needBind) {
      errorText.value = '绑定未生效，请确认学号与系统账号一致'
      return
    }
    await store.restore()
    successToast('绑定成功')
    uni.reLaunch({ url: '/pages/activity/index' })
  } catch (err) {
    if (err instanceof ApiError) {
      errorText.value = err.message
    }
    handleAuthError(err, true)
  } finally {
    submitting.value = false
  }
}

function onSwitchAccount(): void {
  tokenStore.clear()
  store.clear()
  uni.reLaunch({ url: '/pages/login/index' })
}
</script>

<style>
.wxlogin { padding: 32rpx; font-size: 28rpx; color: #1d1d1f; }
.title { font-size: 40rpx; font-weight: bold; margin-bottom: 16rpx; }
.hint { color: #6e6e73; line-height: 1.6; margin-bottom: 24rpx; }
.bind { margin-top: 8rpx; }
.field { display: flex; align-items: center; margin-bottom: 20rpx; }
.label { width: 100rpx; color: #6e6e73; }
.wxlogin .field .wd-input { flex: 1; min-width: 0; display: flex; align-items: center; box-sizing: border-box; height: 44px; padding: 0 12px; background: var(--casp-bg-card); border: 1px solid var(--casp-border-strong); border-radius: var(--casp-radius-md); }
.wxlogin .field .wd-input::after { display: none; }
.btns { margin-top: 32rpx; }
.primary { background: #0071e3; color: #fff; }
.error { margin-top: 16rpx; color: #dc2626; font-size: 26rpx; }
.switch { margin-top: 24rpx; color: #0071e3; font-size: 26rpx; text-align: center; }
</style>
