<template>
  <view class="casp-page casp-grid credit">
    <view class="card summary">
      <view class="row-head">
        <text class="title">学分总览</text>
        <text class="total">{{ summary?.totalCredit ?? 0 }} 分</text>
      </view>
      <view class="row"><text class="k">记录数</text><text class="v">{{ summary?.totalCount ?? 0 }}</text></view>
      <view v-for="t in summary?.typeList ?? []" :key="t.creditType" class="row">
        <text class="k">{{ t.creditTypeText ?? creditTypeText(t.creditType) }}</text>
        <text class="v">{{ t.totalCredit ?? 0 }} {{ creditUnit(t.creditType) }} · {{ t.count ?? 0 }} 条</text>
      </view>
    </view>

    <view v-if="paged.list.value.length === 0" class="empty">{{ paged.loading.value ? '加载中…' : '暂无学分记录' }}</view>

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title" @click="goDetail(item.activityId)">{{ item.activityTitle ?? '-' }}</text>
        <text class="badge badge-green">{{ item.creditTypeText ?? item.creditType ?? '-' }}</text>
      </view>
      <view class="row">
        <text class="k">{{ item.creditType === 'STUDY_HOURS' ? '学时' : '学分' }}</text>
        <text class="v score">{{ item.credit ?? 0 }} {{ creditUnit(item.creditType) }}</text>
      </view>
      <view v-if="item.schoolYear || item.semester" class="row">
        <text class="k">学年学期</text><text class="v">{{ item.schoolYear ?? '-' }} {{ item.semester ?? '-' }}</text>
      </view>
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
import { creditTypeText, creditUnit } from '@/utils/format'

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

