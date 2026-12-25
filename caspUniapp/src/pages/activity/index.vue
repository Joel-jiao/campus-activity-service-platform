<template>
  <view class="casp-page activity-core">
    <!-- 第一行：活动大类 / 学年 / 学期 三个下拉筛选 -->
    <view class="filter-row">
      <view class="filter-item">
        <wd-picker :columns="majorNames" :model-value="majorNames[majorIndex]" :z-index="1000" @confirm="onMajorPicked">
          <view class="filter-box">{{ majorNames[majorIndex] }}</view>
        </wd-picker>
      </view>
      <view class="filter-item">
        <wd-picker :columns="yearNames" :model-value="yearNames[yearIndex]" :z-index="1000" @confirm="onYearPicked">
          <view class="filter-box">{{ yearNames[yearIndex] }}</view>
        </wd-picker>
      </view>
      <view class="filter-item">
        <wd-picker :columns="semesterNames" :model-value="semesterNames[semesterIndex]" :z-index="1000" @confirm="onSemesterPicked">
          <view class="filter-box">{{ semesterNames[semesterIndex] }}</view>
        </wd-picker>
      </view>
    </view>

    <!-- 第二行：5 个 Tab -->
    <wd-tabs v-model="activeTab" slidable="always" @change="onTabChange">
      <wd-tab v-for="tab in tabs" :key="tab.key" :title="tab.label" />
    </wd-tabs>

    <!-- 第三行：横向滚动表格 -->
    <!-- Tab0：活动预告 -->
    <template v-if="activeTab === 0">
      <view class="table-panel">
        <CaspTable
          :columns="previewColumns"
          :rows="previewPaged.list.value"
          :empty-text="previewPaged.loading.value ? '加载中…' : '暂无活动预告'"
        >
          <template #action="{ row }">
            <view class="row-action" @click="goDetail(row.id)">
              <wd-icon name="search" size="16" />
            </view>
          </template>
        </CaspTable>
      </view>
    </template>

    <!-- Tab1：可参加活动 -->
    <template v-if="activeTab === 1">
      <view class="table-panel">
        <CaspTable
          :columns="openColumns"
          :rows="openPaged.list.value"
          :empty-text="openPaged.loading.value ? '加载中…' : '暂无可参加活动'"
        >
          <template #action="{ row }">
            <view class="row-action" @click="goDetail(row.id)">
              <wd-icon name="search" size="16" />
            </view>
          </template>
        </CaspTable>
      </view>
    </template>

    <!-- Tab2：我的活动 -->
    <template v-if="activeTab === 2">
      <view class="table-panel">
        <CaspTable
          :columns="mineColumns"
          :rows="minePaged.list.value"
          :empty-text="minePaged.loading.value ? '加载中…' : '暂无我的活动'"
        >
          <template #completed="{ row }">
            <text :class="{ 'done-text': row.completed }">{{ row.completed ? '已完成' : '未完成' }}</text>
          </template>
          <template #action="{ row }">
            <view class="row-action" @click="goDetail(row.activityId)">
              <wd-icon name="search" size="16" />
            </view>
          </template>
        </CaspTable>
      </view>
    </template>

    <!-- Tab3：综测成绩统计 -->
    <template v-if="activeTab === 3">
      <view class="table-panel">
        <CaspTable
          :columns="compColumns"
          :rows="compPaged.list.value"
          :empty-text="compPaged.loading.value ? '加载中…' : '暂无综测成绩'"
        >
          <template #totalScore="{ row }">
            <text class="total-cell">{{ display(row.totalScore) }}</text>
          </template>
        </CaspTable>
      </view>
    </template>

    <!-- Tab4：活动分数统计 -->
    <template v-if="activeTab === 4">
      <view class="table-panel">
        <CaspTable
          :columns="scoreColumns"
          :rows="scorePaged.list.value"
          :empty-text="scorePaged.loading.value ? '加载中…' : '暂无活动分数'"
        />
      </view>
    </template>

    <view v-if="activeCount > 0" class="foot">
      {{ activeLoading ? '加载中…' : activeFinished ? '没有更多了' : '上拉加载更多' }}
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import type {
  ActivityQueryRequest,
  ActivityScoreQueryRequest,
  ActivityScoreVO,
  ActivityVO,
  ComprehensiveQueryRequest,
  ComprehensiveScoreVO,
  SignUpQueryRequest,
  SignUpVO,
} from '@/api/generated'
import { listCategory } from '@/api/modules/activityCategory'
import { listPublicActivityVOByPage } from '@/api/modules/activity'
import { listMySignUpVOByPage } from '@/api/modules/signUp'
import { listMyActivityScoreByPage, listMyComprehensiveScoreByPage } from '@/api/modules/credit'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { stripEmptyParams } from '@/utils/format'
import CaspTable from '@/components/CaspTable.vue'

