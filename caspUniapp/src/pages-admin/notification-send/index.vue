<template>
  <view class="casp-page notification-send">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else class="form">
      <view class="field">
        <text class="label">接收人 *</text>
        <view class="picker picker-trigger" @click="showUserPicker = true">
          <text class="picker-text" :class="{ placeholder: selectedUsers.length === 0 }">
            {{ selectedUsers.length > 0 ? `已选择 ${selectedUsers.length} 位用户` : '点击选择接收人' }}
          </text>
        </view>
        <view v-if="selectedUsers.length > 0" class="recipient-list">
          <view v-for="user in selectedUsers" :key="user.id" class="recipient-chip">
            <text class="recipient-name">{{ user.userName || '未命名用户' }}<text v-if="user.studentNo">（{{ user.studentNo }}）</text></text>
            <text class="recipient-remove" @click="removeRecipient(user.id)">×</text>
          </view>
        </view>
        <view class="hint">已选 {{ selectedUsers.length }} 人（最多 200 人，可在列表中按姓名或学号搜索）</view>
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
    <UserPickerPopup
      v-model="showUserPicker"
      multiple
      :selected="selectedUsers"
      title="选择接收人"
      @confirm="onRecipientsConfirm"
    />
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import { sendNotifications } from '@/api/modules/notification'
import UserPickerPopup, { type PickerUser } from '@/components/UserPickerPopup.vue'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {withConcurrentRetry, showTip} from '@/utils/format'

const notifyTypeLabels = ['系统通知', '活动通知', '审核通知', '报名通知', '签到通知', '学分通知']
const NOTIFY_TYPE_VALUES = ['system', 'activity', 'audit', 'signUp', 'checkIn', 'credit']

const message = useMessage()
const ready = ref(false)
const selectedUsers = ref<PickerUser[]>([])
const showUserPicker = ref(false)
const title = ref('')
const content = ref('')
const notifyTypeIndex = ref(0)
const bizType = ref('')
const bizId = ref('')
const submitting = ref(false)

function onRecipientsConfirm(users: PickerUser[]): void {
  selectedUsers.value = users
}

function removeRecipient(id: string): void {
  selectedUsers.value = selectedUsers.value.filter((user) => user.id !== id)
}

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
  const list = selectedUsers.value.map((user) => user.id)
  if (list.length === 0) {
    showTip('请选择接收人')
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

<style scoped>
.recipient-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.recipient-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 5px 10px;
  font-size: 12px;
  color: #1d1d1f;
  background: #f5f5f7;
  border: 1px solid #e8e8ed;
  border-radius: 999px;
}

.recipient-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recipient-remove {
  flex-shrink: 0;
  font-size: 14px;
  line-height: 1;
  color: #6e6e73;
  cursor: pointer;
}
</style>

