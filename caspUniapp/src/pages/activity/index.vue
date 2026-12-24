<template>
  <view class="casp-page casp-grid activity-list">
    <view class="filters">
      <input v-model="keyword" class="kw" placeholder="搜索活动标题" confirm-type="search" @confirm="onSearch" />
      <picker :range="categoryNames" @change="onCategoryChange">
        <view class="picker">{{ categoryLabel }}</view>
      </picker>
      <picker :range="statusLabels" @change="onStatusChange">
        <view class="picker">{{ statusLabels[statusIndex] }}</view>
      </picker>
    </view>

    <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty">暂无活动</view>

    <view
      v-for="item in paged.list.value"
      :key="item.id"
      class="card"
      @click="goDetail(item.id)"
    >
      <view class="row-head">
        <text class="title">{{ item.activityTitle }}</text>
        <text v-if="item.registered" class="badge badge-green">已报名</text>
        <text :class="statusClass(item.status)">{{ activityStatusText(item.status) }}</text>
      </view>
      <view class="row"><text class="k">分类</text><text class="v">{{ item.categoryName ?? '-' }}</text></view>
      <view class="row"><text class="k">时间</text><text class="v">{{ item.startTime ?? '-' }}</text></view>
      <view class="row"><text class="k">地点</text><text class="v">{{ item.location ?? '-' }}</text></view>
      <view class="row">
        <text class="k">余位</text>
        <text class="v">{{ item.remainingParticipants ?? '-' }} / {{ item.maxParticipants ?? '-' }}</text>
        <text class="credit">学分 {{ item.credit ?? 0 }}</text>
      </view>
    </view>

    <view v-if="paged.list.value.length > 0" class="foot">
      {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import type { ActivityQueryRequest, ActivityVO } from '@/api/generated'
import { listCategory } from '@/api/modules/activityCategory'
import { listPublicActivityVOByPage } from '@/api/modules/activity'
import { usePagedList } from '@/hooks/usePagedList'
import { handleAuthError } from '@/utils/auth'
import { activityStatusText, statusClass } from '@/utils/format'

const statusLabels = ['全部状态', '待审核', '已通过', '进行中', '已结束', '已驳回', '已取消']
const STATUS_VALUES: Array<number | undefined> = [undefined, 0, 1, 2, 3, 4, 5]

const keyword = ref('')
const statusIndex = ref(0)
const categories = ref<Array<{ id?: string; categoryName?: string }>>([])
const categoryIndex = ref(0)

/** 空串/空值参数剔除后再发请求，避免后端把空串当过滤条件 */
function fetcher(query: ActivityQueryRequest): ReturnType<typeof listPublicActivityVOByPage> {
  const body: Record<string, unknown> = { ...query }
  Object.keys(body).forEach((key) => {
    const value = body[key]
    if (value === '' || value === undefined || value === null) {
      delete body[key]
    }
  })
  return listPublicActivityVOByPage(body as ActivityQueryRequest)
}

const paged = usePagedList<ActivityQueryRequest, ActivityVO>(fetcher, { keyword: '' })

const categoryNames = computed(() => ['全部分类', ...categories.value.map((c) => c.categoryName ?? '-')])
const categoryLabel = computed(() => categoryNames.value[categoryIndex.value] ?? '全部分类')

onMounted(() => {
  loadCategories()
  paged.refresh().catch((err: unknown) => handleAuthError(err))
})

// 匿名页：tab 切回时刷新列表（registered 标记随登录态变化）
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

function onSearch(): void {
  paged.reload({ keyword: keyword.value } as Partial<ActivityQueryRequest>).catch((err: unknown) => handleAuthError(err))
}

function onCategoryChange(event: { detail: { value: string | number } }): void {
  const index = Number(event.detail.value)
  categoryIndex.value = index
  const categoryId = index === 0 ? undefined : categories.value[index - 1]?.id
  paged.reload({ categoryId } as Partial<ActivityQueryRequest>).catch((err: unknown) => handleAuthError(err))
}

function onStatusChange(event: { detail: { value: string | number } }): void {
  const index = Number(event.detail.value)
  statusIndex.value = index
  paged
    .reload({ status: STATUS_VALUES[index] } as Partial<ActivityQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function goDetail(id?: string): void {
  if (!id) {
    return
  }
  uni.navigateTo({ url: `/pages/activity-detail/index?id=${id}` })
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

