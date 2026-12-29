<template>
  <view class="casp-page checkin-manage">
    <view v-if="!ready" class="empty">请从活动管理进入</view>

    <view v-else class="content">
      <view class="context">
        <text class="context-title">{{ activityTitle || '活动签到管理' }}</text>
      </view>

      <view class="section code-section">
        <view class="section-title">动态签到码</view>
        <view class="code-row">
          <text v-if="codeInfo?.code" class="code-value">{{ codeInfo.code }}</text>
          <text v-else class="muted">尚未获取</text>
          <wd-button type="primary" size="small" :disabled="codeLoading" @click="loadCode">{{ codeLoading ? '获取中…' : codeInfo?.code ? '刷新' : '获取签到码' }}</wd-button>
        </view>
        <view v-if="codeInfo?.expireTime" class="row"><text class="k">过期时间</text><text class="v">{{ codeInfo.expireTime }}</text></view>
      </view>

      <view class="section manual-section">
        <view class="section-title">手动补签（type=4）</view>
        <view class="picker picker-trigger manual-user-trigger" @click="showManualUserPicker = true">
          <text class="picker-text" :class="{ placeholder: !manualUserLabel }">{{ manualUserLabel || '点击选择被补签用户' }}</text>
          <text v-if="manualUserId" class="picker-clear" @click.stop="clearManualUser">清除</text>
        </view>
        <wd-input v-model="manualReason" :maxlength="255" placeholder="补签原因（可选，≤255）" clearable />
        <wd-button type="primary" size="small" :disabled="manualSubmitting" @click="onManualCheckIn">
          {{ manualSubmitting ? '提交中…' : '确认补签' }}
        </wd-button>
      </view>

      <view class="section records-section casp-grid">
        <view class="section-title">签到记录</view>
        <view class="filters">
          <wd-input
            v-model="keyword"
            placeholder="搜索学号/姓名"
            confirm-type="search"
            clearable
            @confirm="onSearch"
          />
          <wd-picker
            :columns="statusLabels"
            :model-value="statusLabels[statusIndex]"
            @confirm="onStatusPicked"
          />
        </view>
        <view class="filters">
          <wd-picker
            :columns="typeLabels"
            :model-value="typeLabels[typeIndex]"
            @confirm="onTypePicked"
          />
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
            <wd-button type="info" size="small" @click="openInvalid(item)">作废</wd-button>
          </view>
        </view>

        <view v-if="paged.list.value.length > 0" class="foot">
          {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
        </view>
      </view>
    </view>

    <wd-popup
      v-model="showInvalid"
      position="center"
      closable
      custom-style="width: 86vw; max-width: 520px; background: transparent; overflow: visible;"
    >
      <view class="modal">
        <view class="modal-title">作废签到：{{ invalidTarget?.userName ?? '' }}</view>
        <wd-textarea
          v-model="invalidReason"
          placeholder="作废原因（可选，≤255）"
          :maxlength="255"
          show-word-limit
        />
        <view class="btns">
          <wd-button type="info" size="small" @click="showInvalid = false">取消</wd-button>
          <wd-button type="error" size="small" :disabled="submitting" @click="doInvalid">确认作废</wd-button>
        </view>
      </view>
    </wd-popup>

    <UserPickerPopup
      v-model="showManualUserPicker"
      source="activity"
      :activity-id="activityId"
      :selected="manualUserId ? [{ id: manualUserId }] : []"
      title="选择被补签用户"
      @select="onManualUserSelected"
    />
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
import UserPickerPopup, { type PickerUser } from '@/components/UserPickerPopup.vue'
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
const manualUserLabel = ref('')
const showManualUserPicker = ref(false)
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

function onManualUserSelected(user: PickerUser): void {
  manualUserId.value = user.id
  const name = user.userName || '未命名用户'
  const studentNo = user.studentNo ? `（${user.studentNo}）` : ''
  manualUserLabel.value = `${name}${studentNo}`
}

function clearManualUser(): void {
  manualUserId.value = ''
  manualUserLabel.value = ''
}

async function onManualCheckIn(): Promise<void> {
  if (manualSubmitting.value) {
    return
  }
  const userId = manualUserId.value.trim()
  if (!userId) {
    showTip('请选择被补签用户')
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

function onStatusPicked(event: { value?: string | number }): void {
  const index = statusLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<CheckInQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function onTypePicked(event: { value?: string | number }): void {
  const index = typeLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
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

<style scoped>
.manual-user-trigger {
  margin-bottom: 10px;
}
</style>

