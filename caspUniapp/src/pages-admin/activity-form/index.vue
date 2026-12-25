<template>
  <view class="casp-page activity-form">
    <view v-if="loading" class="empty">
      <wd-loading size="22" />
      <text>加载中…</text>
    </view>

    <view v-else class="form">
      <view v-if="locked" class="notice">进行中/已结束/已取消状态关键信息不可修改（时间窗、人数上限、分类、学分、活动属性、学年学期、学时）</view>
      <view v-if="editStatus === 4" class="notice notice-orange">当前活动已驳回，重新提交后将进入待审核</view>

      <view class="section-title">基础信息</view>
      <view class="field field-full">
        <text class="label">活动名称 *</text>
        <wd-input
          v-model="form.activityTitle"
          class="input"
          :maxlength="256"
          placeholder="活动名称（必填，≤256）"
          clearable
        />
      </view>
      <view class="field field-full">
        <text class="label">活动介绍 *</text>
        <wd-textarea
          v-model="form.activityDesc"
          class="textarea"
          :maxlength="5000"
          placeholder="活动介绍（必填，≤5000）"
          show-word-limit
        />
      </view>
      <view class="field">
        <text class="label">活动大类 *</text>
        <wd-picker
          :columns="categoryNames"
          :model-value="categoryNames[categoryIndex] ?? ''"
          :disabled="locked"
          @confirm="onCategoryPicked"
        >
          <view class="input" :class="{ disabled: locked }">{{ categoryLabel }}</view>
        </wd-picker>
      </view>
      <view class="field">
        <text class="label">活动属性（活动类别）*</text>
        <wd-picker :columns="attrLabels" :model-value="attrLabel" :disabled="locked" @confirm="onAttrPicked">
          <view class="input" :class="{ disabled: locked }">{{ attrLabel }}</view>
        </wd-picker>
      </view>
      <view class="field">
        <text class="label">活动学年 *</text>
        <wd-picker
          :columns="yearOptions"
          :model-value="yearOptions[yearIndex] ?? ''"
          :disabled="locked"
          @confirm="onYearPicked"
        >
          <view class="input" :class="{ disabled: locked }">{{ form.schoolYear || '请选择活动学年' }}</view>
        </wd-picker>
      </view>
      <view class="field">
        <text class="label">活动学期 *</text>
        <wd-picker
          :columns="semesterOptions"
          :model-value="semesterOptions[semesterIndex] ?? ''"
          :disabled="locked"
          @confirm="onSemesterPicked"
        >
          <view class="input" :class="{ disabled: locked }">{{ form.semester || '请选择活动学期' }}</view>
        </wd-picker>
      </view>
      <view class="field">
        <text class="label">学时 *</text>
        <wd-input
          v-model="form.studyHours"
          class="input"
          :disabled="locked"
          type="digit"
          placeholder="0~99.99，最多两位小数（属性为学时时须大于 0）"
          clearable
        />
      </view>
      <view class="field switch-row">
        <text class="label">是否为社团活动 *</text>
        <wd-switch :model-value="form.isClubActivity === 1" @change="onClubChange" />
        <text class="switch-text">{{ form.isClubActivity === 1 ? '是' : '否' }}</text>
      </view>
      <view class="field">
        <text class="label">发起者电话 *</text>
        <wd-input
          v-model="form.organizerPhone"
          class="input"
          :maxlength="20"
          type="number"
          placeholder="11 位手机号"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">发起者学工号 *</text>
        <wd-input
          v-model="form.organizerStudentNo"
          class="input"
          :maxlength="32"
          placeholder="发起者学工号（≤32）"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">发起单位</text>
        <wd-input
          v-model="form.organizerUnit"
          class="input"
          :maxlength="64"
          placeholder="发起单位（可空，≤64）"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">面向年级 *</text>
        <wd-input
          v-model="form.targetGrade"
          class="input"
          :maxlength="64"
          placeholder="如 2026级（≤64）"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">面向对象 *</text>
        <wd-input
          v-model="form.targetObject"
          class="input"
          :maxlength="64"
          placeholder="如 全体学生（≤64）"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">面向群体 *</text>
        <wd-input
          v-model="form.targetGroup"
          class="input"
          :maxlength="64"
          placeholder="如 在校学生（≤64）"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">活动地点 *</text>
        <wd-input
          v-model="form.location"
          class="input"
          :maxlength="256"
          placeholder="活动地点（必填，≤256）"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">招募人数 *</text>
        <wd-input
          v-model="form.maxParticipants"
          class="input"
          :disabled="locked"
          type="number"
          placeholder="必填，0 表示不限名额"
          clearable
        />
      </view>
      <view class="field">
        <text class="label">学分/积分</text>
        <wd-input
          v-model="form.credit"
          class="input"
          :disabled="locked"
          type="digit"
          placeholder="ABCD 类分值，0~99.99"
          clearable
        />
      </view>

      <view class="section-title">时间信息</view>
      <view class="field">
        <text class="label">活动申请开始时间 *</text>
        <DateTimePicker v-model="form.signUpStartTime" :disabled="locked" placeholder="必填，选择申请开始时间" />
      </view>
      <view class="field">
        <text class="label">活动申请结束时间 *</text>
        <DateTimePicker v-model="form.signUpEndTime" :disabled="locked" placeholder="必填，选择申请结束时间" />
      </view>
      <view class="field">
        <text class="label">活动开始时间 *</text>
        <DateTimePicker v-model="form.startTime" :disabled="locked" placeholder="选择活动开始时间" />
      </view>
      <view class="field">
        <text class="label">活动结束时间 *</text>
        <DateTimePicker v-model="form.endTime" :disabled="locked" placeholder="选择活动结束时间" />
      </view>
      <view class="field field-full">
        <text class="label">申请时间（只读）</text>
        <view class="input readonly">{{ applyTimeText }}</view>
      </view>

      <view class="section-title">补充信息</view>
      <view class="field">
        <text class="label">封面图地址</text>
        <wd-input
          v-model="form.coverImage"
          class="input"
          :maxlength="512"
          placeholder="封面图 URL（≤512，暂不接上传）"
          clearable
        />
      </view>
      <view class="field field-full">
        <text class="label">视频链接</text>
        <wd-input
          v-model="form.videoLink"
          class="input"
          :maxlength="512"
          placeholder="http:// 或 https:// 开头（可空，≤512）"
          clearable
        />
      </view>
      <view class="field field-full">
        <text class="label">活动图片</text>
        <wd-input
          v-model="form.activityImages"
          class="input"
          :maxlength="1024"
          placeholder="多个图片 URL 用英文逗号分隔（可空，≤1024）"
          clearable
        />
      </view>
      <view class="field field-full">
        <text class="label">注意事项</text>
        <wd-textarea
          v-model="form.notes"
          class="textarea"
          :maxlength="1024"
          placeholder="注意事项（可空，≤1024）"
          show-word-limit
        />
      </view>
      <view class="field switch-row">
        <text class="label">报名需审核</text>
        <wd-switch :model-value="form.needAudit === 1" :disabled="locked" @change="onNeedAuditChange" />
        <text class="switch-text">{{ form.needAudit === 1 ? '需审核' : '直接报名' }}</text>
      </view>

      <wd-button
        class="submit"
        type="primary"
        size="large"
        block
        :loading="submitting"
        :disabled="submitting"
        @click="onSubmit"
      >
        {{ submitting ? '提交中…' : activityId ? '保存修改' : '新增活动' }}
      </wd-button>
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
import { withConcurrentRetry, showTip } from '@/utils/format'
import { useUserStore } from '@/stores/user'

