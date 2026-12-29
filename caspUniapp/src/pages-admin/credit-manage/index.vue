<template>
  <view class="casp-page credit-manage">
    <view class="section grant-section">
      <view class="section-title">发放学分</view>
      <view class="field">
        <text class="label">活动 *</text>
        <view class="picker picker-trigger" @click="openActivityPicker('grant')">
          <text class="picker-text" :class="{ placeholder: !grantActivityTitle }">{{ grantActivityTitle || '点击选择活动' }}</text>
        </view>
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
        <view class="picker picker-trigger" @click="openUserPicker">
          <text class="picker-text" :class="{ placeholder: !filterUserLabel }">{{ filterUserLabel || '全部用户' }}</text>
          <text v-if="filterUserId" class="picker-clear" @click.stop="clearUserFilter">清除</text>
        </view>
        <view class="picker picker-trigger" @click="openActivityPicker('filter')">
          <text class="picker-text" :class="{ placeholder: !filterActivityLabel }">{{ filterActivityLabel || '全部活动' }}</text>
          <text v-if="filterActivityId" class="picker-clear" @click.stop="clearActivityFilter">清除</text>
        </view>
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
        <view class="row"><text class="k">活动</text><text class="v">{{ item.activityTitle ?? '-' }}</text></view>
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

    <wd-popup
      v-model="showUserPicker"
      position="center"
      closable
      custom-style="width: 90vw; max-width: 560px; background: transparent; overflow: visible;"
    >
      <view class="modal picker-modal">
        <view class="modal-title">选择用户</view>
        <wd-input
          v-model="userPickerKeyword"
          class="picker-search"
          placeholder="输入姓名或学号后回车搜索"
          confirm-type="search"
          clearable
          @confirm="searchUsers"
          @clear="searchUsers"
        />
        <scroll-view scroll-y class="picker-list" lower-threshold="60" @scrolltolower="loadMoreUsers">
          <view v-if="userPickerLoading && userPickerList.length === 0" class="picker-state">加载中…</view>
          <view v-else-if="userPickerList.length === 0" class="picker-state">未找到匹配用户</view>
          <view
            v-for="item in userPickerList"
            :key="item.id"
            class="picker-item"
            :class="{ active: item.id === filterUserId }"
            @click="chooseUser(item)"
          >
            <view class="picker-item-main">
              <text class="picker-item-title">{{ item.userName || '未命名用户' }}</text>
              <text class="picker-item-sub">学号 {{ item.studentNo || '-' }} · {{ item.userCollege || '-' }} / {{ item.userClass || '-' }}</text>
            </view>
            <text v-if="item.id === filterUserId" class="picker-item-check">已选</text>
          </view>
          <view v-if="userPickerList.length > 0" class="picker-state">
            {{ userPickerLoading ? '加载中…' : userPickerFinished ? '没有更多了' : '上滑加载更多' }}
          </view>
        </scroll-view>
        <view class="btns">
          <wd-button v-if="filterUserId" type="info" size="small" @click="clearUserFilter">清除筛选</wd-button>
          <wd-button type="info" size="small" @click="showUserPicker = false">关闭</wd-button>
        </view>
      </view>
    </wd-popup>

    <wd-popup
      v-model="showActivityPicker"
      position="center"
      closable
      custom-style="width: 90vw; max-width: 560px; background: transparent; overflow: visible;"
    >
      <view class="modal picker-modal">
        <view class="modal-title">{{ activityPickerMode === 'grant' ? '选择发放学分的活动' : '筛选活动' }}</view>
        <wd-input
          v-model="activityPickerKeyword"
          class="picker-search"
          placeholder="输入活动标题后回车搜索"
          confirm-type="search"
          clearable
          @confirm="searchActivities"
          @clear="searchActivities"
        />
        <scroll-view scroll-y class="picker-list" lower-threshold="60" @scrolltolower="loadMoreActivities">
          <view v-if="activityPickerLoading && activityPickerList.length === 0" class="picker-state">加载中…</view>
          <view v-else-if="activityPickerList.length === 0" class="picker-state">未找到匹配活动</view>
          <view
            v-for="item in activityPickerList"
            :key="item.id"
            class="picker-item"
            :class="{ active: isActivitySelected(item.id) }"
            @click="chooseActivity(item)"
          >
            <view class="picker-item-main">
              <text class="picker-item-title">{{ item.title }}</text>
              <text class="picker-item-sub">{{ activityPickerSub(item) }}</text>
            </view>
            <text v-if="isActivitySelected(item.id)" class="picker-item-check">已选</text>
          </view>
          <view v-if="activityPickerList.length > 0" class="picker-state">
            {{ activityPickerLoading ? '加载中…' : activityPickerFinished ? '没有更多了' : '上滑加载更多' }}
          </view>
        </scroll-view>
        <view class="btns">
          <wd-button
            v-if="activityPickerMode === 'filter' && filterActivityId"
            type="info"
            size="small"
            @click="clearActivityFilter"
          >清除筛选</wd-button>
          <wd-button type="info" size="small" @click="showActivityPicker = false">关闭</wd-button>
        </view>
      </view>
    </wd-popup>

    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import type {
  ActivityQueryRequest,
  CreditGrantResultVO,
  CreditQueryRequest,
  CreditVO,
  UserQueryRequest,
  UserVO,
} from '@/api/generated'
import { getActivityVO, listAdminActivityByPage, listMyActivityVOByPage } from '@/api/modules/activity'
import { exportCredit, grantCredit, listCreditVOByPage } from '@/api/modules/credit'
import { listUserVOByPage } from '@/api/modules/user'
import { ApiError } from '@/api/types'
import DateTimePicker from '@/components/DateTimePicker.vue'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import { saveExportFile } from '@/utils/export'
import {
  activityStatusText,
  creditTypeText,
  creditUnit,
  stripEmptyParams,
  withConcurrentRetry,
  showTip,
} from '@/utils/format'

