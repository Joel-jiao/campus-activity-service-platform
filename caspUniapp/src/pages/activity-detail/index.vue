<template>
  <view class="casp-page detail">
    <view v-if="activity" class="card">
      <view class="row-head">
        <text class="title">{{ activity.activityTitle }}</text>
        <text v-if="activity.registered" class="badge badge-green">已报名</text>
        <text :class="statusClass(activity.status)">{{ activityStatusText(activity.status) }}</text>
      </view>
      <!-- CORE：活动详情表 25 字段（无值统一显示 -） -->
      <view class="row"><text class="k">活动名称</text><text class="v">{{ display(activity.activityTitle) }}</text></view>
      <view class="row"><text class="k">活动属性</text><text class="v">{{ display(activity.activityAttrText || creditTypeText(activity.activityAttr)) }}</text></view>
      <view class="row"><text class="k">活动大类</text><text class="v">{{ display(activity.categoryName) }}</text></view>
      <view class="row"><text class="k">发起者电话</text><text class="v">{{ display(activity.organizerPhone) }}</text></view>
      <view class="row"><text class="k">发起者学工号</text><text class="v">{{ display(activity.organizerStudentNo) }}</text></view>
      <view class="row"><text class="k">发起者姓名</text><text class="v">{{ display(activity.organizerName) }}</text></view>
      <view class="row"><text class="k">发起单位</text><text class="v">{{ display(activity.organizerUnit) }}</text></view>
      <view class="row"><text class="k">面向年级</text><text class="v">{{ display(activity.targetGrade) }}</text></view>
      <view class="row"><text class="k">面向对象</text><text class="v">{{ display(activity.targetObject) }}</text></view>
      <view class="row"><text class="k">是否为社团活动</text><text class="v">{{ clubText(activity.isClubActivity) }}</text></view>
      <view class="row"><text class="k">活动申请开始时间</text><text class="v">{{ display(activity.signUpStartTime) }}</text></view>
      <view class="row"><text class="k">活动申请结束时间</text><text class="v">{{ display(activity.signUpEndTime) }}</text></view>
      <view class="row">
        <text class="k">招募人数</text>
        <text class="v">{{ display(activity.maxParticipants) }}（已报 {{ activity.currentParticipants ?? 0 }}，余 {{ activity.remainingParticipants ?? '-' }}）</text>
        <text class="credit">学分 {{ activity.credit ?? 0 }}</text>
      </view>
      <view class="row"><text class="k">活动开始时间</text><text class="v">{{ display(activity.startTime) }}</text></view>
      <view class="row"><text class="k">活动结束时间</text><text class="v">{{ display(activity.endTime) }}</text></view>
      <view class="row"><text class="k">活动学年</text><text class="v">{{ display(activity.schoolYear) }}</text></view>
      <view class="row"><text class="k">活动学期</text><text class="v">{{ display(activity.semester) }}</text></view>
      <view class="row"><text class="k">学时</text><text class="v">{{ display(activity.studyHours) }}</text></view>
      <view class="row"><text class="k">视频链接</text><text class="v">{{ display(activity.videoLink) }}</text></view>
      <view class="row"><text class="k">面向群体</text><text class="v">{{ display(activity.targetGroup) }}</text></view>
      <view class="row"><text class="k">活动地点</text><text class="v">{{ display(activity.location) }}</text></view>
      <view class="row"><text class="k">活动介绍</text><text class="v">{{ display(activity.activityDesc) }}</text></view>
      <view class="row"><text class="k">注意事项</text><text class="v">{{ display(activity.notes) }}</text></view>
      <view class="row"><text class="k">活动图片</text><text class="v">{{ display(activity.activityImages) }}</text></view>
      <view class="row"><text class="k">申请时间</text><text class="v">{{ display(activity.applyTime) }}</text></view>
      <view class="row"><text class="k">本人是否完成活动</text><text class="v">{{ completedText }}</text></view>
    </view>
    <view v-else class="empty">{{ loading ? '加载中…' : '活动不存在' }}</view>

    <view v-if="activity" class="btns">
      <wd-button v-if="canSignUp" type="primary" size="small" @click="onSignUp">立即报名</wd-button>
      <wd-button v-if="activity.registered && canCancel" type="error" size="small" @click="onCancelSignUp">取消报名</wd-button>
      <wd-button v-if="activity.registered" type="primary" size="small" @click="goCheckIn">去签到</wd-button>
      <wd-button v-if="!canSignUp && !activity.registered" type="info" size="small" disabled>
        {{ signUpDisabledReason }}
      </wd-button>
    </view>

    <view v-if="activity" class="card">
      <view class="row-head">
        <text class="section">活动评价</text>
        <text class="muted">均分 {{ feedbackPage?.avgScore ?? '-' }} · 共 {{ feedbackPage?.totalCount ?? 0 }} 条</text>
      </view>
      <view class="dist">
        <view v-for="dist in scoreDistribution" :key="dist.score" class="dist-row">
          <text class="k">{{ dist.score }} 星</text>
          <view class="bar-wrap"><view class="bar" :style="{ width: `${dist.percent}%` }" /></view>
          <text class="v">{{ dist.count }}</text>
        </view>
      </view>
      <view v-for="item in feedbackList" :key="item.id" class="fb">
        <view class="row-head">
          <text class="fb-user">{{ item.userName ?? '-' }}</text>
          <text class="muted">{{ item.score }} 星 · {{ item.createTime ?? '' }}</text>
        </view>
        <view class="fb-content">{{ item.content }}</view>
      </view>
      <view v-if="feedbackList.length === 0" class="empty-sm">暂无评价</view>
      <wd-button type="primary" size="small" @click="showFeedbackForm = true">写评价</wd-button>
    </view>

    <wd-popup
      v-model="showFeedbackForm"
      position="center"
      closable
      :z-index="1000"
      custom-style="width: 92%; max-width: 480px; background: transparent;"
    >
      <view class="form">
        <view class="section">提交评价（评分覆盖原评价）</view>
        <view class="score-row">
          <text
            v-for="n in 5"
            :key="n"
            class="star"
            :class="{ active: n <= feedbackScore }"
            @click="feedbackScore = n"
          >★</text>
        </view>
        <wd-textarea v-model="feedbackContent" placeholder="评价内容（必填）" :maxlength="500" show-word-limit />
        <!-- 评价图片入口：images 字段格式（逗号分隔/JSON）待后端确认后接入，本轮隐藏（D-4） -->
        <view class="btns">
          <wd-button type="info" size="small" @click="showFeedbackForm = false">取消</wd-button>
          <wd-button type="primary" size="small" @click="onSubmitFeedback">提交</wd-button>
        </view>
      </view>
    </wd-popup>

    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