const ATTR_VALUES = ['A', 'B', 'C', 'D', 'STUDY_HOURS']
const ATTR_LABELS = ['A类思想品德素质', 'B类科学文化素质', 'C类身体心理素质', 'D类就业创业能力', '学时']
const attrLabels = ATTR_LABELS
const SEMESTER_OPTIONS = ['第一学期', '第二学期']
const semesterOptions = SEMESTER_OPTIONS
const PHONE_PATTERN = /^1[3-9]\d{9}$/
const CONTROL_CHAR_PATTERN = /[\u0000-\u001F\u007F]/

const activityId = ref('')
const loading = ref(false)
const submitting = ref(false)
const editStatus = ref<number | undefined>(undefined)
const applyTime = ref('')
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
  activityAttr: 'A',
  organizerPhone: '',
  organizerStudentNo: '',
  organizerUnit: '',
  targetGrade: '',
  targetObject: '',
  targetGroup: '',
  isClubActivity: 0,
  schoolYear: '',
  semester: '第一学期',
  studyHours: '0',
  videoLink: '',
  notes: '',
  activityImages: '',
})

/** 进行中(2)/已结束(3)/已取消(5) 锁定受限字段（原 7 项 + CORE 活动属性/学年/学期/学时） */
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
  return hit?.categoryName ?? '请选择活动大类'
})

const attrIndex = computed(() => {
  const idx = ATTR_VALUES.indexOf(form.activityAttr)
  return idx >= 0 ? idx : 0
})
const attrLabel = computed(() => ATTR_LABELS[attrIndex.value] ?? '请选择活动属性')

/** 学年选项：当前学年（9 月切年）起向前 5 年 */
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

const yearOptions = computed(() => {
  const years = buildSchoolYears()
  if (form.schoolYear && !years.includes(form.schoolYear)) {
    return [form.schoolYear, ...years]
  }
  return years
})
const yearIndex = computed(() => {
  const idx = yearOptions.value.indexOf(form.schoolYear)
  return idx >= 0 ? idx : 0
})
const semesterIndex = computed(() => {
  const idx = SEMESTER_OPTIONS.indexOf(form.semester)
  return idx >= 0 ? idx : 0
})

