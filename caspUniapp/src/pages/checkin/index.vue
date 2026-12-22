<template>
  <view class="checkin">
    <view class="card">
      <view class="title">活动签到</view>
      <view class="row"><text class="k">活动 ID</text><text class="v">{{ activityId || '-' }}</text></view>
      <view class="row"><text class="k">提示</text><text class="v">输入发起人公布的 6 位动态码完成签到</text></view>
      <input
        v-model="code"
        class="code-input"
        maxlength="6"
        placeholder="请输入 6 位签到码"
      />
      <!-- #ifdef MP-WEIXIN -->
      <button size="mini" @click="onScan">扫码填入</button>
      <!-- #endif -->
    </view>
    <button :disabled="submitting" @click="onSubmit">提交签到</button>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import type { CheckInRequest } from '@/api/generated'
import { doCheckIn } from '@/api/modules/checkIn'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { errorToast, successToast } from '@/utils/notify'
import { withConcurrentRetry } from '@/utils/format'

const activityId = ref('')
const code = ref('')
const submitting = ref(false)

onLoad((options) => {
  const id = options && typeof options.activityId === 'string' ? options.activityId : ''
  activityId.value = id
  if (!id) {
    errorToast(new Error('缺少活动 id'))
  }
})

function onSubmit(): void {
  if (!requireLogin()) {
    return
  }
  if (!activityId.value) {
    errorToast(new Error('缺少活动 id'))
    return
  }
  if (!/^[0-9a-zA-Z]{6}$/.test(code.value)) {
    errorToast(new Error('请输入 6 位签到码（字母或数字）'))
    return
  }
  submitting.value = true
  const body: CheckInRequest = { activityId: activityId.value, code: code.value }
  withConcurrentRetry(() => doCheckIn(body))
    .then(() => {
      successToast('签到成功')
      // 返回来源页（我的报名/详情）后由 onShow 刷新状态
      setTimeout(() => uni.navigateBack(), 800)
    })
    .catch((err: unknown) => {
      // 40316 重复签到 / 40317 码错或过期：toast（D-5），40317 附加引导由后端 message 承载
      handleAuthError(err)
    })
    .finally(() => {
      submitting.value = false
    })
}

// #ifdef MP-WEIXIN
function onScan(): void {
  uni.scanCode({
    success: (res) => {
      const raw = typeof res.result === 'string' ? res.result : ''
      // 只回填不自动提交：取码内容（后端动态码为 6 位十六进制）
      const match = raw.match(/[0-9a-fA-F]{6}/)
      if (match) {
        code.value = match[0]
        uni.showToast({ icon: 'none', title: '已填入，请确认后提交' })
      } else {
        errorToast(new Error('二维码中未识别到 6 位签到码'))
      }
    },
    fail: () => {
      errorToast(new Error('扫码取消或失败'))
    },
  })
}
// #endif
</script>

<style>
.checkin { padding: 24rpx; font-size: 28rpx; color: #333; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 24rpx; }
.title { font-size: 34rpx; font-weight: bold; margin-bottom: 16rpx; }
.row { display: flex; margin-bottom: 8rpx; }
.k { width: 160rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.code-input { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 16rpx; margin: 20rpx 0; font-size: 40rpx; letter-spacing: 8rpx; text-align: center; }
</style>