import type { ActivityVO, FeedbackPageVO, FeedbackVO } from '@/api/generated'
import { getActivityVO } from '@/api/modules/activity'
import { addSignUp, cancelSignUp, listMySignUpVOByPage } from '@/api/modules/signUp'
import { addFeedback, listFeedbackVOByPage } from '@/api/modules/feedback'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { errorToast, successToast } from '@/utils/notify'
import { activityStatusText, statusClass, withConcurrentRetry, creditTypeText } from '@/utils/format'

const message = useMessage()

const activityId = ref('')
const activity = ref<ActivityVO | null>(null)
const loading = ref(false)
const feedbackPage = ref<FeedbackPageVO | null>(null)
const feedbackList = ref<FeedbackVO[]>([])
const showFeedbackForm = ref(false)
const feedbackScore = ref(5)
const feedbackContent = ref('')

/** 字段空值统一显示 - */
function display(value: unknown): string {
  if (value === undefined || value === null || value === '') {
    return '-'
  }
  return String(value)
}

function clubText(value?: number): string {
  if (value === 1) {
    return '是'
  }
  if (value === 0) {
    return '否'
  }
  return '-'
}

/** 本人是否完成活动：由后端按当前登录人 sign_up.status=3 派生 */
const completedText = computed(() => {
  const completed = activity.value?.completed
  if (completed === undefined || completed === null) {
    return '-'
  }
  return completed ? '已完成' : '未完成'
})

const canSignUp = computed(() => {
  const a = activity.value
  if (!a || a.registered) {
    return false
  }
  return (a.remainingParticipants ?? 0) > 0
})

