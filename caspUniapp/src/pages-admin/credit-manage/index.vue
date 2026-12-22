<template>
  <view class="credit-manage">
    <view class="section">
      <view class="section-title">发放学分</view>
      <view v-if="activityTitle" class="muted">活动：{{ activityTitle }}</view>
      <view class="field">
        <text class="label">活动 ID *</text>
        <input v-model="grantActivityId" class="input" placeholder="活动 ID（必填）" />
      </view>
      <view class="field">
        <text class="label">学分类型 *</text>
        <picker :range="creditTypeLabels" @change="onCreditTypeChange">
          <view class="input">{{ creditTypeLabels[creditTypeIndex] }}</view>
        </picker>
      </view>
      <view class="field">
        <text class="label">覆盖学分</text>
        <input v-model="overrideCredit" class="input" type="digit" placeholder="可选，0~99.99 最多两位小数；空则用活动默认学分" />
      </view>
      <view class="field">
        <text class="label">备注</text>
        <input v-model="grantRemark" class="input" maxlength="512" placeholder="可选，≤512" />
      </view>
      <button size="mini" :disabled="granting" @click="onGrant">{{ granting ? '发放中…' : '确认发放' }}</button>

      <view v-if="grantResult" class="result">
        <view class="result-title">发放结果</view>
        <view class="row"><text class="k">候选人数</text><text class="v">{{ grantResult.totalCount ?? 0 }}</text></view>
        <view class="row"><text class="k">成功人数</text><text class="v">{{ grantResult.successCount ?? 0 }}</text></view>
        <view class="row"><text class="k">跳过人数</text><text class="v">{{ grantResult.skipCount ?? 0 }}</text></view>
      </view>
    </view>

    <view v-if="isAdmin" class="section">
      <view class="section-title">学分记录（管理员）</view>
      <view class="filters">
        <input v-model="filterUserId" class="kw" placeholder="用户 ID" />
        <input v-model="filterActivityId" class="kw" placeholder="活动 ID" />
      </view>
      <view class="filters">
        <input v-model="filterKeyword" class="kw" placeholder="关键字（姓名/学号/活动）" confirm-type="search" @confirm="onSearch" />
        <picker :range="filterTypeLabels" @change="onFilterTypeChange">
          <view class="picker">{{ filterTypeLabels[filterTypeIndex] }}</view>
        </picker>
      </view>
      <view class="time-label">获得时间范围</view>
      <DateTimePicker v-model="acquireTimeStart" placeholder="开始时间" />
      <DateTimePicker v-model="acquireTimeEnd" placeholder="结束时间" />
      <view class="toolbar">
        <button size="mini" @click="onSearch">查询</button>
        <button size="mini" :disabled="exporting" @click="onExport">{{ exporting ? '导出中…' : '导出记录' }}</button>
        <text class="muted total">共 {{ paged.total.value }} 条</text>
      </view>

      <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty-sm">暂无学分记录</view>

      <view v-for="item in paged.list.value" :key="item.id" class="card">
        <view class="row-head">
          <text class="title">{{ item.userName ?? '-' }}（{{ item.studentNo ?? '-' }}）</text>
          <text class="credit">{{ item.credit ?? 0 }} 分</text>
        </view>
        <view class="row"><text class="k">活动</text><text class="v">{{ item.activityTitle ?? item.activityId ?? '-' }}</text></view>
        <view class="row"><text class="k">类型</text><text class="v">{{ item.creditTypeText || creditTypeText(item.creditType) }}</text></view>
        <view class="row"><text class="k">获得时间</text><text class="v">{{ item.acquireTime ?? '-' }}</text></view>
        <view v-if="item.remark" class="row"><text class="k">备注</text><text class="v">{{ item.remark }}</text></view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { CreditGrantResultVO, CreditQueryRequest, CreditVO } from '@/api/generated'
import { exportCredit, grantCredit, listCreditVOByPage } from '@/api/modules/credit'
import { ApiError } from '@/api/types'
import DateTimePicker from '@/components/DateTimePicker.vue'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import { saveExportFile } from '@/utils/export'
import {creditTypeText, stripEmptyParams, withConcurrentRetry, showTip} from '@/utils/format'

const creditTypeLabels = ['第二课堂', '综测', '志愿时长']
const CREDIT_TYPE_VALUES = ['second_class', 'comprehensive', 'volunteer']
const filterTypeLabels = ['全部类型', '第二课堂', '综测', '志愿时长']

const store = useUserStore()
const isAdmin = computed(() => store.state.role === 'admin')

const grantActivityId = ref('')
const activityTitle = ref('')
const creditTypeIndex = ref(0)
const overrideCredit = ref('')
const grantRemark = ref('')
const granting = ref(false)
const grantResult = ref<CreditGrantResultVO | null>(null)

const filterUserId = ref('')
const filterActivityId = ref('')
const filterKeyword = ref('')
const filterTypeIndex = ref(0)
const acquireTimeStart = ref('')
const acquireTimeEnd = ref('')
const exporting = ref(false)

function fetcher(query: CreditQueryRequest): Promise<PageResult<CreditVO>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as CreditQueryRequest
  return listCreditVOByPage(body)
}

const paged = usePagedList<CreditQueryRequest, CreditVO>(fetcher, {}, 10)

onLoad(async (options) => {
  if (!requireLogin()) {
    return
  }
  if (!store.state.role) {
    await store.restore()
  }
  const id = options && typeof options.activityId === 'string' ? options.activityId : ''
  const rawTitle = options && typeof options.title === 'string' ? options.title : ''
  let title = rawTitle
  try {
    title = decodeURIComponent(rawTitle)
  } catch {
    title = rawTitle
  }
  if (id) {
    grantActivityId.value = id
    filterActivityId.value = id
  }
  if (title) {
    activityTitle.value = title
  }
  if (isAdmin.value) {
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  }
})

