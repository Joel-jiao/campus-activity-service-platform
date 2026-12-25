<template>
  <view class="casp-page casp-grid activity-manage">
    <view class="filters">
      <wd-input
        v-model="keyword"
        class="kw input"
        placeholder="搜索活动标题"
        confirm-type="search"
        clearable
        @confirm="onSearch"
      />
      <wd-picker :columns="statusLabels" :model-value="statusLabels[statusIndex]" @confirm="onStatusPicked">
        <view class="picker">{{ statusLabels[statusIndex] }}</view>
      </wd-picker>
    </view>

    <view class="toolbar">
      <wd-button type="primary" size="small" @click="goAdd">新增活动</wd-button>
      <wd-button v-if="isAdmin" type="info" size="small" plain @click="goAudit">活动审核</wd-button>
      <text class="muted">共 {{ paged.total.value }} 条</text>
    </view>

    <wd-status-tip
      v-if="!paged.loading.value && paged.list.value.length === 0"
      image=""
      tip="暂无活动"
      custom-class="empty"
    />

    <view v-for="item in paged.list.value" :key="item.id" class="card">
      <view class="row-head">
        <text class="title">{{ item.activityTitle ?? '-' }}</text>
        <wd-tag :type="statusTagType(item.status)" plain round>{{ activityStatusText(item.status) }}</wd-tag>
      </view>
      <view class="row"><text class="k">分类</text><text class="v">{{ categoryNameOf(item) }}</text></view>
      <view class="row">
        <text class="k">报名</text>
        <text class="v">{{ item.signUpStartTime ?? '-' }} ~ {{ item.signUpEndTime ?? '-' }}</text>
      </view>
      <view class="row">
        <text class="k">活动</text>
        <text class="v">{{ item.startTime ?? '-' }} ~ {{ item.endTime ?? '-' }}</text>
      </view>
      <view class="row">
        <text class="k">名额</text>
        <text class="v">{{ item.currentParticipants ?? 0 }} / {{ maxText(item.maxParticipants) }}（余 {{ formatRemaining(item.maxParticipants, item.currentParticipants) }}）</text>
        <text class="credit">学分 {{ item.credit ?? 0 }}</text>
      </view>
      <view class="row">
        <text class="k">发起人</text>
        <text class="v">{{ item.organizerName || item.organizerId || '-' }}</text>
      </view>

      <view v-if="expandedId === item.id && statsMap[item.id ?? '']" class="stats">
        <view class="stats-title">报名统计</view>
        <view class="stats-grid">
          <text class="stat">有效 {{ statsMap[item.id ?? '']?.effectiveCount ?? 0 }}</text>
          <text class="stat">待审核 {{ statsMap[item.id ?? '']?.pendingCount ?? 0 }}</text>
          <text class="stat">已通过 {{ statsMap[item.id ?? '']?.approvedCount ?? 0 }}</text>
          <text class="stat">已签到 {{ statsMap[item.id ?? '']?.checkedInCount ?? 0 }}</text>
          <text class="stat">已取消 {{ statsMap[item.id ?? '']?.canceledCount ?? 0 }}</text>
          <text class="stat">爽约 {{ statsMap[item.id ?? '']?.absentCount ?? 0 }}</text>
          <text class="stat">已驳回 {{ statsMap[item.id ?? '']?.rejectedCount ?? 0 }}</text>
        </view>
      </view>

      <view class="btns">
        <wd-button type="info" size="small" plain @click="toggleStats(item)">{{ expandedId === item.id ? '收起统计' : '统计' }}</wd-button>
        <wd-button type="info" size="small" plain @click="goEdit(item)">编辑</wd-button>
        <wd-button v-if="item.status === 1" type="error" size="small" plain @click="onCancel(item)">取消</wd-button>
        <wd-button type="error" size="small" plain @click="onDelete(item)">删除</wd-button>
        <wd-button v-if="isAdmin" type="info" size="small" plain @click="goAudit">审核</wd-button>
        <wd-button v-if="isAdmin" type="info" size="small" plain @click="onRecount(item)">重算名额</wd-button>
        <wd-button type="info" size="small" plain @click="goSignUp(item)">报名名单</wd-button>
        <wd-button type="info" size="small" plain @click="goCheckIn(item)">签到管理</wd-button>
        <wd-button type="info" size="small" plain @click="goCredit(item)">学分发放</wd-button>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      <wd-loading v-if="paged.loading.value" size="14" />
      <text>{{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}</text>
    </view>

    <view class="msg-box">
      <wd-message-box />
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import type { ActivityQueryRequest, ActivityStatisticsVO } from '@/api/generated'
import {
  cancelActivity,
  deleteActivity,
  getActivityStatistics,
  listAdminActivityByPage,
  listMyActivityVOByPage,
  recountParticipants,
} from '@/api/modules/activity'
import { listCategory } from '@/api/modules/activityCategory'
import { ApiError } from '@/api/types'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {
  activityStatusText,
  formatRemaining,
  stripEmptyParams,
  withConcurrentRetry,
} from '@/utils/format'

interface ActivityRow {
  id?: string
  activityTitle?: string
  categoryId?: string
  categoryName?: string
  status?: number
  startTime?: string
  endTime?: string
  signUpStartTime?: string
  signUpEndTime?: string
  maxParticipants?: number
  currentParticipants?: number
  organizerId?: string
  organizerName?: string
  credit?: number
}

const statusLabels = ['全部状态', '待审核', '已通过', '进行中', '已结束', '已驳回', '已取消']
const STATUS_VALUES: Array<number | undefined> = [undefined, 0, 1, 2, 3, 4, 5]

const store = useUserStore()
const message = useMessage()
const isAdmin = computed(() => store.state.role === 'admin')
const keyword = ref('')
const statusIndex = ref(0)
const expandedId = ref('')
const categories = ref<Array<{ id?: string; categoryName?: string }>>([])
const statsMap = reactive<Record<string, ActivityStatisticsVO>>({})

function fetcher(query: ActivityQueryRequest): Promise<PageResult<ActivityRow>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as ActivityQueryRequest
  return isAdmin.value ? listAdminActivityByPage(body) : listMyActivityVOByPage(body)
}

