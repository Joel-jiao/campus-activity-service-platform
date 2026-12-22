<template>
  <view class="category-manage">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else>
      <view class="filters">
        <input v-model="filterName" class="kw" placeholder="分类名称" />
        <input v-model="filterCode" class="kw" placeholder="分类编码" />
      </view>
      <view class="filters">
        <picker :range="statusLabels" @change="onStatusChange">
          <view class="picker">{{ statusLabels[statusIndex] }}</view>
        </picker>
        <button size="mini" @click="onSearch">查询</button>
        <button size="mini" @click="openAdd">新增分类</button>
        <text class="muted">共 {{ paged.total.value }} 条</text>
      </view>

      <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty-sm">暂无分类</view>

      <view v-for="item in paged.list.value" :key="item.id" class="card">
        <view class="row-head">
          <text class="title">{{ item.categoryName ?? '-' }}</text>
          <text :class="item.status === 1 ? 'badge badge-green' : 'badge badge-gray'">{{ item.status === 1 ? '启用' : '停用' }}</text>
        </view>
        <view class="row"><text class="k">编码</text><text class="v">{{ item.categoryCode ?? '-' }}</text></view>
        <view class="row"><text class="k">排序</text><text class="v">{{ item.sort ?? 0 }}</text></view>
        <view class="row"><text class="k">创建时间</text><text class="v">{{ item.createTime ?? '-' }}</text></view>
        <view class="btns">
          <button size="mini" @click="openEdit(item)">编辑</button>
          <button size="mini" @click="onDelete(item)">删除</button>
        </view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>

    <view v-if="showForm" class="mask" @click="showForm = false">
      <view class="modal" @click.stop>
        <view class="modal-title">{{ formMode === 'add' ? '新增分类' : '编辑分类' }}</view>
        <input v-model="form.categoryName" class="input" maxlength="64" placeholder="分类名称（必填）" />
        <input v-model="form.categoryCode" class="input" maxlength="64" placeholder="分类编码（必填，全局唯一）" />
        <input v-model="form.sort" class="input" type="number" placeholder="排序（默认 0）" />
        <picker :range="formStatusLabels" @change="onFormStatusChange">
          <view class="input">状态：{{ formStatusLabels[formStatusIndex] }}</view>
        </picker>
        <view class="hint">分类编码全局唯一，分类删除后编码不可复用</view>
        <view class="btns">
          <button size="mini" @click="showForm = false">取消</button>
          <button size="mini" :disabled="submitting" @click="submitForm">{{ submitting ? '提交中…' : '确定' }}</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { ActivityCategory, CategoryQueryRequest } from '@/api/generated'
import {
  addCategory,
  deleteCategory,
  listCategoryByPage,
  updateCategory,
} from '@/api/modules/activityCategory'
import { ApiError } from '@/api/types'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {stripEmptyParams, withConcurrentRetry, showTip} from '@/utils/format'

const statusLabels = ['全部状态', '启用', '停用']
const STATUS_VALUES: Array<number | undefined> = [undefined, 1, 0]
const formStatusLabels = ['启用', '停用']
const FORM_STATUS_VALUES = [1, 0]

const ready = ref(false)
const filterName = ref('')
const filterCode = ref('')
const statusIndex = ref(0)
const showForm = ref(false)
const formMode = ref<'add' | 'edit'>('add')
const submitting = ref(false)
const form = reactive({
  id: '',
  categoryName: '',
  categoryCode: '',
  sort: '0',
  status: 1,
})

const formStatusIndex = computed(() => {
  const idx = FORM_STATUS_VALUES.findIndex((v) => v === form.status)
  return idx >= 0 ? idx : 0
})

function fetcher(query: CategoryQueryRequest): Promise<PageResult<ActivityCategory>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as CategoryQueryRequest
  return listCategoryByPage(body)
}

const paged = usePagedList<CategoryQueryRequest, ActivityCategory>(fetcher, {}, 10)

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
  paged.refresh().catch((err: unknown) => handleAuthError(err))
})