const tabs = [
  { key: 'preview', label: '活动预告' },
  { key: 'open', label: '可参加活动' },
  { key: 'mine', label: '我的活动' },
  { key: 'comprehensive', label: '综测成绩统计' },
  { key: 'activityScore', label: '活动分数统计' },
]

const activeTab = ref(0)

// ===== 5 个 Tab 表格列定义（CaspTable） =====
const previewColumns = [
  { prop: 'activityTitle', label: '活动名称', width: 140 },
  { prop: 'organizerUnit', label: '发起单位', width: 100 },
  { prop: 'signUpStartTime', label: '申请开始时间', width: 140 },
  { prop: 'signUpEndTime', label: '申请结束时间', width: 140 },
  { prop: 'activityAttrText', label: '活动类别', width: 110 },
  { prop: 'maxParticipants', label: '招募人数', width: 80 },
  { prop: 'organizerPhone', label: '联系电话', width: 100 },
  { prop: 'action', label: '操作', width: 60, align: 'center' as const, slot: 'action' as const },
]

const openColumns = [
  { prop: 'activityTitle', label: '活动名称', width: 140 },
  { prop: 'organizerUnit', label: '发起单位', width: 100 },
  { prop: 'signUpStartTime', label: '申请开始时间', width: 140 },
  { prop: 'signUpEndTime', label: '申请结束时间', width: 140 },
  { prop: 'categoryName', label: '活动大类', width: 90 },
  { prop: 'activityAttrText', label: '活动类别', width: 110 },
  { prop: 'maxParticipants', label: '招募人数', width: 80 },
  { prop: 'organizerPhone', label: '联系电话', width: 100 },
  { prop: 'action', label: '操作', width: 60, align: 'center' as const, slot: 'action' as const },
]

const mineColumns = [
  { prop: 'activityTitle', label: '活动名称', width: 140 },
  { prop: 'organizerUnit', label: '发起单位', width: 100 },
  { prop: 'activityStartTime', label: '活动开始时间', width: 140 },
  { prop: 'activityEndTime', label: '活动结束时间', width: 140 },
  { prop: 'activityMajorName', label: '活动大类', width: 90 },
  { prop: 'activityAttrText', label: '活动类别', width: 110 },
  { prop: 'credit', label: '积分/学时', width: 80, formatter: (row: Record<string, any>) => mineScoreText(row as SignUpVO) },
  { prop: 'completed', label: '完成状态', width: 80, slot: 'completed' as const },
  { prop: 'organizerPhone', label: '联系电话', width: 100 },
  { prop: 'action', label: '操作', width: 60, align: 'center' as const, slot: 'action' as const },
]

const compColumns = [
  { prop: 'schoolYear', label: '学年', width: 90 },
  { prop: 'semester', label: '学期', width: 80 },
  { prop: 'scoreA', label: 'A类思想品德素质(35%)', width: 120 },
  { prop: 'scoreB', label: 'B类科学文化素质(30%)', width: 120 },
  { prop: 'scoreC', label: 'C类身体心理素质(20%)', width: 120 },
  { prop: 'scoreD', label: 'D类就业创业能力(15%)', width: 120 },
  { prop: 'totalScore', label: '综测成绩', width: 100, slot: 'totalScore' as const },
]

const scoreColumns = [
  { prop: 'activityTitle', label: '活动名称', width: 140 },
  { prop: 'creditTypeText', label: '分数类别', width: 110 },
  { prop: 'score', label: '分数', width: 110 },
]

// ===== 第一行筛选：活动大类 / 学年 / 学期 =====
const categories = ref<Array<{ id?: string; categoryName?: string }>>([])
const majorIndex = ref(0)
const yearIndex = ref(0)
const semesterIndex = ref(0)
const SEMESTER_OPTIONS = ['第一学期', '第二学期']

