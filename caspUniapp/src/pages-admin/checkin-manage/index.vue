<template>
  <view class="checkin-manage">
    <view v-if="!ready" class="empty">请从活动管理进入</view>

    <view v-else>
      <view class="context">
        <text class="context-title">{{ activityTitle || '活动签到管理' }}</text>
        <text class="muted">活动 ID：{{ activityId }}</text>
      </view>

      <view class="section">
        <view class="section-title">动态签到码</view>
        <view class="code-row">
          <text v-if="codeInfo?.code" class="code-value">{{ codeInfo.code }}</text>
          <text v-else class="muted">尚未获取</text>
          <button size="mini" :disabled="codeLoading" @click="loadCode">{{ codeLoading ? '获取中…' : codeInfo?.code ? '刷新' : '获取签到码' }}</button>
        </view>
        <view v-if="codeInfo?.expireTime" class="row"><text class="k">过期时间</text><text class="v">{{ codeInfo.expireTime }}</text></view>
      </view>

      <view class="section">
        <view class="section-title">手动补签（type=4）</view>
        <input v-model="manualUserId" class="input" type="number" placeholder="被补签用户 ID（必填）" />
        <input v-model="manualReason" class="input" maxlength="255" placeholder="补签原因（可选，≤255）" />
        <button size="mini" :disabled="manualSubmitting" @click="onManualCheckIn">
          {{ manualSubmitting ? '提交中…' : '确认补签' }}
        </button>
      </view>

      <view class="section">
        <view class="section-title">签到记录</view>
        <view class="filters">
          <input
            v-model="keyword"
            class="kw"
            placeholder="搜索学号/姓名"
            confirm-type="search"
            @confirm="onSearch"
          />
          <picker :range="statusLabels" @change="onStatusChange">
            <view class="picker">{{ statusLabels[statusIndex] }}</view>
          </picker>
        </view>
        <view class="filters">
          <picker :range="typeLabels" @change="onTypeChange">
            <view class="picker">{{ typeLabels[typeIndex] }}</view>
          </picker>
          <text class="muted total">共 {{ paged.total.value }} 条</text>
        </view>

        <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty-sm">暂无签到记录</view>

        <view v-for="item in paged.list.value" :key="item.id" class="card">
          <view class="row-head">
            <text class="title">{{ item.userName ?? '-' }}（{{ item.studentNo ?? '-' }}）</text>
            <text class="badge badge-green">{{ item.statusText || checkInStatusText(item.status) }}</text>
          </view>
          <view class="row"><text class="k">签到时间</text><text class="v">{{ item.checkInTime ?? '-' }}</text></view>
          <view class="row"><text class="k">签到类型</text><text class="v">{{ item.checkInTypeText || checkInTypeText(item.checkInType) }}</text></view>
          <view class="row"><text class="k">签到码</text><text class="v">{{ item.checkInCode ?? '-' }}</text></view>
          <view v-if="item.location" class="row"><text class="k">位置</text><text class="v">{{ item.location }}</text></view>
          <view v-if="item.status === 1 || item.status === 2 || item.status === 3" class="btns">
            <button size="mini" @click="openInvalid(item)">作废</button>
          </view>
        </view>

        <view v-if="paged.list.value.length > 0" class="foot">
          {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
        </view>
      </view>
    </view>

    <view v-if="showInvalid" class="mask" @click="showInvalid = false">
      <view class="modal" @click.stop>
        <view class="modal-title">作废签到：{{ invalidTarget?.userName ?? '' }}</view>
        <textarea
          v-model="invalidReason"
          class="textarea"
          maxlength="255"
          placeholder="作废原因（可选，≤255）"
        />
        <view class="btns">
          <button size="mini" @click="showInvalid = false">取消</button>
          <button size="mini" :disabled="submitting" @click="doInvalid">确认作废</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { CheckInCodeVO, CheckInQueryRequest, CheckInVO } from '@/api/generated'
import {
  getCheckInCode,
  invalidCheckIn,
  listCheckInVOByPage,
  manualCheckIn,
} from '@/api/modules/checkIn'
import { ApiError } from '@/api/types'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {checkInStatusText,
  checkInTypeText,
  stripEmptyParams,
  withConcurrentRetry, showTip } from '@/utils/format'

const statusLabels = ['全部状态', '正常', '迟到', '补签', '无效']
const STATUS_VALUES: Array<number | undefined> = [undefined, 1, 2, 3, 4]
const typeLabels = ['全部类型', '扫码', '手动', '定位', '补签']
const TYPE_VALUES: Array<number | undefined> = [undefined, 1, 2, 3, 4]

const ready = ref(false)
const activityId = ref('')
const activityTitle = ref('')
const codeInfo = ref<CheckInCodeVO | null>(null)
const codeLoading = ref(false)
const manualUserId = ref('')
const manualReason = ref('')
const manualSubmitting = ref(false)
const keyword = ref('')
const statusIndex = ref(0)
const typeIndex = ref(0)
const showInvalid = ref(false)
const invalidTarget = ref<CheckInVO | null>(null)
const invalidReason = ref('')
const submitting = ref(false)

function fetcher(query: CheckInQueryRequest): Promise<PageResult<CheckInVO>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as CheckInQueryRequest
  return listCheckInVOByPage(body)
}

