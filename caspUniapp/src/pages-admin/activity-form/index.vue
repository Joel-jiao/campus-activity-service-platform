<template>
  <view class="activity-form">
    <view v-if="loading" class="empty">加载中…</view>

    <view v-else class="form">
      <view v-if="locked" class="notice">进行中/已结束/已取消状态关键信息不可修改（时间窗、人数上限、分类、学分）</view>
      <view v-if="editStatus === 4" class="notice notice-orange">当前活动已驳回，重新提交后将进入待审核</view>

      <view class="field">
        <text class="label">活动标题 *</text>
        <input v-model="form.activityTitle" class="input" maxlength="256" placeholder="活动标题（必填，≤256）" />
      </view>
      <view class="field">
        <text class="label">活动简介</text>
        <textarea v-model="form.activityDesc" class="textarea" maxlength="5000" placeholder="活动简介（≤5000）" />
      </view>
      <view class="field">
        <text class="label">活动分类 *</text>
        <picker :range="categoryNames" :value="categoryIndex" :disabled="locked" @change="onCategoryChange">
          <view class="input" :class="{ disabled: locked }">{{ categoryLabel }}</view>
        </picker>
      </view>
      <view class="field">
        <text class="label">封面图地址</text>
        <input v-model="form.coverImage" class="input" maxlength="512" placeholder="封面图 URL（≤512，暂不接上传）" />
      </view>
      <view class="field">
        <text class="label">活动地点</text>
        <input v-model="form.location" class="input" maxlength="256" placeholder="活动地点（≤256）" />
      </view>
      <view class="field">
        <text class="label">人数上限</text>
        <input
          v-model="form.maxParticipants"
          class="input"
          :class="{ disabled: locked }"
          :disabled="locked"
          type="number"
          placeholder="0 表示不限名额"
        />
      </view>

      <view class="field">
        <text class="label">活动开始时间 *</text>
        <DateTimePicker v-model="form.startTime" :disabled="locked" placeholder="选择活动开始时间" />
      </view>
      <view class="field">
        <text class="label">活动结束时间 *</text>
        <DateTimePicker v-model="form.endTime" :disabled="locked" placeholder="选择活动结束时间" />
      </view>
      <view class="field">
        <text class="label">报名开始时间</text>
        <DateTimePicker v-model="form.signUpStartTime" :disabled="locked" placeholder="可空，选择报名开始时间" />
      </view>
      <view class="field">
        <text class="label">报名结束时间</text>
        <DateTimePicker v-model="form.signUpEndTime" :disabled="locked" placeholder="可空，选择报名结束时间" />
      </view>

      <view class="field">
        <text class="label">学分</text>
        <input
          v-model="form.credit"
          class="input"
          :class="{ disabled: locked }"
          :disabled="locked"
          type="digit"
          placeholder="0~99.99，最多两位小数"
        />
      </view>
      <view class="field switch-row">
        <text class="label">报名需审核</text>
        <switch :checked="form.needAudit === 1" :disabled="locked" @change="onNeedAuditChange" />
        <text class="switch-text">{{ form.needAudit === 1 ? '需审核' : '直接报名' }}</text>
      </view>

      <button class="submit" :disabled="submitting" @click="onSubmit">
        {{ submitting ? '提交中…' : activityId ? '保存修改' : '新增活动' }}
      </button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import type { ActivityAddRequest, ActivityVO } from '@/api/generated'
import { addActivity, editActivity, getActivityVO } from '@/api/modules/activity'
import { listCategory } from '@/api/modules/activityCategory'
import DateTimePicker from '@/components/DateTimePicker.vue'
import { handleAuthError, requireLogin } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {withConcurrentRetry, showTip} from '@/utils/format'

const activityId = ref('')
const loading = ref(false)
const submitting = ref(false)
const editStatus = ref<number | undefined>(undefined)
const categories = ref<Array<{ id?: string; categoryName?: string }>>([])

const form = reactive({
  activityTitle: '',
  activityDesc: '',
  categoryId: '',
  coverImage: '',
  location: '',
  maxParticipants: '',
  signUpStartTime: '',
  signUpEndTime: '',
  startTime: '',
  endTime: '',
  credit: '',
  needAudit: 0,
})

/** 进行中(2)/已结束(3)/已取消(5) 锁定 7 个受限字段 */
const locked = computed(() => {
  const status = editStatus.value
  return status === 2 || status === 3 || status === 5
})

const categoryNames = computed(() => categories.value.map((c) => c.categoryName ?? '-'))
const categoryIndex = computed(() => {
  const idx = categories.value.findIndex((c) => c.id === form.categoryId)
  return idx >= 0 ? idx : 0
})
const categoryLabel = computed(() => {
  const hit = categories.value.find((c) => c.id === form.categoryId)
  return hit?.categoryName ?? '请选择活动分类'
})

onLoad(async (options) => {
  if (!requireLogin()) {
    return
  }
  const id = options && typeof options.id === 'string' ? options.id : ''
  activityId.value = id
  loading.value = true
  try {
    const list = await listCategory()
    categories.value = [...list]
    if (id) {
      const vo = await getActivityVO(id)
      fillForm(vo)
      editStatus.value = vo.status
      if (vo.categoryId && !categories.value.some((c) => c.id === vo.categoryId)) {
        categories.value = [
          { id: vo.categoryId, categoryName: `${vo.categoryName ?? '当前分类'}（已停用）` },
          ...categories.value,
        ]
      }
    }
  } catch (err) {
    handleAuthError(err)
  } finally {
    loading.value = false
  }
})

