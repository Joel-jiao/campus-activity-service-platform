<template>
  <view class="casp-page credit-manage">
    <view class="section grant-section">
      <view class="section-title">发放学分</view>
      <view v-if="activityTitle" class="muted">活动：{{ activityTitle }}</view>
      <view class="field">
        <text class="label">活动 ID *</text>
        <wd-input v-model="grantActivityId" placeholder="活动 ID（必填）" clearable />
      </view>
      <view class="field">
        <text class="label">分值类型（须与活动属性一致）*</text>
        <wd-picker
          :columns="creditTypeLabels"
          :model-value="creditTypeLabels[creditTypeIndex]"
          @confirm="onCreditTypePicked"
        />
      </view>
      <view class="field">
        <text class="label">覆盖分值/学时</text>
        <wd-input v-model="overrideCredit" type="digit" placeholder="可选，0~99.99 最多两位小数；空则用活动默认分值/学时" clearable />
      </view>
      <view class="field">
        <text class="label">备注</text>
        <wd-input v-model="grantRemark" :maxlength="512" placeholder="可选，≤512" clearable />
      </view>
      <wd-button type="primary" size="large" block :disabled="granting" @click="onGrant">{{ granting ? '发放中…' : '确认发放' }}</wd-button>

      <view v-if="grantResult" class="result">
        <view class="result-title">发放结果</view>
        <view class="row"><text class="k">候选人数</text><text class="v">{{ grantResult.totalCount ?? 0 }}</text></view>
        <view class="row"><text class="k">成功人数</text><text class="v">{{ grantResult.successCount ?? 0 }}</text></view>
        <view class="row"><text class="k">跳过人数</text><text class="v">{{ grantResult.skipCount ?? 0 }}</text></view>
      </view>
    </view>

    <view v-if="isAdmin" class="section records-section casp-grid">
      <view class="section-title">学分记录（管理员）</view>
      <view class="filters">
        <wd-input v-model="filterUserId" placeholder="用户 ID" clearable />
        <wd-input v-model="filterActivityId" placeholder="活动 ID" clearable />
      </view>
      <view class="filters">
        <wd-input v-model="filterKeyword" placeholder="关键字（姓名/学号/活动）" confirm-type="search" clearable @confirm="onSearch" />
        <wd-picker
          :columns="filterTypeLabels"
          :model-value="filterTypeLabels[filterTypeIndex]"
          @confirm="onFilterTypePicked"
        />
      </view>
      <view class="time-label">获得时间范围</view>
      <view class="time-range">
        <DateTimePicker v-model="acquireTimeStart" placeholder="开始时间" />
        <DateTimePicker v-model="acquireTimeEnd" placeholder="结束时间" />
      </view>
      <view class="toolbar">
        <wd-button type="primary" size="small" @click="onSearch">查询</wd-button>
        <wd-button type="info" size="small" :disabled="exporting" @click="onExport">{{ exporting ? '导出中…' : '导出记录' }}</wd-button>
        <text class="muted total">共 {{ paged.total.value }} 条</text>
      </view>

      <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty-sm">暂无学分记录</view>

      <view v-for="item in paged.list.value" :key="item.id" class="card">
        <view class="row-head">
          <text class="title">{{ item.userName ?? '-' }}（{{ item.studentNo ?? '-' }}）</text>
          <text class="credit">{{ item.credit ?? 0 }} {{ creditUnit(item.creditType) }}</text>
        </view>
        <view class="row"><text class="k">活动</text><text class="v">{{ item.activityTitle ?? item.activityId ?? '-' }}</text></view>
        <view class="row"><text class="k">类型</text><text class="v">{{ item.creditTypeText || creditTypeText(item.creditType) }}</text></view>
        <view v-if="item.schoolYear || item.semester" class="row">
          <text class="k">学年学期</text><text class="v">{{ item.schoolYear ?? '-' }} {{ item.semester ?? '-' }}</text>
        </view>
        <view class="row"><text class="k">获得时间</text><text class="v">{{ item.acquireTime ?? '-' }}</text></view>
        <view v-if="item.remark" class="row"><text class="k">备注</text><text class="v">{{ item.remark }}</text></view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import type { CreditGrantResultVO, CreditQueryRequest, CreditVO } from '@/api/generated'
import { exportCredit, grantCredit, listCreditVOByPage } from '@/api/modules/credit'
import { ApiError } from '@/api/types'
import DateTimePicker from '@/components/DateTimePicker.vue'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import { saveExportFile } from '@/utils/export'
import {creditTypeText, creditUnit, stripEmptyParams, withConcurrentRetry, showTip} from '@/utils/format'

const creditTypeLabels = ['A类思想品德素质', 'B类科学文化素质', 'C类身体心理素质', 'D类就业创业能力', '学时']
const CREDIT_TYPE_VALUES = ['A', 'B', 'C', 'D', 'STUDY_HOURS']
const filterTypeLabels = ['全部类型', 'A类思想品德素质', 'B类科学文化素质', 'C类身体心理素质', 'D类就业创业能力', '学时']

const store = useUserStore()
const isAdmin = computed(() => store.state.role === 'admin')
const message = useMessage()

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

function onCreditTypePicked(event: { value?: string | number }): void {
  const index = creditTypeLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  creditTypeIndex.value = index
}

function onFilterTypePicked(event: { value?: string | number }): void {
  const index = filterTypeLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  filterTypeIndex.value = index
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
  message
    .confirm({
      title: '发放学分',
      msg: `确定为活动 ${activityId} 发放「${creditTypeLabel}」学分吗？`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doGrant(activityId, overrideStr)
      }
    })
    .catch(() => {})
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

