<template>
  <view class="casp-page operation-log">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else class="content casp-grid">
      <view class="filters">
        <view class="picker picker-trigger" @click="showUserPicker = true">
          <text class="picker-text" :class="{ placeholder: !userLabel }">{{ userLabel || '全部用户' }}</text>
          <text v-if="userId" class="picker-clear" @click.stop="clearUserFilter">清除</text>
        </view>
        <wd-input v-model="module" placeholder="模块（精确匹配，≤64）" :maxlength="64" clearable />
      </view>
      <view class="filters">
        <wd-picker
          :columns="operationTypeLabels"
          :model-value="operationTypeLabels[typeIndex]"
          @confirm="onTypePicked"
        />
        <wd-picker
          :columns="statusLabels"
          :model-value="statusLabels[statusIndex]"
          @confirm="onStatusPicked"
        />
        <wd-input v-model="keyword" placeholder="关键字（描述/用户名/目标ID）" confirm-type="search" clearable @confirm="onSearch" />
      </view>
      <view class="time-label">操作时间范围</view>
      <view class="time-range">
        <DateTimePicker v-model="startTime" placeholder="开始时间" />
        <DateTimePicker v-model="endTime" placeholder="结束时间" />
      </view>
      <view class="toolbar">
        <wd-button type="primary" size="small" @click="onSearch">查询</wd-button>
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
    <UserPickerPopup
      v-model="showUserPicker"
      :selected="userId ? [{ id: userId }] : []"
      title="筛选操作用户"
      @select="onUserSelected"
    />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { OperationLog, OperationLogQueryRequest } from '@/api/generated'
import { listOperationLogByPage } from '@/api/modules/operationLog'
import UserPickerPopup, { type PickerUser } from '@/components/UserPickerPopup.vue'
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
const userLabel = ref('')
const showUserPicker = ref(false)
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
    uni.switchTab({ url: '/pages/mine/index' })
  }
}

function onTypePicked(event: { value?: string | number }): void {
  const index = operationTypeLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  typeIndex.value = index
  onSearch()
}

function onStatusPicked(event: { value?: string | number }): void {
  const index = statusLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  statusIndex.value = index
  onSearch()
}

function onUserSelected(user: PickerUser): void {
  userId.value = user.id
  const name = user.userName || '未命名用户'
  const studentNo = user.studentNo ? `（${user.studentNo}）` : ''
  userLabel.value = `${name}${studentNo}`
  onSearch()
}

function clearUserFilter(): void {
  userId.value = ''
  userLabel.value = ''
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