const paged = usePagedList<CheckInQueryRequest, CheckInVO>(fetcher, { activityId: '' }, 10)

onLoad((options) => {
  if (!requireLogin()) {
    return
  }
  const id = options && typeof options.activityId === 'string' ? options.activityId : ''
  if (!id) {
    ready.value = false
    return
  }
  activityId.value = id
  const rawTitle = options && typeof options.title === 'string' ? options.title : ''
  let title = rawTitle
  try {
    title = decodeURIComponent(rawTitle)
  } catch {
    title = rawTitle
  }
  activityTitle.value = title
  ready.value = true
  paged.reload({ activityId: id } as Partial<CheckInQueryRequest>).catch((err: unknown) => handleAuthError(err))
})

async function loadCode(): Promise<void> {
  if (codeLoading.value || !ready.value) {
    return
  }
  codeLoading.value = true
  try {
    codeInfo.value = await getCheckInCode(activityId.value)
  } catch (err) {
    handleAuthError(err)
  } finally {
    codeLoading.value = false
  }
}

async function onManualCheckIn(): Promise<void> {
  if (manualSubmitting.value) {
    return
  }
  const userId = manualUserId.value.trim()
  if (!userId) {
    showTip('请输入被补签用户 ID')
    return
  }
  if (!/^\d+$/.test(userId)) {
    showTip('用户 ID 必须为纯数字')
    return
  }
  const reason = manualReason.value.trim()
  if (reason.length > 255) {
    showTip('补签原因不能超过 255 个字符')
    return
  }
  manualSubmitting.value = true
  try {
    await withConcurrentRetry(() =>
      manualCheckIn({
        activityId: activityId.value,
        userId,
        reason: reason || undefined,
        type: 4,
      }),
    )
    successToast('补签成功')
    manualReason.value = ''
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    handleAuthError(err)
  } finally {
    manualSubmitting.value = false
  }
}

function onSearch(): void {
  paged.reload({ keyword: keyword.value } as Partial<CheckInQueryRequest>).catch((err: unknown) => handleAuthError(err))
}

function onStatusChange(event: { detail: { value: string | number } }): void {
  const index = Number(event.detail.value)
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<CheckInQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function onTypeChange(event: { detail: { value: string | number } }): void {
  const index = Number(event.detail.value)
  typeIndex.value = index
  paged
    .reload({ checkInType: TYPE_VALUES[index] } as Partial<CheckInQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function openInvalid(item: CheckInVO): void {
  invalidTarget.value = item
  invalidReason.value = ''
  showInvalid.value = true
}

async function doInvalid(): Promise<void> {
  if (submitting.value || !invalidTarget.value?.id) {
    return
  }
  const reason = invalidReason.value.trim()
  if (reason.length > 255) {
    showTip('作废原因不能超过 255 个字符')
    return
  }
  submitting.value = true
  try {
    await withConcurrentRetry(() =>
      invalidCheckIn({ id: invalidTarget.value?.id as string, reason: reason || undefined }),
    )
    successToast('已作废')
    showInvalid.value = false
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    handleAuthError(err)
    if (!(err instanceof ApiError) || (err.code !== 40100 && err.code !== 40101)) {
      paged.refresh().catch((err2: unknown) => handleAuthError(err2))
    }
  } finally {
    submitting.value = false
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
.checkin-manage { padding: 24rpx; font-size: 28rpx; color: #333; }
.context { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.context-title { font-weight: bold; }
.muted { color: #999; font-size: 24rpx; }
.section { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.section-title { font-weight: bold; margin-bottom: 12rpx; }
.code-row { display: flex; align-items: center; gap: 16rpx; margin-bottom: 12rpx; }
.code-value { font-size: 44rpx; letter-spacing: 8rpx; font-weight: bold; color: #007aff; }
.input { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; margin-bottom: 12rpx; }
.filters { display: flex; gap: 12rpx; margin-bottom: 12rpx; align-items: center; }
.kw { flex: 2; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 8rpx 16rpx; height: 56rpx; background: #fff; }
.picker { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; }
.total { margin-left: auto; }
.card { padding: 20rpx; background: #fff; border-radius: 8rpx; margin-bottom: 16rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 140rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.empty-sm { text-align: center; color: #999; padding: 32rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
.mask { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.4); display: flex; align-items: center; justify-content: center; }
.modal { width: 600rpx; background: #fff; border-radius: 12rpx; padding: 24rpx; }
.modal-title { font-weight: bold; margin-bottom: 16rpx; }
.textarea { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx; width: auto; height: 140rpx; }
</style>
