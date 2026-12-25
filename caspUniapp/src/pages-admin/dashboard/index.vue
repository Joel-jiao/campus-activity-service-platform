<template>
  <view class="casp-page dashboard">
    <view v-if="!ready" class="empty">
      <wd-loading size="22" />
      <text>加载中…</text>
    </view>

    <view v-else>
      <view class="cards">
        <view class="stat-card">
          <text class="stat-value">{{ overview?.userCount ?? '0' }}</text>
          <text class="stat-label">用户数</text>
        </view>
        <view class="stat-card">
          <text class="stat-value">{{ overview?.activityCount ?? '0' }}</text>
          <text class="stat-label">活动数</text>
        </view>
        <view class="stat-card">
          <text class="stat-value">{{ overview?.signUpCount ?? '0' }}</text>
          <text class="stat-label">报名数</text>
        </view>
        <view class="stat-card">
          <text class="stat-value">{{ totalCreditText }}</text>
          <text class="stat-label">学分总量</text>
        </view>
      </view>

      <view class="section">
        <view class="section-head">
          <text class="section-title">活动趋势</text>
          <wd-picker :columns="dayLabels" :model-value="currentDayLabel" @confirm="onDaysPicked">
            <view class="picker">近 {{ days }} 天</view>
          </wd-picker>
        </view>

        <view v-if="loading" class="empty-sm">
          <wd-loading size="18" />
          <text>加载中…</text>
        </view>
        <wd-status-tip v-else-if="trendRows.length === 0" image="" tip="暂无趋势数据" custom-class="empty-sm" />
        <view v-else class="trend">
          <view v-for="row in trendRows" :key="row.date" class="trend-row">
            <text class="date">{{ row.date }}</text>
            <view class="bars">
              <view class="bar-line">
                <view class="bar bar-activity" :style="{ width: row.activityWidth + '%' }" />
                <text class="bar-value">活动 {{ row.activityCount }}</text>
              </view>
              <view class="bar-line">
                <view class="bar bar-signup" :style="{ width: row.signUpWidth + '%' }" />
                <text class="bar-value">报名 {{ row.signUpCount }}</text>
              </view>
            </view>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import type { DashboardOverviewVO, TrendVO } from '@/api/generated'
import { getActivityTrend, getOverview } from '@/api/modules/dashboard'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'

const dayLabels = ['近 7 天', '近 14 天', '近 30 天']
const DAY_VALUES = [7, 14, 30]

const ready = ref(false)
const loading = ref(false)
const overview = ref<DashboardOverviewVO | null>(null)
const trend = ref<TrendVO[]>([])
const days = ref(7)

const totalCreditText = computed(() => Number(overview.value?.totalCredit ?? 0).toFixed(2))
const currentDayLabel = computed(() => dayLabels[DAY_VALUES.indexOf(days.value)] ?? dayLabels[0])

const trendRows = computed(() => {
  const max = trend.value.reduce((acc, item) => {
    const a = Number(item.activityCount ?? 0)
    const s = Number(item.signUpCount ?? 0)
    return Math.max(acc, a, s)
  }, 0)
  return trend.value.map((item) => {
    const a = Number(item.activityCount ?? 0)
    const s = Number(item.signUpCount ?? 0)
    return {
      date: item.date ?? '-',
      activityCount: a,
      signUpCount: s,
      activityWidth: max > 0 ? Math.round((a / max) * 100) : 0,
      signUpWidth: max > 0 ? Math.round((s / max) * 100) : 0,
    }
  })
})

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
  loadData()
})

onShow(() => {
  if (ready.value) {
    loadData()
  }
})

function backToPortal(): void {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack({ delta: 1 })
  } else {
    uni.switchTab({ url: '/pages/mine/index' })
  }
}

async function loadData(): Promise<void> {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    const [overviewRes, trendRes] = await Promise.all([getOverview(), getActivityTrend(String(days.value))])
    overview.value = overviewRes
    trend.value = trendRes
  } catch (err) {
    handleAuthError(err)
  } finally {
    loading.value = false
  }
}

function onDaysChange(event: { detail: { value: string | number } }): void {
  days.value = DAY_VALUES[Number(event.detail.value)]
  loadData()
}

function onDaysPicked(event: { value?: string | number }): void {
  const index = dayLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  onDaysChange({ detail: { value: index } })
}

onPullDownRefresh(async () => {
  try {
    if (ready.value) {
      await loadData()
    }
  } finally {
    uni.stopPullDownRefresh()
  }
})
</script>

