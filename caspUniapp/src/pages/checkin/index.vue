<template>
  <view class="casp-page checkin">
    <view class="card">
      <view class="title">活动签到</view>
      <view class="row"><text class="k">活动 ID</text><text class="v">{{ activityId || '-' }}</text></view>
      <view class="row"><text class="k">提示</text><text class="v">输入发起人公布的 6 位动态码完成签到</text></view>
      <wd-input
        v-model="code"
        placeholder="请输入 6 位签到码"
        :maxlength="6"
        clearable
        size="large"
        :no-border="true"
        custom-style="margin-top: 16px; border: 1px solid var(--casp-border-strong); border-radius: var(--casp-radius-md); background: var(--casp-bg-card); letter-spacing: 4px; text-align: center;"
      />
      <!-- #ifdef MP-WEIXIN -->
      <wd-button size="small" type="info" @click="onScan">扫码填入</wd-button>
      <!-- #endif -->
    </view>
    <wd-button type="primary" size="large" block :disabled="submitting" :loading="submitting" @click="onSubmit">提交签到</wd-button>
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
  // CORE D-11：主包页加载即登录守卫
  if (!requireLogin()) {
    return
  }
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
      // 返回来源页（详情）后由 onShow 刷新状态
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

