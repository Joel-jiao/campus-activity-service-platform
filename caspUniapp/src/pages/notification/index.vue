<template>
  <view class="casp-page casp-grid notification">
    <view class="toolbar">
      <wd-button size="small" type="info" :disabled="paged.list.value.length === 0" @click="onReadAll">全部已读</wd-button>
    </view>

    <view v-if="paged.list.value.length === 0" class="empty">{{ paged.loading.value ? '加载中…' : '暂无通知' }}</view>

    <view
      v-for="item in paged.list.value"
      :key="item.id"
      class="card"
      :class="{ unread: item.isRead === 0 }"
      @click="onTap(item)"
    >
      <view class="row-head">
        <text class="title">
          <text v-if="item.isRead === 0" class="dot">●</text>
          {{ item.title ?? '(无标题)' }}
        </text>
        <text class="badge badge-blue">{{ item.notifyTypeText ?? item.notifyType ?? '-' }}</text>
      </view>
      <view class="content">{{ item.content }}</view>
      <view class="row-foot">
        <text class="muted">{{ item.createTime ?? '' }}</text>
        <text class="del" @click.stop="onDelete(item)">删除</text>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>

    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import type { NotificationQueryRequest, NotificationVO } from '@/api/generated'
import {
  deleteNotification,
  getUnreadCount,
  listNotificationVOByPage,
  readAllNotifications,
  readNotification,
} from '@/api/modules/notification'
import { usePagedList } from '@/hooks/usePagedList'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'

/** tabBar 中通知页的索引（0 活动 / 1 通知 / 2 我的） */
const NOTIFICATION_TAB_INDEX = 1

const message = useMessage()
const paged = usePagedList<NotificationQueryRequest, NotificationVO>(listNotificationVOByPage, {})

requireLogin()
paged.refresh().catch((err: unknown) => handleAuthError(err))

onShow(() => {
  paged.refresh().catch((err: unknown) => handleAuthError(err))
  syncBadge()
})

function syncBadge(): void {
  getUnreadCount()
    .then((count) => {
      const num = Number(count ?? 0)
      if (num > 0) {
        uni.setTabBarBadge({ index: NOTIFICATION_TAB_INDEX, text: String(num) })
      } else {
        uni.removeTabBarBadge({ index: NOTIFICATION_TAB_INDEX })
      }
    })
    .catch((err: unknown) => handleAuthError(err))
}

function onTap(item: NotificationVO): void {
  if (item.isRead !== 0 || !item.id) {
    return
  }
  readNotification({ id: item.id })
    .then(() => {
      item.isRead = 1
      syncBadge()
    })
    .catch((err: unknown) => handleAuthError(err))
}

function onReadAll(): void {
  readAllNotifications()
    .then((count) => {
      successToast(`已读 ${count ?? 0} 条`)
      paged.refresh().catch((err: unknown) => handleAuthError(err))
      syncBadge()
    })
    .catch((err: unknown) => handleAuthError(err))
}

function onDelete(item: NotificationVO): void {
  if (!item.id) {
    return
  }
  message
    .confirm({ title: '删除通知', msg: `确定删除「${item.title ?? ''}」吗？`, zIndex: 1000 })
    .then((res) => {
      if (res.action === 'confirm') {
        deleteNotification({ id: item.id as string })
          .then(() => {
            paged.refresh().catch((err: unknown) => handleAuthError(err))
            syncBadge()
          })
          .catch((err: unknown) => handleAuthError(err))
      }
    })
    .catch(() => undefined)
}

onPullDownRefresh(async () => {
  try {
    await paged.refresh()
    syncBadge()
  } catch (err) {
    handleAuthError(err)
  } finally {
    uni.stopPullDownRefresh()
  }
})

onReachBottom(() => {
  paged.loadMore().catch((err: unknown) => handleAuthError(err))
})
</script>

