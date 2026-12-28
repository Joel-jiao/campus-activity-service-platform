<template>
  <view class="casp-page category-manage">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else class="content casp-grid">
      <view class="filters">
        <wd-input v-model="filterName" placeholder="分类名称" clearable />
        <wd-input v-model="filterCode" placeholder="分类编码" clearable />
      </view>
      <view class="filters">
        <wd-picker
          :columns="statusLabels"
          :model-value="statusLabels[statusIndex]"
          @confirm="onStatusPicked"
        />
        <wd-button type="primary" size="small" @click="onSearch">查询</wd-button>
        <wd-button type="info" size="small" @click="openAdd">新增分类</wd-button>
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
          <wd-button type="info" size="small" @click="openEdit(item)">编辑</wd-button>
          <wd-button type="error" size="small" @click="onDelete(item)">删除</wd-button>
        </view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>

    <wd-popup
      v-model="showForm"
      position="center"
      closable
      custom-style="width: 86vw; max-width: 520px; background: transparent; overflow: visible;"
    >
      <view class="modal">
        <view class="modal-title">{{ formMode === 'add' ? '新增分类' : '编辑分类' }}</view>
        <wd-input v-model="form.categoryName" :maxlength="64" placeholder="分类名称（必填）" clearable />
        <wd-input v-model="form.categoryCode" :maxlength="64" placeholder="分类编码（必填，全局唯一）" clearable />
        <wd-input v-model="form.sort" type="number" placeholder="排序（默认 0）" clearable />
        <wd-picker
          :columns="formStatusLabels"
          :model-value="formStatusLabels[formStatusIndex]"
          label="状态"
          root-portal
          @confirm="onFormStatusPicked"
        />
        <view class="hint">分类编码全局唯一，分类删除后编码不可复用</view>
        <view class="btns">
          <wd-button type="info" size="small" @click="showForm = false">取消</wd-button>
          <wd-button type="primary" size="small" :disabled="submitting" @click="submitForm">{{ submitting ? '提交中…' : '确定' }}</wd-button>
        </view>
      </view>
    </wd-popup>
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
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

const message = useMessage()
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
    uni.switchTab({ url: '/pages/mine/index' })
  }
}

function onStatusPicked(event: { value?: string | number }): void {
  const index = statusLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  statusIndex.value = index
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

function onFormStatusPicked(event: { value?: string | number }): void {
  const index = formStatusLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  form.status = FORM_STATUS_VALUES[index] ?? 1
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
  message
    .confirm({
      title: '删除分类',
      msg: `确定删除分类「${item.categoryName ?? ''}」吗？被活动引用时不可删除。`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doDelete(item.id as string)
      }
    })
    .catch(() => {})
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

