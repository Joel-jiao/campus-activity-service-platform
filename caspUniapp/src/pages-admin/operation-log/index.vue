<template>
  <view class="operation-log">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else>
      <view class="filters">
        <input v-model="userId" class="kw" placeholder="用户 ID" />
        <input v-model="module" class="kw" placeholder="模块（精确匹配，≤64）" maxlength="64" />
      </view>
      <view class="filters">
        <picker :range="operationTypeLabels" @change="onTypeChange">
          <view class="picker">{{ operationTypeLabels[typeIndex] }}</view>
        </picker>
        <picker :range="statusLabels" @change="onStatusChange">
          <view class="picker">{{ statusLabels[statusIndex] }}</view>
        </picker>
        <input v-model="keyword" class="kw" placeholder="关键字（描述/用户名/目标ID）" confirm-type="search" @confirm="onSearch" />
      </view>
      <view class="time-label">操作时间范围</view>
      <DateTimePicker v-model="startTime" placeholder="开始时间" />
      <DateTimePicker v-model="endTime" placeholder="结束时间" />
      <view class="toolbar">
        <button size="mini" @click="onSearch">查询</button>
        <text class="muted">共 {{ paged.total.value }} 条</text>
      </view>

      <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty-sm">暂无日志</view>

      <view v-for="item in paged.list.value" :key="item.id" class="card" @click="toggle(item.id)">
        <view class="row-head">
          <text class="title">{{ operationTypeText(item.operationType) }} · {{ item.module ?? '-' }}</text>
          <text :class="item.status === 1 ? 'badge badge-green' : 'badge badge-red'">{{ item.status === 1 ? '成功' : '失败' }}</text>
        </view>
        <view class="row"><text class="k">时间</text><text class="v">{{ item.operationTime ?? '-' }}</text></view>
        <view class="row"><text class="k">用户</text><text class="v">{{ item.userName || item.userId || '-' }}</text></view>
        <view class="row"><text class="k">描述</text><text class="v">{{ item.description ?? '-' }}</text></view>
        <view class="row"><text class="k">耗时</text><text class="v">{{ item.costTime ?? '-' }} ms</text></view>

        <view v-if="expandedId === item.id" class="detail">
          <view class="row"><text class="k">方法</text><text class="v">{{ item.requestMethod ?? '-' }}</text></view>
          <view class="row"><text class="k">URL</text><text class="v">{{ item.requestUrl ?? '-' }}</text></view>
          <view class="row"><text class="k">参数</text><text class="v param">{{ item.requestParam ?? '-' }}</text></view>
          <view class="row"><text class="k">IP</text><text class="v">{{ item.ipAddress ?? '-' }}</text></view>
          <view class="row"><text class="k">目标 ID</text><text class="v">{{ item.targetId ?? '-' }}</text></view>
          <view class="row"><text class="k">错误信息</text><text class="v">{{ item.errorMsg || '-' }}</text></view>
        </view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { OperationLog, OperationLogQueryRequest } from '@/api/generated'
import { listOperationLogByPage } from '@/api/modules/operationLog'
import DateTimePicker from '@/components/DateTimePicker.vue'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import {operationTypeText, stripEmptyParams, showTip} from '@/utils/format'

const operationTypeLabels = ['全部类型', '新增', '更新', '删除', '登录', '登出', '导出', '审核']
const TYPE_VALUES: Array<string | undefined> = [undefined, 'CREATE', 'UPDATE', 'DELETE', 'LOGIN', 'LOGOUT', 'EXPORT', 'AUDIT']
const statusLabels = ['全部状态', '成功', '失败']
const STATUS_VALUES: Array<number | undefined> = [undefined, 1, 0]

const ready = ref(false)
const userId = ref('')
const module = ref('')
const typeIndex = ref(0)
const statusIndex = ref(0)
const keyword = ref('')
const startTime = ref('')
const endTime = ref('')
const expandedId = ref('')

function fetcher(query: OperationLogQueryRequest): Promise<PageResult<OperationLog>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as OperationLogQueryRequest
  return listOperationLogByPage(body)
}

const paged = usePagedList<OperationLogQueryRequest, OperationLog>(fetcher, {}, 10)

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

function onTypeChange(event: { detail: { value: string | number } }): void {
  typeIndex.value = Number(event.detail.value)
  onSearch()
}

function onStatusChange(event: { detail: { value: string | number } }): void {
  statusIndex.value = Number(event.detail.value)
  onSearch()
}

function onSearch(): void {
  if (startTime.value && endTime.value && startTime.value > endTime.value) {
    showTip('开始时间不能晚于结束时间')
    return
  }
  paged
    .reload({
      userId: userId.value.trim() || undefined,
      module: module.value.trim() || undefined,
      operationType: TYPE_VALUES[typeIndex.value],
      status: STATUS_VALUES[statusIndex.value],
      keyword: keyword.value.trim() || undefined,
      startTime: startTime.value || undefined,
      endTime: endTime.value || undefined,
    } as Partial<OperationLogQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function toggle(id?: string): void {
  if (!id) {
    return
  }
  expandedId.value = expandedId.value === id ? '' : id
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
.operation-log { padding: 24rpx; font-size: 28rpx; color: #333; }
.filters { display: flex; gap: 12rpx; margin-bottom: 12rpx; align-items: center; }
.kw { flex: 1; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 8rpx 16rpx; height: 56rpx; background: #fff; }
.picker { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; }
.time-label { color: #666; font-size: 26rpx; margin: 8rpx 0; }
.toolbar { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.muted { color: #999; font-size: 24rpx; margin-left: auto; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 16rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 120rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.param { font-size: 24rpx; color: #666; }
.detail { margin-top: 12rpx; padding: 16rpx; background: #fff; border-radius: 8rpx; border: 1rpx solid #eee; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.badge-red { background: #fde2e2; color: #f56c6c; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.empty-sm { text-align: center; color: #999; padding: 32rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
</style>
