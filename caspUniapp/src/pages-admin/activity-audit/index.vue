<template>
  <view class="casp-page casp-grid activity-audit">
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
        <wd-button type="primary" size="small" @click="onApprove(item)">通过</wd-button>
        <wd-button type="error" size="small" @click="openReject(item)">驳回</wd-button>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>

    <wd-popup
      v-model="showReject"
      position="center"
      closable
      custom-style="width: 86vw; max-width: 520px; background: transparent; overflow: visible;"
    >
      <view class="modal">
        <view class="modal-title">驳回活动：{{ rejectTarget?.activityTitle ?? '' }}</view>
        <wd-textarea
          v-model="rejectRemark"
          placeholder="驳回原因（必填，≤500）"
          :maxlength="500"
          show-word-limit
        />
        <view class="btns">
          <wd-button type="info" size="small" @click="showReject = false">取消</wd-button>
          <wd-button type="primary" size="small" :disabled="submitting" @click="doReject">确认驳回</wd-button>
        </view>
      </view>
    </wd-popup>
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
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

const message = useMessage()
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
    uni.switchTab({ url: '/pages/mine/index' })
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
  message
    .confirm({
      title: '审核通过',
      msg: `确定通过活动「${item.activityTitle ?? ''}」吗？`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doApprove(item.id as string)
      }
    })
    .catch(() => {})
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