const creditTypeLabels = ['A类思想品德素质', 'B类科学文化素质', 'C类身体心理素质', 'D类就业创业能力', '学时']
const CREDIT_TYPE_VALUES = ['A', 'B', 'C', 'D', 'STUDY_HOURS']
const filterTypeLabels = ['全部类型', 'A类思想品德素质', 'B类科学文化素质', 'C类身体心理素质', 'D类就业创业能力', '学时']
const PICKER_PAGE_SIZE = 20

interface ActivityOption {
  id: string
  title: string
  status?: number
  startTime?: string
}

type ActivityPickerMode = 'grant' | 'filter'

const store = useUserStore()
const isAdmin = computed(() => store.state.role === 'admin')
const message = useMessage()

const grantActivityId = ref('')
const grantActivityTitle = ref('')
const creditTypeIndex = ref(0)
const overrideCredit = ref('')
const grantRemark = ref('')
const granting = ref(false)
const grantResult = ref<CreditGrantResultVO | null>(null)

const filterUserId = ref('')
const filterUserLabel = ref('')
const filterActivityId = ref('')
const filterActivityLabel = ref('')
const filterKeyword = ref('')
const filterTypeIndex = ref(0)
const acquireTimeStart = ref('')
const acquireTimeEnd = ref('')
const exporting = ref(false)

const showUserPicker = ref(false)
const userPickerKeyword = ref('')
const userPickerList = ref<UserVO[]>([])
const userPickerLoading = ref(false)
const userPickerFinished = ref(false)
const userPickerPage = ref(1)
let userPickerSeq = 0

const showActivityPicker = ref(false)
const activityPickerMode = ref<ActivityPickerMode>('grant')
const activityPickerKeyword = ref('')
const activityPickerList = ref<ActivityOption[]>([])
const activityPickerLoading = ref(false)
const activityPickerFinished = ref(false)
const activityPickerPage = ref(1)
let activityPickerSeq = 0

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
    grantActivityTitle.value = title
    filterActivityLabel.value = title
    if (!title) {
      resolveActivityTitle(id)
    }
  }
  if (isAdmin.value) {
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  }
})

async function resolveActivityTitle(id: string): Promise<void> {
  try {
    const activity = await getActivityVO(id)
    const title = activity.activityTitle ?? ''
    if (!title) {
      return
    }
    if (grantActivityId.value === id) {
      grantActivityTitle.value = title
    }
    if (filterActivityId.value === id) {
      filterActivityLabel.value = title
    }
  } catch {
    // 标题解析失败不阻塞页面，仍可通过选择器重新选择活动
  }
}