const majorNames = computed(() => ['全部大类', ...categories.value.map((c) => c.categoryName ?? '-')])
const yearNames = computed(() => ['全部学年', ...buildSchoolYears()])
const semesterNames = computed(() => ['全部学期', ...SEMESTER_OPTIONS])

/** 当前学年按 9 月切年，起向前 5 年 */
function buildSchoolYears(): string[] {
  const now = new Date()
  const start = now.getMonth() + 1 >= 9 ? now.getFullYear() : now.getFullYear() - 1
  const years: string[] = []
  for (let i = 0; i < 6; i += 1) {
    const s = start - i
    years.push(`${s}-${s + 1}`)
  }
  return years
}

const filters = reactive<{ categoryId?: string; schoolYear?: string; semester?: string }>({})

function applyFilterState(): void {
  filters.categoryId = majorIndex.value === 0 ? undefined : categories.value[majorIndex.value - 1]?.id
  filters.schoolYear = yearIndex.value === 0 ? undefined : yearNames.value[yearIndex.value]
  filters.semester = semesterIndex.value === 0 ? undefined : SEMESTER_OPTIONS[semesterIndex.value - 1]
}

function onMajorPicked(event: { value?: string | number }): void {
  const index = majorNames.value.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  majorIndex.value = index
  applyFilterState()
  reloadActive()
}

function onYearPicked(event: { value?: string | number }): void {
  const index = yearNames.value.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  yearIndex.value = index
  applyFilterState()
  reloadActive()
}

function onSemesterPicked(event: { value?: string | number }): void {
  const index = semesterNames.value.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  semesterIndex.value = index
  applyFilterState()
  reloadActive()
}

// ===== 5 个 Tab 的分页列表 =====
function clean<T extends object>(value: T): T {
  return stripEmptyParams(value as unknown as Record<string, unknown>) as T
}

function activityFetcher(signUpState: 'PREVIEW' | 'OPEN') {
  return (query: ActivityQueryRequest): Promise<PageResult<ActivityVO>> =>
    listPublicActivityVOByPage(
      clean({
        ...query,
        signUpState,
        categoryId: filters.categoryId,
        schoolYear: filters.schoolYear,
        semester: filters.semester,
      }) as ActivityQueryRequest,
    ) as Promise<PageResult<ActivityVO>>
}

function mineFetcher(query: SignUpQueryRequest): Promise<PageResult<SignUpVO>> {
  return listMySignUpVOByPage(
    clean({
      ...query,
      categoryId: filters.categoryId,
      schoolYear: filters.schoolYear,
      semester: filters.semester,
    }) as SignUpQueryRequest,
  ) as Promise<PageResult<SignUpVO>>
}

function compFetcher(query: ComprehensiveQueryRequest): Promise<PageResult<ComprehensiveScoreVO>> {
  return listMyComprehensiveScoreByPage(
    clean({
      ...query,
      schoolYear: filters.schoolYear,
      semester: filters.semester,
    }) as ComprehensiveQueryRequest,
  ) as Promise<PageResult<ComprehensiveScoreVO>>
}

function scoreFetcher(query: ActivityScoreQueryRequest): Promise<PageResult<ActivityScoreVO>> {
  return listMyActivityScoreByPage(
    clean({
      ...query,
      schoolYear: filters.schoolYear,
      semester: filters.semester,
    }) as ActivityScoreQueryRequest,
  ) as Promise<PageResult<ActivityScoreVO>>
}

const previewPaged = usePagedList<ActivityQueryRequest, ActivityVO>(activityFetcher('PREVIEW'), {})
const openPaged = usePagedList<ActivityQueryRequest, ActivityVO>(activityFetcher('OPEN'), {})
const minePaged = usePagedList<SignUpQueryRequest, SignUpVO>(mineFetcher, {})
const compPaged = usePagedList<ComprehensiveQueryRequest, ComprehensiveScoreVO>(compFetcher, {})
const scorePaged = usePagedList<ActivityScoreQueryRequest, ActivityScoreVO>(scoreFetcher, {})

const activeCount = computed(() => {
  switch (activeTab.value) {
    case 0:
      return previewPaged.list.value.length
    case 1:
      return openPaged.list.value.length
    case 2:
      return minePaged.list.value.length
    case 3:
      return compPaged.list.value.length
    default:
      return scorePaged.list.value.length
  }
})

