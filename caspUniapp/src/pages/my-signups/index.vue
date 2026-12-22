<template>
  <view class="my-signups">
    <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty">暂无报名记录</view>

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title" @click="goDetail(item.activityId)">{{ item.activityTitle ?? '-' }}</text>
        <text :class="signUpStatusClass(item.status)">{{ item.statusText ?? '-' }}</text>
      </view>
      <view class="row"><text class="k">报名时间</text><text class="v">{{ item.signUpTime ?? '-' }}</text></view>
      <view class="row"><text class="k">活动时间</text><text class="v">{{ item.activityStartTime ?? '-' }}</text></view>
      <view class="row"><text class="k">地点</text><text class="v">{{ item.activityLocation ?? '-' }}</text></view>
      <view v-if="item.auditRemark" class="row"><text class="k">审核备注</text><text class="v">{{ item.auditRemark }}</text></view>
      <view class="btns">
        <button
          v-if="item.status === 1 && (item.activityStatus === 1 || item.activityStatus === 2)"
          size="mini"
          @click="goCheckIn(item)"
        >去签到</button>
        <button
          v-if="item.status === 0 || item.status === 1"
          size="mini"
          @click="onCancel(item)"
        >取消报名</button>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>
  </view>
</template>

<script setup lang="ts">
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import type { SignUpQueryRequest, SignUpVO } from '@/api/generated'
import { cancelSignUp, listMySignUpVOByPage } from '@/api/modules/signUp'
import { usePagedList } from '@/hooks/usePagedList'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { errorToast, successToast } from '@/utils/notify'
import { signUpStatusClass, withConcurrentRetry } from '@/utils/format'

const paged = usePagedList<SignUpQueryRequest, SignUpVO>(listMySignUpVOByPage, {})

requireLogin()
paged.refresh().catch((err: unknown) => handleAuthError(err))

// tab 页切回时刷新（报名状态可能在详情页发生变化）
onShow(() => {
  paged.refresh().catch((err: unknown) => handleAuthError(err))
})

function goDetail(activityId?: string): void {
  if (activityId) {
    uni.navigateTo({ url: `/pages/activity-detail/index?id=${activityId}` })
  }
}

function goCheckIn(item: SignUpVO): void {
  if (item.activityId) {
    uni.navigateTo({ url: `/pages/checkin/index?activityId=${item.activityId}` })
  }
}

function onCancel(item: SignUpVO): void {
  if (!item.id) {
    return
  }
  uni.showModal({
    title: '取消报名',
    content: `确定取消「${item.activityTitle ?? ''}」的报名吗？`,
    success: (res) => {
      if (res.confirm) {
        doCancel(item)
      }
    },
  })
}

async function doCancel(item: SignUpVO): Promise<void> {
  try {
    // cancelSignUp 的 IdRequest.id 为报名记录 id
    await withConcurrentRetry(() => cancelSignUp({ id: item.id as string }))
    successToast('已取消报名')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    // 40311/40315：toast + 局部刷新（D-5）
    errorToast(err)
    paged.refresh().catch((err2: unknown) => handleAuthError(err2))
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
.my-signups { padding: 24rpx; font-size: 28rpx; color: #333; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 160rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.badge-orange { background: #faecd8; color: #e6a23c; }
.badge-gray { background: #f0f0f0; color: #999; }
.badge-red { background: #fde2e2; color: #f56c6c; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
</style>