const paged = usePagedList<ActivityQueryRequest, ActivityRow>(fetcher, { keyword: '' }, 10)

requireLogin()
paged.refresh().catch((err: unknown) => handleAuthError(err))
loadCategories()

onShow(() => {
  paged.refresh().catch((err: unknown) => handleAuthError(err))
})

async function loadCategories(): Promise<void> {
  try {
    categories.value = await listCategory()
  } catch (err) {
    handleAuthError(err)
  }
}

function categoryNameOf(item: ActivityRow): string {
  if (item.categoryName) {
    return item.categoryName
  }
  const hit = categories.value.find((c) => c.id === item.categoryId)
  return hit?.categoryName ?? item.categoryId ?? '-'
}

function maxText(max?: number): string {
  return Number(max ?? 0) <= 0 ? '不限' : String(max)
}

function statusTagType(status?: number): 'success' | 'warning' | 'default' {
  if (status === 1 || status === 3) {
    return 'success'
  }
  if (status === 0 || status === 2) {
    return 'warning'
  }
  return 'default'
}

function onSearch(): void {
  paged.reload({ keyword: keyword.value } as Partial<ActivityQueryRequest>).catch((err: unknown) => handleAuthError(err))
}

function onStatusChange(event: { detail: { value: string | number } }): void {
  const index = Number(event.detail.value)
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<ActivityQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function onStatusPicked(event: { value?: string | number }): void {
  const index = statusLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  onStatusChange({ detail: { value: index } })
}

function goAdd(): void {
  uni.navigateTo({ url: '/pages-admin/activity-form/index' })
}

function goEdit(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  uni.navigateTo({ url: `/pages-admin/activity-form/index?id=${item.id}` })
}

function goAudit(): void {
  uni.navigateTo({ url: '/pages-admin/activity-audit/index' })
}

function goSignUp(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  uni.navigateTo({
    url: `/pages-admin/signup-manage/index?activityId=${item.id}&title=${encodeURIComponent(item.activityTitle ?? '')}`,
  })
}

function goCheckIn(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  uni.navigateTo({
    url: `/pages-admin/checkin-manage/index?activityId=${item.id}&title=${encodeURIComponent(item.activityTitle ?? '')}`,
  })
}

function goCredit(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  uni.navigateTo({
    url: `/pages-admin/credit-manage/index?activityId=${item.id}&title=${encodeURIComponent(item.activityTitle ?? '')}`,
  })
}

async function toggleStats(item: ActivityRow): Promise<void> {
  if (!item.id) {
    return
  }
  if (expandedId.value === item.id) {
    expandedId.value = ''
    return
  }
  try {
    const stats = await getActivityStatistics(item.id)
    statsMap[item.id] = stats
    expandedId.value = item.id
  } catch (err) {
    onActionError(err)
  }
}

function onCancel(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  message
    .confirm({
      title: '取消活动',
      msg: `确定取消活动「${item.activityTitle ?? ''}」吗？`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doCancel(item.id as string)
      }
    })
    .catch(() => {})
}

async function doCancel(id: string): Promise<void> {
  try {
    await withConcurrentRetry(() => cancelActivity({ id }))
    successToast('已取消活动')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  }
}

function onDelete(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  message
    .confirm({
      title: '删除活动',
      msg: `确定删除活动「${item.activityTitle ?? ''}」吗？`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doDelete(item.id as string)
      }
    })
    .catch(() => {})
}

async function doDelete(id: string): Promise<void> {
  try {
    await withConcurrentRetry(() => deleteActivity({ id }))
    successToast('已删除活动')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  }
}

function onRecount(item: ActivityRow): void {
  if (!item.id) {
    return
  }
  message
    .confirm({
      title: '重算名额',
      msg: `确定按有效报名重算「${item.activityTitle ?? ''}」的报名人数吗？`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doRecount(item.id as string)
      }
    })
    .catch(() => {})
}

async function doRecount(id: string): Promise<void> {
  try {
    const count = await withConcurrentRetry(() => recountParticipants({ id }))
    successToast(`重算完成，当前有效报名 ${count} 人`)
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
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
    await Promise.all([loadCategories(), paged.refresh()])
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

<style scoped>
.filters :deep(.wd-input.input::after) {
  display: none;
}

.toolbar :deep(.wd-button.is-primary),
.toolbar :deep(.wd-button.is-primary:hover) {
  color: var(--casp-bg-card);
  background: var(--casp-gradient-primary);
  border-color: transparent;
  box-shadow: none;
}

.btns :deep(.wd-button.is-small),
.toolbar :deep(.wd-button.is-small) {
  min-height: var(--wot-button-small-height, 32px);
}

.msg-box {
  position: absolute;
  width: 0;
  height: 0;
}
</style>