const activeLoading = computed(() => {
  switch (activeTab.value) {
    case 0:
      return previewPaged.loading.value
    case 1:
      return openPaged.loading.value
    case 2:
      return minePaged.loading.value
    case 3:
      return compPaged.loading.value
    default:
      return scorePaged.loading.value
  }
})

const activeFinished = computed(() => {
  switch (activeTab.value) {
    case 0:
      return previewPaged.finished.value
    case 1:
      return openPaged.finished.value
    case 2:
      return minePaged.finished.value
    case 3:
      return compPaged.finished.value
    default:
      return scorePaged.finished.value
  }
})

function reloadActive(): void {
  const task = (() => {
    switch (activeTab.value) {
      case 0:
        return previewPaged.refresh()
      case 1:
        return openPaged.refresh()
      case 2:
        return minePaged.refresh()
      case 3:
        return compPaged.refresh()
      default:
        return scorePaged.refresh()
    }
  })()
  task.catch((err: unknown) => handleAuthError(err))
}

function loadMoreActive(): void {
  const task = (() => {
    switch (activeTab.value) {
      case 0:
        return previewPaged.loadMore()
      case 1:
        return openPaged.loadMore()
      case 2:
        return minePaged.loadMore()
      case 3:
        return compPaged.loadMore()
      default:
        return scorePaged.loadMore()
    }
  })()
  task.catch((err: unknown) => handleAuthError(err))
}

function switchTab(idx: number): void {
  if (activeTab.value === idx) {
    return
  }
  activeTab.value = idx
  reloadActive()
}

function onTabChange(event: { index: number; name: number | string }): void {
  switchTab(event.index)
}

function display(value: unknown): string {
  if (value === undefined || value === null || value === '') {
    return '-'
  }
  return String(value)
}

function mineScoreText(item: SignUpVO): string {
  if (item.activityAttr === 'STUDY_HOURS') {
    return `${item.studyHours ?? 0} 学时`
  }
  return `${item.credit ?? 0} 分`
}

function goDetail(id?: string): void {
  if (!id) {
    return
  }
  uni.navigateTo({ url: `/pages/activity-detail/index?id=${id}` })
}

async function loadCategories(): Promise<void> {
  try {
    const list = await listCategory()
    categories.value = [...list]
    applyFilterState()
  } catch (err) {
    handleAuthError(err)
  }
}

// CORE D-11：启动页加载即登录守卫
requireLogin()

let firstShow = true

onLoad(() => {
  if (!requireLogin()) {
    return
  }
  loadCategories()
  reloadActive()
})

onShow(() => {
  if (!requireLogin()) {
    return
  }
  if (firstShow) {
    firstShow = false
    return
  }
  reloadActive()
})

onPullDownRefresh(async () => {
  try {
    await loadCategories()
    if (activeTab.value === 0) {
      await previewPaged.refresh()
    } else if (activeTab.value === 1) {
      await openPaged.refresh()
    } else if (activeTab.value === 2) {
      await minePaged.refresh()
    } else if (activeTab.value === 3) {
      await compPaged.refresh()
    } else {
      await scorePaged.refresh()
    }
  } catch (err) {
    handleAuthError(err)
  } finally {
    uni.stopPullDownRefresh()
  }
})

onReachBottom(() => {
  loadMoreActive()
})
</script>

<style scoped>
.activity-core {
  padding-bottom: 24rpx;
}

.filter-row {
  display: flex;
  gap: 12rpx;
  margin-bottom: 12rpx;
}

.filter-item {
  flex: 1;
  min-width: 0;
}

.filter-box {
  height: 64rpx;
  line-height: 64rpx;
  padding: 0 12rpx;
  background: #ffffff;
  border: 1rpx solid #d2d2d7;
  border-radius: 8rpx;
  font-size: 24rpx;
  color: #1d1d1f;
  text-align: center;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.table-panel {
  margin-top: 8rpx;
}

.total-cell {
  color: #0071e3;
  font-weight: 600;
}

.done-text {
  color: #67c23a;
  font-weight: 600;
}

/* 详情操作：wd-icon 放大镜 */
.row-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  margin: 0 auto;
  color: var(--casp-color-primary);
}
</style>