function fillForm(vo: ActivityVO): void {
  form.activityTitle = vo.activityTitle ?? ''
  form.activityDesc = vo.activityDesc ?? ''
  form.categoryId = vo.categoryId ?? ''
  form.coverImage = vo.coverImage ?? ''
  form.location = vo.location ?? ''
  form.maxParticipants = String(vo.maxParticipants ?? 0)
  form.signUpStartTime = vo.signUpStartTime ?? ''
  form.signUpEndTime = vo.signUpEndTime ?? ''
  form.startTime = vo.startTime ?? ''
  form.endTime = vo.endTime ?? ''
  form.credit = String(vo.credit ?? 0)
  form.needAudit = vo.needAudit === 1 ? 1 : 0
}

function onCategoryChange(event: { detail: { value: string | number } }): void {
  if (locked.value) {
    return
  }
  const index = Number(event.detail.value)
  form.categoryId = categories.value[index]?.id ?? ''
}

function onNeedAuditChange(event: Event): void {
  if (locked.value) {
    return
  }
  const detail = (event as unknown as { detail?: { value?: boolean } }).detail
  form.needAudit = detail?.value ? 1 : 0
}

function validate(): string {
  const title = form.activityTitle.trim()
  if (!title) {
    return '活动标题不能为空'
  }
  if (title.length > 256) {
    return '活动标题不能超过 256 个字符'
  }
  if (form.activityDesc.length > 5000) {
    return '活动简介不能超过 5000 个字符'
  }
  if (!form.categoryId) {
    return '请选择活动分类'
  }
  if (form.coverImage.length > 512) {
    return '封面图地址不能超过 512 个字符'
  }
  if (form.location.length > 256) {
    return '活动地点不能超过 256 个字符'
  }
  const maxStr = form.maxParticipants.trim()
  if (maxStr !== '' && !/^\d+$/.test(maxStr)) {
    return '人数上限必须为非负整数（0 表示不限）'
  }
  if (!form.startTime) {
    return '请选择活动开始时间'
  }
  if (!form.endTime) {
    return '请选择活动结束时间'
  }
  if (form.startTime >= form.endTime) {
    return '活动开始时间必须早于活动结束时间'
  }
  if (form.signUpStartTime && form.signUpEndTime && form.signUpStartTime >= form.signUpEndTime) {
    return '报名开始时间必须早于报名结束时间'
  }
  if (form.signUpEndTime && form.signUpEndTime > form.startTime) {
    return '报名结束时间不能晚于活动开始时间'
  }
  const creditStr = form.credit.trim()
  if (creditStr !== '') {
    if (!/^\d+(\.\d{1,2})?$/.test(creditStr)) {
      return '学分须为 0~99.99 且最多两位小数'
    }
    if (Number(creditStr) > 99.99) {
      return '学分不能超过 99.99'
    }
  }
  return ''
}

function buildBody(): ActivityAddRequest {
  const body: ActivityAddRequest = {
    activityTitle: form.activityTitle.trim(),
    activityDesc: form.activityDesc.trim(),
    categoryId: form.categoryId,
    coverImage: form.coverImage.trim(),
    location: form.location.trim(),
    maxParticipants: form.maxParticipants.trim() === '' ? 0 : Number(form.maxParticipants.trim()),
    credit: form.credit.trim() === '' ? 0 : Number(form.credit.trim()),
    needAudit: form.needAudit,
  }
  if (form.startTime) {
    body.startTime = form.startTime
  }
  if (form.endTime) {
    body.endTime = form.endTime
  }
  if (form.signUpStartTime) {
    body.signUpStartTime = form.signUpStartTime
  }
  if (form.signUpEndTime) {
    body.signUpEndTime = form.signUpEndTime
  }
  return body
}

function goBackAfterSave(): void {
  setTimeout(() => {
    const pages = getCurrentPages()
    if (pages.length > 1) {
      uni.navigateBack({ delta: 1 })
    } else {
      uni.reLaunch({ url: '/pages-admin/index/index' })
    }
  }, 600)
}

async function onSubmit(): Promise<void> {
  if (submitting.value) {
    return
  }
  const message = validate()
  if (message) {
    showTip(message)
    return
  }
  submitting.value = true
  const body = buildBody()
  try {
    if (activityId.value) {
      await withConcurrentRetry(() => editActivity({ ...body, id: activityId.value }))
      successToast('保存成功')
    } else {
      await withConcurrentRetry(() => addActivity(body))
      successToast('新增成功')
    }
    goBackAfterSave()
  } catch (err) {
    handleAuthError(err)
  } finally {
    submitting.value = false
  }
}
</script>

<style>
.activity-form { padding: 24rpx; font-size: 28rpx; color: #333; }
.form { display: flex; flex-direction: column; }
.notice { padding: 16rpx; background: #fdf6ec; color: #e6a23c; border-radius: 8rpx; margin-bottom: 16rpx; font-size: 24rpx; }
.notice-orange { background: #fdf6ec; color: #e6a23c; }
.field { margin-bottom: 16rpx; }
.label { display: block; color: #666; margin-bottom: 8rpx; font-size: 26rpx; }
.input { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; color: #333; min-height: 44rpx; }
.input.disabled { background: #f0f0f0; color: #999; }
.textarea { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; width: auto; height: 180rpx; }
.switch-row { display: flex; align-items: center; gap: 12rpx; }
.switch-text { color: #666; }
.submit { margin-top: 16rpx; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
</style>