function backToPortal(): void {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack({ delta: 1 })
  } else {
    uni.reLaunch({ url: '/pages-admin/index/index' })
  }
}

function onStatusChange(event: { detail: { value: string | number } }): void {
  statusIndex.value = Number(event.detail.value)
  onSearch()
}

function onSearch(): void {
  paged
    .reload({
      categoryName: filterName.value.trim() || undefined,
      categoryCode: filterCode.value.trim() || undefined,
      status: STATUS_VALUES[statusIndex.value],
    } as Partial<CategoryQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function openAdd(): void {
  formMode.value = 'add'
  form.id = ''
  form.categoryName = ''
  form.categoryCode = ''
  form.sort = '0'
  form.status = 1
  showForm.value = true
}

function openEdit(item: ActivityCategory): void {
  formMode.value = 'edit'
  form.id = item.id ?? ''
  form.categoryName = item.categoryName ?? ''
  form.categoryCode = item.categoryCode ?? ''
  form.sort = String(item.sort ?? 0)
  form.status = item.status === 0 ? 0 : 1
  showForm.value = true
}

function onFormStatusChange(event: { detail: { value: string | number } }): void {
  form.status = FORM_STATUS_VALUES[Number(event.detail.value)] ?? 1
}

async function submitForm(): Promise<void> {
  if (submitting.value) {
    return
  }
  const name = form.categoryName.trim()
  const code = form.categoryCode.trim()
  if (!name) {
    showTip('分类名称不能为空')
    return
  }
  if (!code) {
    showTip('分类编码不能为空')
    return
  }
  const sortStr = form.sort.trim()
  if (sortStr !== '' && !/^-?\d+$/.test(sortStr)) {
    showTip('排序必须为整数')
    return
  }
  const sort = sortStr === '' ? 0 : Number(sortStr)
  submitting.value = true
  try {
    if (formMode.value === 'add') {
      await withConcurrentRetry(() =>
        addCategory({ categoryName: name, categoryCode: code, sort, status: form.status }),
      )
      successToast('新增成功')
    } else {
      await withConcurrentRetry(() =>
        updateCategory({ id: form.id, categoryName: name, categoryCode: code, sort, status: form.status }),
      )
      successToast('保存成功')
    }
    showForm.value = false
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    handleAuthError(err)
  } finally {
    submitting.value = false
  }
}

function onDelete(item: ActivityCategory): void {
  if (!item.id) {
    return
  }
  uni.showModal({
    title: '删除分类',
    content: `确定删除分类「${item.categoryName ?? ''}」吗？被活动引用时不可删除。`,
    success: (res) => {
      if (res.confirm) {
        doDelete(item.id as string)
      }
    },
  })
}

async function doDelete(id: string): Promise<void> {
  try {
    await withConcurrentRetry(() => deleteCategory({ id }))
    successToast('已删除')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    handleAuthError(err)
    if (!(err instanceof ApiError) || (err.code !== 40100 && err.code !== 40101)) {
      paged.refresh().catch((err2: unknown) => handleAuthError(err2))
    }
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
.category-manage { padding: 24rpx; font-size: 28rpx; color: #333; }
.filters { display: flex; gap: 12rpx; margin-bottom: 12rpx; align-items: center; }
.kw { flex: 1; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 8rpx 16rpx; height: 56rpx; background: #fff; }
.picker { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; }
.muted { color: #999; font-size: 24rpx; margin-left: auto; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 16rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 120rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.badge-gray { background: #f0f0f0; color: #999; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.empty-sm { text-align: center; color: #999; padding: 32rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
.mask { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.4); display: flex; align-items: center; justify-content: center; }
.modal { width: 620rpx; background: #fff; border-radius: 12rpx; padding: 24rpx; }
.modal-title { font-weight: bold; margin-bottom: 12rpx; }
.input { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; margin-bottom: 12rpx; background: #fff; }
.hint { color: #999; font-size: 24rpx; margin-bottom: 12rpx; }
</style>