const applyTimeText = computed(() => {
  if (activityId.value) {
    return applyTime.value || '-'
  }
  return '提交后由系统自动写入（只读）'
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
      applyTime.value = vo.applyTime ?? ''
      if (vo.categoryId && !categories.value.some((c) => c.id === vo.categoryId)) {
        categories.value = [
          { id: vo.categoryId, categoryName: `${vo.categoryName ?? '当前分类'}（已停用）` },
          ...categories.value,
        ]
      }
    } else {
      // 新建：活动学年/发起者资料按当前登录人预填（仍可修改）
      form.schoolYear = buildSchoolYears()[0]
      const profile = useUserStore().state.profile
      form.organizerPhone = profile?.userPhone ?? ''
      form.organizerStudentNo = profile?.studentNo ?? ''
      form.organizerUnit = profile?.userCollege ?? ''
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
  form.activityAttr = vo.activityAttr || 'A'
  form.organizerPhone = vo.organizerPhone ?? ''
  form.organizerStudentNo = vo.organizerStudentNo ?? ''
  form.organizerUnit = vo.organizerUnit ?? ''
  form.targetGrade = vo.targetGrade ?? ''
  form.targetObject = vo.targetObject ?? ''
  form.targetGroup = vo.targetGroup ?? ''
  form.isClubActivity = vo.isClubActivity === 1 ? 1 : 0
  form.schoolYear = vo.schoolYear ?? buildSchoolYears()[0]
  form.semester = vo.semester || '第一学期'
  form.studyHours = String(vo.studyHours ?? 0)
  form.videoLink = vo.videoLink ?? ''
  form.notes = vo.notes ?? ''
  form.activityImages = vo.activityImages ?? ''
}

function onCategoryChange(event: { detail: { value: string | number } }): void {
  if (locked.value) {
    return
  }
  const index = Number(event.detail.value)
  form.categoryId = categories.value[index]?.id ?? ''
}

function onAttrChange(event: { detail: { value: string | number } }): void {
  if (locked.value) {
    return
  }
  form.activityAttr = ATTR_VALUES[Number(event.detail.value)] ?? 'A'
}

function onYearChange(event: { detail: { value: string | number } }): void {
  if (locked.value) {
    return
  }
  form.schoolYear = yearOptions.value[Number(event.detail.value)] ?? buildSchoolYears()[0]
}

function onSemesterChange(event: { detail: { value: string | number } }): void {
  if (locked.value) {
    return
  }
  form.semester = SEMESTER_OPTIONS[Number(event.detail.value)] ?? '第一学期'
}

function onCategoryPicked(event: { value?: string | number }): void {
  const index = categoryNames.value.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  onCategoryChange({ detail: { value: index } })
}

function onAttrPicked(event: { value?: string | number }): void {
  const index = attrLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  onAttrChange({ detail: { value: index } })
}

function onYearPicked(event: { value?: string | number }): void {
  const index = yearOptions.value.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  onYearChange({ detail: { value: index } })
}

function onSemesterPicked(event: { value?: string | number }): void {
  const index = semesterOptions.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  onSemesterChange({ detail: { value: index } })
}

function onClubChange(event: { value?: boolean }): void {
  form.isClubActivity = event.value ? 1 : 0
}

function onNeedAuditChange(event: { value?: boolean }): void {
  if (locked.value) {
    return
  }
  form.needAudit = event.value ? 1 : 0
}

function validateText(value: string, label: string, max: number, required: boolean): string {
  const trimmed = value.trim()
  if (required && !trimmed) {
    return `${label}不能为空`
  }
  if (trimmed.length > max) {
    return `${label}不能超过 ${max} 个字符`
  }
  if (CONTROL_CHAR_PATTERN.test(trimmed)) {
    return `${label}不能包含控制字符`
  }
  return ''
}

function validate(): string {
  const checks: string[] = [
    validateText(form.activityTitle, '活动标题', 256, true),
    validateText(form.activityDesc, '活动介绍', 5000, true),
    validateText(form.location, '活动地点', 256, true),
    validateText(form.organizerStudentNo, '发起者学工号', 32, true),
    validateText(form.organizerUnit, '发起单位', 64, false),
    validateText(form.targetGrade, '面向年级', 64, true),
    validateText(form.targetObject, '面向对象', 64, true),
    validateText(form.targetGroup, '面向群体', 64, true),
    validateText(form.videoLink, '视频链接', 512, false),
    validateText(form.notes, '注意事项', 1024, false),
    validateText(form.activityImages, '活动图片', 1024, false),
    validateText(form.coverImage, '封面图地址', 512, false),
  ]
  const firstMsg = checks.find((msg) => msg !== '')
  if (firstMsg) {
    return firstMsg
  }
  if (!form.categoryId) {
    return '请选择活动大类'
  }
  if (!ATTR_VALUES.includes(form.activityAttr)) {
    return '请选择活动属性'
  }
  const phone = form.organizerPhone.trim()
  if (!phone) {
    return '发起者电话不能为空'
  }
  if (!PHONE_PATTERN.test(phone)) {
    return '发起者电话格式不正确（须为 11 位手机号）'
  }
  if (!/^\d{4}-\d{4}$/.test(form.schoolYear)) {
    return '请选择活动学年'
  }
  const startYear = Number(form.schoolYear.slice(0, 4))
  const endYear = Number(form.schoolYear.slice(5, 9))
  if (endYear !== startYear + 1) {
    return '活动学年须为相邻的两个年份（如 2026-2027）'
  }
  if (!SEMESTER_OPTIONS.includes(form.semester)) {
    return '请选择活动学期'
  }
  const hoursStr = form.studyHours.trim()
  if (hoursStr === '') {
    return '学时不能为空'
  }
  if (!/^\d+(\.\d{1,2})?$/.test(hoursStr)) {
    return '学时须为 0~99.99 且最多两位小数'
  }
  if (Number(hoursStr) > 99.99) {
    return '学时不能超过 99.99'
  }
  if (form.activityAttr === 'STUDY_HOURS' && Number(hoursStr) <= 0) {
    return '活动属性为学时，学时须大于 0'
  }
  if (form.videoLink.trim() && !/^https?:\/\//.test(form.videoLink.trim())) {
    return '视频链接须以 http:// 或 https:// 开头'
  }
  const maxStr = form.maxParticipants.trim()
  if (maxStr === '') {
    return '招募人数不能为空'
  }
  if (!/^\d+$/.test(maxStr)) {
    return '招募人数必须为非负整数（0 表示不限）'
  }
  if (!form.signUpStartTime) {
    return '请选择活动申请开始时间'
  }
  if (!form.signUpEndTime) {
    return '请选择活动申请结束时间'
  }
  if (form.signUpStartTime >= form.signUpEndTime) {
    return '活动申请开始时间必须早于活动申请结束时间'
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
  if (form.signUpEndTime > form.startTime) {
    return '活动申请结束时间不能晚于活动开始时间'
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
    maxParticipants: Number(form.maxParticipants.trim()),
    credit: form.credit.trim() === '' ? 0 : Number(form.credit.trim()),
    needAudit: form.needAudit,
    activityAttr: form.activityAttr,
    organizerPhone: form.organizerPhone.trim(),
    organizerStudentNo: form.organizerStudentNo.trim(),
    organizerUnit: form.organizerUnit.trim(),
    targetGrade: form.targetGrade.trim(),
    targetObject: form.targetObject.trim(),
    targetGroup: form.targetGroup.trim(),
    isClubActivity: form.isClubActivity,
    schoolYear: form.schoolYear,
    semester: form.semester,
    studyHours: Number(form.studyHours.trim()),
  }
  if (form.videoLink.trim()) {
    body.videoLink = form.videoLink.trim()
  }
  if (form.notes.trim()) {
    body.notes = form.notes.trim()
  }
  if (form.activityImages.trim()) {
    body.activityImages = form.activityImages.trim()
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
      uni.switchTab({ url: '/pages/mine/index' })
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

<style scoped>
.section-title {
  font-size: 28rpx;
  font-weight: 600;
  color: #0071e3;
  margin: 16rpx 0 8rpx;
}

.readonly {
  color: #6e6e73;
  background: #f5f5f7;
}

.field :deep(.wd-input.input::after) {
  display: none;
}

.field :deep(.wd-picker .input::after) {
  content: '';
  flex-shrink: 0;
  width: 6px;
  height: 6px;
  margin-left: auto;
  border-right: 1.5px solid var(--casp-text-placeholder);
  border-bottom: 1.5px solid var(--casp-text-placeholder);
  transform: rotate(45deg) translateY(-2px);
}

.field :deep(.wd-textarea) {
  box-sizing: border-box;
  background: var(--casp-bg-card);
  border: 1px solid var(--casp-border-strong);
  border-radius: 12px;
}

.field :deep(.wd-textarea__inner) {
  min-height: 112px;
}

.activity-form .switch-row :deep(.wd-switch) {
  flex: 0 0 auto;
  width: var(--wot-switch-width, calc(1.8em + 4px));
}

.form :deep(.wd-button.is-primary),
.form :deep(.wd-button.is-primary:hover) {
  color: var(--casp-bg-card);
  background: var(--casp-gradient-primary);
  border-color: transparent;
  box-shadow: none;
}
</style>
