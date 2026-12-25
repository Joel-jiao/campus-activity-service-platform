<template>
  <view class="casp-page notification-send">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else class="form">
      <view class="field">
        <text class="label">接收人用户 ID *</text>
        <wd-textarea
          v-model="recipientsText"
          :maxlength="4000"
          placeholder="多个用户 ID 用逗号/空格/换行分隔（去重后 1~200 个，仅纯数字）"
          show-word-limit
        />
        <view class="hint">
          去重后人数：{{ parsed.list.length }}
          <text v-if="parsed.invalid.length > 0" class="error-text">（含非数字：{{ parsed.invalid.join('、') }}）</text>
        </view>
      </view>
      <view class="field">
        <text class="label">通知标题 *</text>
        <wd-input v-model="title" :maxlength="256" placeholder="标题（必填，≤256）" clearable />
      </view>
      <view class="field">
        <text class="label">通知内容 *</text>
        <wd-textarea v-model="content" :maxlength="1024" placeholder="内容（必填，≤1024）" show-word-limit />
      </view>
      <view class="field">
        <text class="label">通知类型</text>
        <wd-picker
          :columns="notifyTypeLabels"
          :model-value="notifyTypeLabels[notifyTypeIndex]"
          @confirm="onTypePicked"
        />
      </view>
      <view class="field">
        <text class="label">业务类型</text>
        <wd-input v-model="bizType" :maxlength="64" placeholder="可选，如 activity" clearable />
      </view>
      <view class="field">
        <text class="label">业务 ID</text>
        <wd-input v-model="bizId" placeholder="可选，关联业务 ID" clearable />
      </view>
      <wd-button type="primary" size="large" block :disabled="submitting" @click="onSubmit">{{ submitting ? '发送中…' : '发送通知' }}</wd-button>
    </view>
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import { sendNotifications } from '@/api/modules/notification'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {withConcurrentRetry, showTip} from '@/utils/format'

const notifyTypeLabels = ['系统通知', '活动通知', '审核通知', '报名通知', '签到通知', '学分通知']
const NOTIFY_TYPE_VALUES = ['system', 'activity', 'audit', 'signUp', 'checkIn', 'credit']

const message = useMessage()
const ready = ref(false)
const recipientsText = ref('')
const title = ref('')
const content = ref('')
const notifyTypeIndex = ref(0)
const bizType = ref('')
const bizId = ref('')
const submitting = ref(false)

const parsed = computed(() => {
  const tokens = recipientsText.value
    .split(/[,，、;；\s]+/)
    .map((item) => item.trim())
    .filter((item) => item !== '')
  const list = Array.from(new Set(tokens))
  const invalid = list.filter((item) => !/^\d+$/.test(item))
  return { list, invalid }
})

onLoad(async () => {
  if (!requireLogin()) {
    return
  }
  const store = useUserStore()
  if (!store.state.role) {
    await store.restore()
  }
  if (!requireRole('admin')) {
    setTimeout(backToPortal, 800)
    return
  }
  ready.value = true
})

function backToPortal(): void {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack({ delta: 1 })
  } else {
    uni.switchTab({ url: '/pages/mine/index' })
  }
}

function onTypePicked(event: { value?: string | number }): void {
  const index = notifyTypeLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  notifyTypeIndex.value = index
}

function onSubmit(): void {
  if (submitting.value) {
    return
  }
  const { list, invalid } = parsed.value
  if (list.length === 0) {
    showTip('请填写接收人用户 ID')
    return
  }
  if (invalid.length > 0) {
    showTip('接收人必须为纯数字用户 ID')
    return
  }
  if (list.length > 200) {
    showTip('单次最多向 200 位用户发送通知')
    return
  }
  const titleText = title.value.trim()
  if (!titleText) {
    showTip('通知标题不能为空')
    return
  }
  if (titleText.length > 256) {
    showTip('通知标题不能超过 256 个字符')
    return
  }
  const contentText = content.value.trim()
  if (!contentText) {
    showTip('通知内容不能为空')
    return
  }
  if (contentText.length > 1024) {
    showTip('通知内容不能超过 1024 个字符')
    return
  }
  message
    .confirm({
      title: '发送通知',
      msg: `确认向 ${list.length} 位用户发送通知吗？`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doSend(list, titleText, contentText)
      }
    })
    .catch(() => {})
}

async function doSend(userIds: string[], titleText: string, contentText: string): Promise<void> {
  submitting.value = true
  try {
    const count = await withConcurrentRetry(() =>
      sendNotifications({
        userIds,
        title: titleText,
        content: contentText,
        notifyType: NOTIFY_TYPE_VALUES[notifyTypeIndex.value],
        bizType: bizType.value.trim() || undefined,
        bizId: bizId.value.trim() || undefined,
      }),
    )
    successToast(`已发送 ${count} 条`)
  } catch (err) {
    handleAuthError(err)
  } finally {
    submitting.value = false
  }
}
</script>

