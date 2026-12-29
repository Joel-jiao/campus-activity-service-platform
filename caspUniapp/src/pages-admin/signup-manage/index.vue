<template>
  <view class="casp-page signup-manage">
    <view v-if="!ready" class="empty">请从活动管理进入</view>

    <view v-else class="content casp-grid">
      <view class="context">
        <text class="context-title">{{ activityTitle || '活动报名管理' }}</text>
      </view>

      <view class="filters">
        <view class="picker picker-trigger" @click="showUserPicker = true">
          <text class="picker-text" :class="{ placeholder: !filterUserLabel }">{{ filterUserLabel || '全部用户' }}</text>
          <text v-if="selectedUserId" class="picker-clear" @click.stop="clearFilterUser">清除</text>
        </view>
        <wd-picker
          :columns="statusLabels"
          :model-value="statusLabels[statusIndex]"
          @confirm="onStatusPicked"
        />
      </view>

      <view class="toolbar">
        <wd-button type="primary" size="small" :disabled="exporting" @click="onExport">{{ exporting ? '导出中…' : '导出名单' }}</wd-button>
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
          <wd-button type="primary" size="small" @click="onApprove(item)">通过</wd-button>
          <wd-button type="error" size="small" @click="openReject(item)">驳回</wd-button>
        </view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>

    <wd-popup
      v-model="showReject"
      position="center"
      closable
      custom-style="width: 86vw; max-width: 520px; background: transparent; overflow: visible;"
    >
      <view class="modal">
        <view class="modal-title">驳回报名：{{ rejectTarget?.userName ?? '' }}</view>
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
    <UserPickerPopup
      v-model="showUserPicker"
      source="activity"
      :activity-id="activityId"
      :selected="selectedUserId ? [{ id: selectedUserId }] : []"
      title="筛选报名用户"
      @select="onFilterUserSelected"
    />
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import type { SignUpQueryRequest, SignUpVO } from '@/api/generated'
import { auditSignUp, exportSignUp, listActivitySignUpVOByPage } from '@/api/modules/signUp'
import { ApiError } from '@/api/types'
import UserPickerPopup, { type PickerUser } from '@/components/UserPickerPopup.vue'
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

const message = useMessage()
const ready = ref(false)
const activityId = ref('')
const activityTitle = ref('')
const keyword = ref('')
const selectedUserId = ref('')
const filterUserLabel = ref('')
const showUserPicker = ref(false)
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

function onFilterUserSelected(user: PickerUser): void {
  selectedUserId.value = user.id
  keyword.value = user.studentNo || user.userName || ''
  const name = user.userName || '未命名用户'
  const studentNo = user.studentNo ? `（${user.studentNo}）` : ''
  filterUserLabel.value = `${name}${studentNo}`
  onSearch()
}

function clearFilterUser(): void {
  selectedUserId.value = ''
  filterUserLabel.value = ''
  keyword.value = ''
  onSearch()
}

function onStatusPicked(event: { value?: string | number }): void {
  const index = statusLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<SignUpQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function onApprove(item: SignUpVO): void {
  if (!item.id) {
    return
  }
  message
    .confirm({
      title: '通过报名',
      msg: `确定通过「${item.userName ?? ''}」的报名吗？`,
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