async function loadUsers(reset: boolean): Promise<void> {
  if (!reset && (userPickerLoading.value || userPickerFinished.value)) {
    return
  }
  const seq = reset ? ++userPickerSeq : userPickerSeq
  userPickerLoading.value = true
  if (reset) {
    userPickerFinished.value = false
    userPickerPage.value = 1
  }
  const page = reset ? 1 : userPickerPage.value + 1
  const keyword = userPickerKeyword.value.trim()
  const query: UserQueryRequest = { current: page, pageSize: PICKER_PAGE_SIZE }
  if (keyword) {
    if (/^\d+$/.test(keyword)) {
      query.studentNo = keyword
    } else {
      query.userName = keyword
    }
  }
  try {
    const res = await listUserVOByPage(query)
    if (seq !== userPickerSeq) {
      return
    }
    const records = res.records ?? []
    userPickerList.value = reset ? [...records] : [...userPickerList.value, ...records]
    userPickerPage.value = page
    const total = Number(res.total ?? 0)
    userPickerFinished.value = userPickerList.value.length >= total || records.length < PICKER_PAGE_SIZE
  } catch (err) {
    if (seq === userPickerSeq) {
      handleAuthError(err)
    }
  } finally {
    if (seq === userPickerSeq) {
      userPickerLoading.value = false
    }
  }
}

function openUserPicker(): void {
  userPickerKeyword.value = ''
  userPickerList.value = []
  showUserPicker.value = true
  loadUsers(true)
}

function searchUsers(): void {
  userPickerList.value = []
  loadUsers(true)
}

function loadMoreUsers(): void {
  loadUsers(false)
}

function chooseUser(user: UserVO): void {
  if (!user.id) {
    return
  }
  filterUserId.value = user.id
  const name = user.userName || '未命名用户'
  const studentNo = user.studentNo ? `（${user.studentNo}）` : ''
  filterUserLabel.value = `${name}${studentNo}`
  showUserPicker.value = false
  onSearch()
}

function clearUserFilter(): void {
  filterUserId.value = ''
  filterUserLabel.value = ''
  showUserPicker.value = false
  onSearch()
}

async function loadActivities(reset: boolean): Promise<void> {
  if (!reset && (activityPickerLoading.value || activityPickerFinished.value)) {
    return
  }
  const seq = reset ? ++activityPickerSeq : activityPickerSeq
  activityPickerLoading.value = true
  if (reset) {
    activityPickerFinished.value = false
    activityPickerPage.value = 1
  }
  const page = reset ? 1 : activityPickerPage.value + 1
  const keyword = activityPickerKeyword.value.trim()
  const query: ActivityQueryRequest = { current: page, pageSize: PICKER_PAGE_SIZE, keyword: keyword || undefined }
  try {
    const res = isAdmin.value
      ? await listAdminActivityByPage(query)
      : await listMyActivityVOByPage(query)
    if (seq !== activityPickerSeq) {
      return
    }
    const records: Array<{ id?: string; activityTitle?: string; status?: number; startTime?: string }> =
      res.records ?? []
    const mapped: ActivityOption[] = records
      .filter((item) => !!item.id)
      .map((item) => ({
        id: item.id as string,
        title: item.activityTitle || '未命名活动',
        status: item.status,
        startTime: item.startTime,
      }))
    activityPickerList.value = reset ? mapped : [...activityPickerList.value, ...mapped]
    activityPickerPage.value = page
    const total = Number(res.total ?? 0)
    activityPickerFinished.value = activityPickerList.value.length >= total || records.length < PICKER_PAGE_SIZE
  } catch (err) {
    if (seq === activityPickerSeq) {
      handleAuthError(err)
    }
  } finally {
    if (seq === activityPickerSeq) {
      activityPickerLoading.value = false
    }
  }
}

function openActivityPicker(mode: ActivityPickerMode): void {
  activityPickerMode.value = mode
  activityPickerKeyword.value = ''
  activityPickerList.value = []
  showActivityPicker.value = true
  loadActivities(true)
}

function searchActivities(): void {
  activityPickerList.value = []
  loadActivities(true)
}

function loadMoreActivities(): void {
  loadActivities(false)
}

function isActivitySelected(id: string): boolean {
  return activityPickerMode.value === 'grant' ? grantActivityId.value === id : filterActivityId.value === id
}

function activityPickerSub(item: ActivityOption): string {
  const status = activityStatusText(item.status)
  return item.startTime ? `${status} · ${item.startTime}` : status
}

function chooseActivity(item: ActivityOption): void {
  if (activityPickerMode.value === 'grant') {
    grantActivityId.value = item.id
    grantActivityTitle.value = item.title
    showActivityPicker.value = false
    return
  }
  filterActivityId.value = item.id
  filterActivityLabel.value = item.title
  showActivityPicker.value = false
  onSearch()
}

function clearActivityFilter(): void {
  filterActivityId.value = ''
  filterActivityLabel.value = ''
  showActivityPicker.value = false
  onSearch()
}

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
    showTip('请选择活动')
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
      msg: `确定为活动「${grantActivityTitle.value || activityId}」发放「${creditTypeLabel}」学分吗？`,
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

