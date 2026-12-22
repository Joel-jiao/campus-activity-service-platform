<template>
  <view class="notification">
    <view class="toolbar">
      <button size="mini" :disabled="paged.list.value.length === 0" @click="onReadAll">全部已读</button>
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
  </view>
</template>

<script setup lang="ts">
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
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

/** tabBar 中通知页的索引（0 活动 / 1 我的报名 / 2 通知 / 3 我的） */
const NOTIFICATION_TAB_INDEX = 2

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
  uni.showModal({
    title: '删除通知',
    content: `确定删除「${item.title ?? ''}」吗？`,
    success: (res) => {
      if (res.confirm) {
        deleteNotification({ id: item.id as string })
          .then(() => {
            paged.refresh().catch((err: unknown) => handleAuthError(err))
            syncBadge()
          })
          .catch((err: unknown) => handleAuthError(err))
      }
    },
  })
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

<style>
.notification { padding: 24rpx; font-size: 28rpx; color: #333; }
.toolbar { display: flex; justify-content: flex-end; margin-bottom: 16rpx; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.card.unread { background: #fdf6ec; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 8rpx; }
.title { flex: 1; font-weight: bold; }
.dot { color: #f56c6c; margin-right: 8rpx; }
.content { white-space: pre-wrap; margin-bottom: 8rpx; }
.row-foot { display: flex; justify-content: space-between; align-items: center; }
.muted { color: #999; font-size: 24rpx; }
.del { color: #f56c6c; font-size: 24rpx; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-blue { background: #d9ecff; color: #409eff; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
</style>
