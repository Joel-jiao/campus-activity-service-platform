<template>
  <view class="casp-page casp-grid feedback">
    <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty">暂无我的评价</view>

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title" @click="goDetail(item.activityId)">{{ item.activityTitle ?? '-' }}</text>
        <text class="score">{{ item.score ?? 0 }} 星</text>
      </view>
      <view class="content">{{ item.content }}</view>
      <view class="muted">{{ item.createTime ?? '' }}</view>
      <view class="btns">
        <wd-button size="small" type="info" @click="goDetail(item.activityId)">去覆写</wd-button>
        <wd-button size="small" type="error" @click="onDelete(item)">删除</wd-button>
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
import type { FeedbackQueryRequest, FeedbackVO } from '@/api/generated'
import { deleteFeedback, listMyFeedbackVOByPage } from '@/api/modules/feedback'
import { usePagedList } from '@/hooks/usePagedList'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import { withConcurrentRetry } from '@/utils/format'

const message = useMessage()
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
  message
    .confirm({ title: '删除评价', msg: `确定删除对「${item.activityTitle ?? ''}」的评价吗？`, zIndex: 1000 })
    .then((res) => {
      if (res.action === 'confirm') {
        doDelete(item)
      }
    })
    .catch(() => undefined)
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

