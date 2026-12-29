<template>
  <wd-popup
    v-model="visible"
    position="center"
    closable
    custom-style="width: 90vw; max-width: 560px; background: transparent; overflow: visible;"
  >
    <view class="modal picker-modal">
      <view class="modal-title">{{ titleText }}</view>
      <wd-input
        v-model="keyword"
        class="picker-search"
        placeholder="输入姓名或学号后回车搜索"
        confirm-type="search"
        clearable
        @confirm="search"
        @clear="search"
      />
      <scroll-view scroll-y class="picker-list" lower-threshold="60" @scrolltolower="loadMore">
        <view v-if="loading && list.length === 0" class="picker-state">加载中…</view>
        <view v-else-if="list.length === 0" class="picker-state">未找到匹配用户</view>
        <view
          v-for="item in list"
          :key="item.id"
          class="picker-item"
          :class="{ active: isSelected(item.id) }"
          @click="onItemClick(item)"
        >
          <view class="picker-item-main">
            <text class="picker-item-title">{{ item.userName || '未命名用户' }}</text>
            <text class="picker-item-sub">{{ itemSub(item) }}</text>
          </view>
          <text v-if="isSelected(item.id)" class="picker-item-check">已选</text>
        </view>
        <view v-if="list.length > 0" class="picker-state">
          {{ loading ? '加载中…' : finished ? '没有更多了' : '上滑加载更多' }}
        </view>
      </scroll-view>
      <view class="btns">
        <text v-if="multiple" class="picker-count">已选 {{ selectedList.length }} 人</text>
        <wd-button v-if="multiple" type="info" size="small" @click="clearSelection">清空已选</wd-button>
        <wd-button v-if="multiple" type="primary" size="small" @click="onConfirm">确定</wd-button>
        <wd-button v-else type="info" size="small" @click="close">关闭</wd-button>
      </view>
    </view>
  </wd-popup>
</template>

<script lang="ts">
export interface PickerUser {
  id: string
  userName?: string
  studentNo?: string
  userCollege?: string
  userClass?: string
  statusText?: string
}
</script>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { UserQueryRequest } from '@/api/generated'
import { listActivitySignUpVOByPage } from '@/api/modules/signUp'
import { listUserVOByPage } from '@/api/modules/user'
import { handleAuthError } from '@/utils/auth'
import { showTip } from '@/utils/format'

const PICKER_PAGE_SIZE = 20

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    multiple?: boolean
    source?: 'all' | 'activity'
    activityId?: string
    selected?: PickerUser[]
    title?: string
    maxCount?: number
  }>(),
  {
    multiple: false,
    source: 'all',
    activityId: '',
    selected: () => [],
    title: '',
    maxCount: 200,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'select', user: PickerUser): void
  (e: 'confirm', users: PickerUser[]): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const titleText = computed(() => props.title || '选择用户')

const keyword = ref('')
const list = ref<PickerUser[]>([])
const loading = ref(false)
const finished = ref(false)
const page = ref(1)
const selectedList = ref<PickerUser[]>([])
let seq = 0

watch(
  () => props.modelValue,
  (open) => {
    if (!open) {
      return
    }
    keyword.value = ''
    list.value = []
    finished.value = false
    page.value = 1
    selectedList.value = props.selected.map((item) => ({ ...item }))
    load(true)
  },
)

function isSelected(id: string): boolean {
  return selectedList.value.some((item) => item.id === id)
}

function itemSub(item: PickerUser): string {
  const parts: string[] = []
  if (item.studentNo) {
    parts.push(`学号 ${item.studentNo}`)
  }
  if (item.userCollege || item.userClass) {
    parts.push(`${item.userCollege || '-'} / ${item.userClass || '-'}`)
  }
  if (item.statusText) {
    parts.push(item.statusText)
  }
  return parts.join(' · ') || '暂无更多信息'
}

async function load(reset: boolean): Promise<void> {
  if (!reset && (loading.value || finished.value)) {
    return
  }
  const requestSeq = reset ? ++seq : seq
  loading.value = true
  if (reset) {
    finished.value = false
    page.value = 1
  }
  const targetPage = reset ? 1 : page.value + 1
  const kw = keyword.value.trim()
  try {
    let mapped: PickerUser[] = []
    let total = 0
    let recordCount = 0
    if (props.source === 'activity') {
      if (!props.activityId) {
        list.value = []
        finished.value = true
        return
      }
      const res = await listActivitySignUpVOByPage({
        activityId: props.activityId,
        current: targetPage,
        pageSize: PICKER_PAGE_SIZE,
        keyword: kw || undefined,
      })
      if (requestSeq !== seq) {
        return
      }
      const records = res.records ?? []
      recordCount = records.length
      total = Number(res.total ?? 0)
      mapped = records
        .filter((item) => !!item.userId)
        .map((item) => ({
          id: item.userId as string,
          userName: item.userName,
          studentNo: item.studentNo,
          userCollege: item.userCollege,
          userClass: item.userClass,
          statusText: item.statusText,
        }))
    } else {
      const query: UserQueryRequest = { current: targetPage, pageSize: PICKER_PAGE_SIZE }
      if (kw) {
        if (/^\d+$/.test(kw)) {
          query.studentNo = kw
        } else {
          query.userName = kw
        }
      }
      const res = await listUserVOByPage(query)
      if (requestSeq !== seq) {
        return
      }
      const records = res.records ?? []
      recordCount = records.length
      total = Number(res.total ?? 0)
      mapped = records
        .filter((item) => !!item.id)
        .map((item) => ({
          id: item.id as string,
          userName: item.userName,
          studentNo: item.studentNo,
          userCollege: item.userCollege,
          userClass: item.userClass,
        }))
    }
    list.value = reset ? mapped : [...list.value, ...mapped]
    page.value = targetPage
    finished.value = list.value.length >= total || recordCount < PICKER_PAGE_SIZE
  } catch (err) {
    if (requestSeq === seq) {
      handleAuthError(err)
    }
  } finally {
    if (requestSeq === seq) {
      loading.value = false
    }
  }
}

function search(): void {
  list.value = []
  load(true)
}

function loadMore(): void {
  load(false)
}

function close(): void {
  visible.value = false
}

function onItemClick(item: PickerUser): void {
  if (!props.multiple) {
    emit('select', { ...item })
    close()
    return
  }
  if (isSelected(item.id)) {
    selectedList.value = selectedList.value.filter((u) => u.id !== item.id)
    return
  }
  if (selectedList.value.length >= props.maxCount) {
    showTip(`最多选择 ${props.maxCount} 位用户`)
    return
  }
  selectedList.value = [...selectedList.value, { ...item }]
}

function clearSelection(): void {
  selectedList.value = []
}

function onConfirm(): void {
  emit('confirm', selectedList.value.map((item) => ({ ...item })))
  close()
}
</script>