const canCancel = computed(() => {
  // 取消资格由后端按报名记录状态判定（40315 时刷新详情），前端仅按活动状态粗筛
  const status = activity.value?.status ?? -1
  return status === 1 || status === 2
})

const signUpDisabledReason = computed(() => {
  const a = activity.value
  if (!a) {
    return '不可报名'
  }
  if ((a.remainingParticipants ?? 0) <= 0) {
    return '报名人数已满'
  }
  return '当前状态不可报名'
})

const scoreDistribution = computed(() => {
  const dist = feedbackPage.value?.scoreDistribution ?? []
  const maxCount = Math.max(1, ...dist.map((d) => Number(d.count ?? 0)))
  return dist.map((d) => ({
    score: d.score ?? 0,
    count: Number(d.count ?? 0),
    percent: Math.round((Number(d.count ?? 0) / maxCount) * 100),
  }))
})

onLoad((options) => {
  // CORE D-11：详情页加载即登录守卫
  if (!requireLogin()) {
    return
  }
  const id = options && typeof options.id === 'string' ? options.id : ''
  activityId.value = id
  if (!id) {
    errorToast(new Error('缺少活动 id'))
    return
  }
  reloadDetail()
  reloadFeedback()
})

async function reloadDetail(): Promise<void> {
  loading.value = true
  try {
    activity.value = await getActivityVO(activityId.value)
  } catch (err) {
    handleAuthError(err)
  } finally {
    loading.value = false
  }
}

async function reloadFeedback(): Promise<void> {
  try {
    // 公开聚合接口（匿名可看）；activityId 必填
    feedbackPage.value = await listFeedbackVOByPage({ activityId: activityId.value, current: 1, pageSize: 10 })
    feedbackList.value = feedbackPage.value.records ?? []
  } catch (err) {
    handleAuthError(err)
  }
}

async function onSignUp(): Promise<void> {
  if (!requireLogin()) {
    return
  }
  try {
    await withConcurrentRetry(() => addSignUp({ activityId: activityId.value }))
    successToast('报名成功')
    reloadDetail()
  } catch (err) {
    // 40312/40313/40314：toast（后端 message）+ 刷新详情对齐状态（D-5）
    handleAuthError(err)
    reloadDetail()
  }
}

function onCancelSignUp(): void {
  if (!requireLogin()) {
    return
  }
  message
    .confirm({ title: '取消报名', msg: '确定取消该活动的报名吗？', zIndex: 1000 })
    .then((res) => {
      if (res.action === 'confirm') {
        doCancel()
      }
    })
    .catch(() => undefined)
}

async function doCancel(): Promise<void> {
  try {
    // /cancel 严格按报名记录 id 操作（非活动 id）：先查本人该活动最新一条报名记录
    const page = await listMySignUpVOByPage({ activityId: activityId.value, current: 1, pageSize: 10 })
    const record = (page.records ?? []).find((item) => item.status === 0 || item.status === 1)
    if (!record?.id) {
      errorToast(new Error('未找到可取消的报名记录，请刷新后重试'))
      reloadDetail()
      return
    }
    await withConcurrentRetry(() => cancelSignUp({ id: record.id }))
    successToast('已取消报名')
    reloadDetail()
  } catch (err) {
    // 40311/40315：toast + 局部刷新（D-5）
    handleAuthError(err)
    reloadDetail()
  }
}

function goCheckIn(): void {
  if (!requireLogin()) {
    return
  }
  uni.navigateTo({ url: `/pages/checkin/index?activityId=${activityId.value}` })
}

async function onSubmitFeedback(): Promise<void> {
  if (!requireLogin()) {
    return
  }
  if (!feedbackContent.value.trim()) {
    errorToast(new Error('请填写评价内容'))
    return
  }
  try {
    // images 格式待确认，本轮提交空串（D-4）；覆写时后端返回原 id，前端不区分
    await withConcurrentRetry(() =>
      addFeedback({ activityId: activityId.value, score: feedbackScore.value, content: feedbackContent.value.trim(), images: '' }),
    )
    successToast('评价成功')
    showFeedbackForm.value = false
    feedbackContent.value = ''
    feedbackScore.value = 5
    reloadFeedback()
  } catch (err) {
    // 40318（活动未结束）/40319：toast（D-5）
    handleAuthError(err)
  }
}
</script>

