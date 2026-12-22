<template>
  <view class="activity-audit">
    <view class="tabs">
      <view
        v-for="(label, idx) in statusLabels"
        :key="label"
        class="tab"
        :class="{ active: statusIndex === idx }"
        @click="onTab(idx)"
      >{{ label }}</view>
    </view>

    <view v-if="ready && !paged.loading.value && paged.list.value.length === 0" class="empty">暂无活动</view>

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title">{{ item.activityTitle ?? '-' }}</text>
        <text :class="statusClass(item.status)">{{ activityStatusText(item.status) }}</text>
      </view>
      <view class="row"><text class="k">分类</text><text class="v">{{ categoryNameOf(item.categoryId) }}</text></view>
      <view class="row"><text class="k">发起人</text><text class="v">{{ item.organizerName || item.organizerId || '-' }}</text></view>
      <view class="row"><text class="k">时间</text><text class="v">{{ item.startTime ?? '-' }} ~ {{ item.endTime ?? '-' }}</text></view>
      <view class="row"><text class="k">名额</text><text class="v">{{ maxText(item.maxParticipants) }} · 学分 {{ item.credit ?? 0 }}</text></view>
      <view v-if="item.activityDesc" class="desc">{{ item.activityDesc }}</view>
      <view v-if="item.auditRemark" class="row"><text class="k">审核备注</text><text class="v">{{ item.auditRemark }}</text></view>
      <view v-if="item.status === 0" class="btns">
        <button size="mini" @click="onApprove(item)">通过</button>
        <button size="mini" @click="openReject(item)">驳回</button>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>

    <view v-if="showReject" class="mask" @click="showReject = false">
      <view class="modal" @click.stop>
        <view class="modal-title">驳回活动：{{ rejectTarget?.activityTitle ?? '' }}</view>
        <textarea
          v-model="rejectRemark"
          class="textarea"
          maxlength="500"
          placeholder="驳回原因（必填，≤500）"
        />
        <view class="btns">
          <button size="mini" @click="showReject = false">取消</button>
          <button size="mini" :disabled="submitting" @click="doReject">确认驳回</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { Activity, ActivityQueryRequest } from '@/api/generated'
import { auditActivity, listAdminActivityByPage } from '@/api/modules/activity'
import { listCategory } from '@/api/modules/activityCategory'
import { ApiError } from '@/api/types'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {activityStatusText, statusClass, stripEmptyParams, withConcurrentRetry, showTip} from '@/utils/format'

const statusLabels = ['待审核', '已驳回', '全部']
const STATUS_VALUES: Array<number | undefined> = [0, 4, undefined]

const ready = ref(false)
const statusIndex = ref(0)
const categories = ref<Array<{ id?: string; categoryName?: string }>>([])
const showReject = ref(false)
const rejectTarget = ref<Activity | null>(null)
const rejectRemark = ref('')
const submitting = ref(false)

function fetcher(query: ActivityQueryRequest): Promise<PageResult<Activity>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as ActivityQueryRequest
  return listAdminActivityByPage(body)
}

const paged = usePagedList<ActivityQueryRequest, Activity>(fetcher, { status: 0 }, 10)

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
  loadCategories()
  paged.refresh().catch((err: unknown) => handleAuthError(err))
})

function backToPortal(): void {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack({ delta: 1 })
  } else {
    uni.reLaunch({ url: '/pages-admin/index/index' })
  }
}

async function loadCategories(): Promise<void> {
  try {
    categories.value = await listCategory()
  } catch (err) {
    handleAuthError(err)
  }
}

function categoryNameOf(categoryId?: string): string {
  const hit = categories.value.find((c) => c.id === categoryId)
  return hit?.categoryName ?? categoryId ?? '-'
}

function maxText(max?: number): string {
  return Number(max ?? 0) <= 0 ? '名额不限' : `名额 ${max}`
}

function onTab(index: number): void {
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<ActivityQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function onApprove(item: Activity): void {
  if (!item.id) {
    return
  }
  uni.showModal({
    title: '审核通过',
    content: `确定通过活动「${item.activityTitle ?? ''}」吗？`,
    success: (res) => {
      if (res.confirm) {
        doApprove(item.id as string)
      }
    },
  })
}

async function doApprove(id: string): Promise<void> {
  if (submitting.value) {
    return
  }
  submitting.value = true
  try {
    await withConcurrentRetry(() => auditActivity({ id, approved: true }))
    successToast('已通过')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  } finally {
    submitting.value = false
  }
}

function openReject(item: Activity): void {
  rejectTarget.value = item
  rejectRemark.value = ''
  showReject.value = true
}

async function doReject(): Promise<void> {
  if (submitting.value || !rejectTarget.value?.id) {
    return
  }
  const remark = rejectRemark.value.trim()
  if (!remark) {
    showTip('驳回原因不能为空')
    return
  }
  if (remark.length > 500) {
    showTip('驳回原因不能超过 500 个字符')
    return
  }
  submitting.value = true
  try {
    await withConcurrentRetry(() => auditActivity({ id: rejectTarget.value?.id as string, approved: false, remark }))
    successToast('已驳回')
    showReject.value = false
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  } finally {
    submitting.value = false
  }
}

function onActionError(err: unknown): void {
  handleAuthError(err)
  if (!(err instanceof ApiError) || (err.code !== 40100 && err.code !== 40101)) {
    paged.refresh().catch((err2: unknown) => handleAuthError(err2))
  }
}

onPullDownRefresh(async () => {
  try {
    if (ready.value) {
      await paged.refresh()
    }
  } catch (err) {
    handleAuthError(err)
  } finally {
    uni.stopPullDownRefresh()
  }
})

onReachBottom(() => {
  if (ready.value) {
    paged.loadMore().catch((err: unknown) => handleAuthError(err))
  }
})
</script>

<style>
.activity-audit { padding: 24rpx; font-size: 28rpx; color: #333; }
.tabs { display: flex; gap: 12rpx; margin-bottom: 20rpx; }
.tab { padding: 8rpx 24rpx; border: 1rpx solid #ddd; border-radius: 8rpx; color: #666; }
.tab.active { background: #007aff; color: #fff; border-color: #007aff; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 120rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.desc { color: #666; margin: 8rpx 0; white-space: pre-wrap; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.badge-orange { background: #faecd8; color: #e6a23c; }
.badge-gray { background: #f0f0f0; color: #999; }
.badge-red { background: #fde2e2; color: #f56c6c; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
.mask { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.4); display: flex; align-items: center; justify-content: center; }
.modal { width: 600rpx; background: #fff; border-radius: 12rpx; padding: 24rpx; }
.modal-title { font-weight: bold; margin-bottom: 16rpx; }
.textarea { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx; width: auto; height: 160rpx; }
</style>
