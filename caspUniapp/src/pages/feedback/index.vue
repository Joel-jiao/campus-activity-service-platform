<template>
  <view class="feedback">
    <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty">暂无我的评价</view>

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title" @click="goDetail(item.activityId)">{{ item.activityTitle ?? '-' }}</text>
        <text class="score">{{ item.score ?? 0 }} 星</text>
      </view>
      <view class="content">{{ item.content }}</view>
      <view class="muted">{{ item.createTime ?? '' }}</view>
      <view class="btns">
        <button size="mini" @click="goDetail(item.activityId)">去覆写</button>
        <button size="mini" @click="onDelete(item)">删除</button>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>
  </view>
</template>

<script setup lang="ts">
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import type { FeedbackQueryRequest, FeedbackVO } from '@/api/generated'
import { deleteFeedback, listMyFeedbackVOByPage } from '@/api/modules/feedback'
import { usePagedList } from '@/hooks/usePagedList'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import { withConcurrentRetry } from '@/utils/format'

const paged = usePagedList<FeedbackQueryRequest, FeedbackVO>(listMyFeedbackVOByPage, {})

requireLogin()
paged.refresh().catch((err: unknown) => handleAuthError(err))

onShow(() => {
  paged.refresh().catch((err: unknown) => handleAuthError(err))
})

function goDetail(activityId?: string): void {
  if (activityId) {
    uni.navigateTo({ url: `/pages/activity-detail/index?id=${activityId}` })
  }
}

function onDelete(item: FeedbackVO): void {
  if (!item.id) {
    return
  }
  uni.showModal({
    title: '删除评价',
    content: `确定删除对「${item.activityTitle ?? ''}」的评价吗？`,
    success: (res) => {
      if (res.confirm) {
        doDelete(item)
      }
    },
  })
}

async function doDelete(item: FeedbackVO): Promise<void> {
  try {
    await withConcurrentRetry(() => deleteFeedback({ id: item.id as string }))
    successToast('已删除')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    handleAuthError(err)
  }
}

onPullDownRefresh(async () => {
  try {
    await paged.refresh()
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
.feedback { padding: 24rpx; font-size: 28rpx; color: #333; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.score { color: #e6a23c; }
.content { white-space: pre-wrap; margin-bottom: 8rpx; }
.muted { color: #999; font-size: 24rpx; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
</style>
