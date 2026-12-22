<template>
  <view class="signup-manage">
    <view v-if="!ready" class="empty">请从活动管理进入</view>

    <view v-else>
      <view class="context">
        <text class="context-title">{{ activityTitle || '活动报名管理' }}</text>
        <text class="muted">活动 ID：{{ activityId }}</text>
      </view>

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

      <view class="toolbar">
        <button size="mini" :disabled="exporting" @click="onExport">{{ exporting ? '导出中…' : '导出名单' }}</button>
        <text class="muted">共 {{ paged.total.value }} 条</text>
      </view>

      <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty">暂无报名记录</view>

      <view v-for="item in paged.list.value" :key="item.id" class="card">
        <view class="row-head">
          <text class="title">{{ item.userName ?? '-' }}（{{ item.studentNo ?? '-' }}）</text>
          <text :class="signUpStatusClass(item.status)">{{ item.statusText || signUpStatusText(item.status) }}</text>
        </view>
        <view class="row"><text class="k">学院/班级</text><text class="v">{{ item.userCollege ?? '-' }} / {{ item.userClass ?? '-' }}</text></view>
        <view class="row"><text class="k">报名时间</text><text class="v">{{ item.signUpTime ?? '-' }}</text></view>
        <view v-if="item.remark" class="row"><text class="k">报名备注</text><text class="v">{{ item.remark }}</text></view>
        <view v-if="item.auditRemark" class="row"><text class="k">审核备注</text><text class="v">{{ item.auditRemark }}</text></view>
        <view v-if="item.status === 0" class="btns">
          <button size="mini" @click="onApprove(item)">通过</button>
          <button size="mini" @click="openReject(item)">驳回</button>
        </view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>

    <view v-if="showReject" class="mask" @click="showReject = false">
      <view class="modal" @click.stop>
        <view class="modal-title">驳回报名：{{ rejectTarget?.userName ?? '' }}</view>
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
import type { SignUpQueryRequest, SignUpVO } from '@/api/generated'
import { auditSignUp, exportSignUp, listActivitySignUpVOByPage } from '@/api/modules/signUp'
import { ApiError } from '@/api/types'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import { saveExportFile } from '@/utils/export'
import {signUpStatusClass,
  signUpStatusText,
  stripEmptyParams,
  withConcurrentRetry, showTip } from '@/utils/format'

const statusLabels = ['全部状态', '待审核', '已报名', '已取消', '已签到', '爽约', '已驳回']
const STATUS_VALUES: Array<number | undefined> = [undefined, 0, 1, 2, 3, 4, 5]

const ready = ref(false)
const activityId = ref('')
const activityTitle = ref('')
const keyword = ref('')
const statusIndex = ref(0)
const exporting = ref(false)
const submitting = ref(false)
const showReject = ref(false)
const rejectTarget = ref<SignUpVO | null>(null)
const rejectRemark = ref('')

function fetcher(query: SignUpQueryRequest): Promise<PageResult<SignUpVO>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as SignUpQueryRequest
  return listActivitySignUpVOByPage(body)
}

const paged = usePagedList<SignUpQueryRequest, SignUpVO>(fetcher, { activityId: '' }, 10)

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
  try {
    activityTitle.value = rawTitle ? decodeURIComponent(rawTitle) : ''
  } catch {
    activityTitle.value = rawTitle
  }
  ready.value = true
  paged.reload({ activityId: id } as Partial<SignUpQueryRequest>).catch((err: unknown) => handleAuthError(err))
})

function onSearch(): void {
  paged.reload({ keyword: keyword.value } as Partial<SignUpQueryRequest>).catch((err: unknown) => handleAuthError(err))
}

function onStatusChange(event: { detail: { value: string | number } }): void {
  const index = Number(event.detail.value)
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<SignUpQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function onApprove(item: SignUpVO): void {
  if (!item.id) {
    return
  }
  uni.showModal({
    title: '通过报名',
    content: `确定通过「${item.userName ?? ''}」的报名吗？`,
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
    await withConcurrentRetry(() => auditSignUp({ id, approved: true }))
    successToast('已通过')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  } finally {
    submitting.value = false
  }
}

function openReject(item: SignUpVO): void {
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
    await withConcurrentRetry(() =>
      auditSignUp({ id: rejectTarget.value?.id as string, approved: false, remark }),
    )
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

async function onExport(): Promise<void> {
  if (exporting.value || !ready.value) {
    return
  }
  exporting.value = true
  try {
    const body = stripEmptyParams({
      activityId: activityId.value,
      status: STATUS_VALUES[statusIndex.value],
      keyword: keyword.value,
    }) as SignUpQueryRequest
    const res = await exportSignUp(body)
    const name = await saveExportFile(res, `activity-sign-up-${activityId.value}.xlsx`)
    uni.showToast({ icon: 'none', title: `已导出：${name}` })
  } catch (err) {
    if (err instanceof ApiError) {
      handleAuthError(err)
    } else {
      showTip(err instanceof Error ? err.message : '导出失败')
    }
  } finally {
    exporting.value = false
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
.signup-manage { padding: 24rpx; font-size: 28rpx; color: #333; }
.context { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.context-title { font-weight: bold; }
.muted { color: #999; font-size: 24rpx; }
.filters { display: flex; gap: 12rpx; margin-bottom: 16rpx; }
.kw { flex: 2; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 8rpx 16rpx; height: 56rpx; }
.picker { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; }
.toolbar { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.toolbar .muted { margin-left: auto; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 140rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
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