function onCreditTypeChange(event: { detail: { value: string | number } }): void {
  creditTypeIndex.value = Number(event.detail.value)
}

function onFilterTypeChange(event: { detail: { value: string | number } }): void {
  filterTypeIndex.value = Number(event.detail.value)
  onSearch()
}

function onGrant(): void {
  if (granting.value) {
    return
  }
  const activityId = grantActivityId.value.trim()
  if (!activityId) {
    showTip('请输入活动 ID')
    return
  }
  const overrideStr = overrideCredit.value.trim()
  if (overrideStr !== '') {
    if (!/^\d+(\.\d{1,2})?$/.test(overrideStr)) {
      showTip('覆盖学分须为 0~99.99 且最多两位小数')
      return
    }
    if (Number(overrideStr) > 99.99) {
      showTip('覆盖学分不能超过 99.99')
      return
    }
  }
  if (grantRemark.value.length > 512) {
    showTip('备注不能超过 512 个字符')
    return
  }
  const creditTypeLabel = creditTypeLabels[creditTypeIndex.value]
  uni.showModal({
    title: '发放学分',
    content: `确定为活动 ${activityId} 发放「${creditTypeLabel}」学分吗？`,
    success: (res) => {
      if (res.confirm) {
        doGrant(activityId, overrideStr)
      }
    },
  })
}

async function doGrant(activityId: string, overrideStr: string): Promise<void> {
  granting.value = true
  try {
    const result = await withConcurrentRetry(() =>
      grantCredit({
        activityId,
        creditType: CREDIT_TYPE_VALUES[creditTypeIndex.value],
        overrideCredit: overrideStr === '' ? undefined : Number(overrideStr),
        remark: grantRemark.value.trim() || undefined,
      }),
    )
    grantResult.value = result
    successToast(`发放完成：成功 ${result.successCount ?? 0} 人，跳过 ${result.skipCount ?? 0} 人`)
    if (isAdmin.value) {
      paged.refresh().catch((err: unknown) => handleAuthError(err))
    }
  } catch (err) {
    handleAuthError(err)
  } finally {
    granting.value = false
  }
}

function buildFilterBody(): CreditQueryRequest | null {
  if (acquireTimeStart.value && acquireTimeEnd.value && acquireTimeStart.value > acquireTimeEnd.value) {
    showTip('开始时间不能晚于结束时间')
    return null
  }
  return stripEmptyParams({
    userId: filterUserId.value.trim(),
    activityId: filterActivityId.value.trim(),
    keyword: filterKeyword.value.trim(),
    creditType: filterTypeIndex.value === 0 ? undefined : CREDIT_TYPE_VALUES[filterTypeIndex.value - 1],
    acquireTimeStart: acquireTimeStart.value,
    acquireTimeEnd: acquireTimeEnd.value,
  }) as CreditQueryRequest
}

function onSearch(): void {
  if (acquireTimeStart.value && acquireTimeEnd.value && acquireTimeStart.value > acquireTimeEnd.value) {
    showTip('开始时间不能晚于结束时间')
    return
  }
  paged
    .reload({
      userId: filterUserId.value.trim() || undefined,
      activityId: filterActivityId.value.trim() || undefined,
      keyword: filterKeyword.value.trim() || undefined,
      creditType: filterTypeIndex.value === 0 ? undefined : CREDIT_TYPE_VALUES[filterTypeIndex.value - 1],
      acquireTimeStart: acquireTimeStart.value || undefined,
      acquireTimeEnd: acquireTimeEnd.value || undefined,
    } as Partial<CreditQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

async function onExport(): Promise<void> {
  if (exporting.value) {
    return
  }
  const body = buildFilterBody()
  if (!body) {
    return
  }
  exporting.value = true
  try {
    const res = await exportCredit(body)
    const name = await saveExportFile(res, 'student-credit-export.xlsx')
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
    if (isAdmin.value) {
      await paged.refresh()
    }
  } catch (err) {
    handleAuthError(err)
  } finally {
    uni.stopPullDownRefresh()
  }
})

onReachBottom(() => {
  if (isAdmin.value) {
    paged.loadMore().catch((err: unknown) => handleAuthError(err))
  }
})
</script>

<style>
.credit-manage { padding: 24rpx; font-size: 28rpx; color: #333; }
.section { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.section-title { font-weight: bold; margin-bottom: 12rpx; }
.muted { color: #999; font-size: 24rpx; }
.field { margin-bottom: 12rpx; }
.label { display: block; color: #666; margin-bottom: 6rpx; font-size: 26rpx; }
.input { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; color: #333; }
.filters { display: flex; gap: 12rpx; margin-bottom: 12rpx; align-items: center; }
.kw { flex: 1; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 8rpx 16rpx; height: 56rpx; background: #fff; }
.picker { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; }
.time-label { color: #666; font-size: 26rpx; margin: 8rpx 0; }
.toolbar { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.total { margin-left: auto; }
.result { margin-top: 16rpx; padding: 16rpx; background: #fff; border-radius: 8rpx; border: 1rpx solid #eee; }
.result-title { font-weight: bold; margin-bottom: 8rpx; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 140rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.card { padding: 20rpx; background: #fff; border-radius: 8rpx; margin-bottom: 16rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.credit { color: #e6a23c; }
.empty-sm { text-align: center; color: #999; padding: 32rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
</style>
