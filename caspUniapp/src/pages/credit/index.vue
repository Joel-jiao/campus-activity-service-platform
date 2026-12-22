<template>
  <view class="credit">
    <view class="card summary">
      <view class="row-head">
        <text class="title">学分总览</text>
        <text class="total">{{ summary?.totalCredit ?? 0 }} 分</text>
      </view>
      <view class="row"><text class="k">记录数</text><text class="v">{{ summary?.totalCount ?? 0 }}</text></view>
      <view v-for="t in summary?.typeList ?? []" :key="t.creditType" class="row">
        <text class="k">{{ t.creditTypeText ?? t.creditType }}</text>
        <text class="v">{{ t.totalCredit ?? 0 }} 分 · {{ t.count ?? 0 }} 条</text>
      </view>
    </view>

    <view v-if="paged.list.value.length === 0" class="empty">{{ paged.loading.value ? '加载中…' : '暂无学分记录' }}</view>

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title" @click="goDetail(item.activityId)">{{ item.activityTitle ?? '-' }}</text>
        <text class="badge badge-green">{{ item.creditTypeText ?? item.creditType ?? '-' }}</text>
      </view>
      <view class="row"><text class="k">学分</text><text class="v score">{{ item.credit ?? 0 }}</text></view>
      <view class="row"><text class="k">获得时间</text><text class="v">{{ item.acquireTime ?? '-' }}</text></view>
      <view v-if="item.remark" class="row"><text class="k">备注</text><text class="v">{{ item.remark }}</text></view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import type { CreditQueryRequest, CreditSummaryVO, CreditVO } from '@/api/generated'
import { getMySummary, listMyCreditVOByPage } from '@/api/modules/credit'
import { usePagedList } from '@/hooks/usePagedList'
import { requireLogin, handleAuthError } from '@/utils/auth'

const summary = ref<CreditSummaryVO | null>(null)

const paged = usePagedList<CreditQueryRequest, CreditVO>(listMyCreditVOByPage, {})

requireLogin()

function reloadAll(): void {
  getMySummary()
    .then((res) => {
      summary.value = res
    })
    .catch((err: unknown) => handleAuthError(err))
  paged.refresh().catch((err: unknown) => handleAuthError(err))
}

onShow(reloadAll)

function goDetail(activityId?: string): void {
  if (activityId) {
    uni.navigateTo({ url: `/pages/activity-detail/index?id=${activityId}` })
  }
}

onPullDownRefresh(async () => {
  try {
    await Promise.all([paged.refresh(), getMySummary().then((res) => (summary.value = res))])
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
.credit { padding: 24rpx; font-size: 28rpx; color: #333; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.summary { background: #ecf5ff; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.total { font-size: 36rpx; font-weight: bold; color: #409eff; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 160rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.score { color: #409eff; font-weight: bold; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
</style>
