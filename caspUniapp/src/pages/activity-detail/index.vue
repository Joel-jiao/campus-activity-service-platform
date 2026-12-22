<template>
  <view class="detail">
    <view v-if="activity" class="card">
      <view class="row-head">
        <text class="title">{{ activity.activityTitle }}</text>
        <text v-if="activity.registered" class="badge badge-green">已报名</text>
        <text :class="statusClass(activity.status)">{{ activityStatusText(activity.status) }}</text>
      </view>
      <view class="row"><text class="k">分类</text><text class="v">{{ activity.categoryName ?? '-' }}</text></view>
      <view class="row"><text class="k">发起人</text><text class="v">{{ activity.organizerName ?? '-' }}</text></view>
      <view class="row"><text class="k">地点</text><text class="v">{{ activity.location ?? '-' }}</text></view>
      <view class="row"><text class="k">报名</text><text class="v">{{ activity.signUpStartTime ?? '-' }} ~ {{ activity.signUpEndTime ?? '-' }}</text></view>
      <view class="row"><text class="k">进行</text><text class="v">{{ activity.startTime ?? '-' }} ~ {{ activity.endTime ?? '-' }}</text></view>
      <view class="row">
        <text class="k">名额</text>
        <text class="v">{{ activity.currentParticipants ?? 0 }} / {{ activity.maxParticipants ?? 0 }}（余 {{ activity.remainingParticipants ?? 0 }}）</text>
        <text class="credit">学分 {{ activity.credit ?? 0 }}</text>
      </view>
      <view class="desc">{{ activity.activityDesc ?? '' }}</view>
    </view>
    <view v-else class="empty">{{ loading ? '加载中…' : '活动不存在' }}</view>

    <view v-if="activity" class="btns">
      <button v-if="canSignUp" size="mini" @click="onSignUp">立即报名</button>
      <button v-if="activity.registered && canCancel" size="mini" @click="onCancelSignUp">取消报名</button>
      <button v-if="activity.registered" size="mini" @click="goCheckIn">去签到</button>
      <button v-if="!canSignUp && !activity.registered" size="mini" disabled>
        {{ signUpDisabledReason }}
      </button>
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
      <button size="mini" @click="showFeedbackForm = true">写评价</button>
    </view>

    <view v-if="showFeedbackForm" class="mask" @click="showFeedbackForm = false">
      <view class="form" @click.stop>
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
        <textarea v-model="feedbackContent" class="fb-input" placeholder="评价内容（必填）" maxlength="500" />
        <!-- 评价图片入口：images 字段格式（逗号分隔/JSON）待后端确认后接入，本轮隐藏（D-4） -->
        <view class="btns">
          <button size="mini" @click="showFeedbackForm = false">取消</button>
          <button size="mini" @click="onSubmitFeedback">提交</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import type { ActivityVO, FeedbackPageVO, FeedbackVO } from '@/api/generated'
import { getActivityVO } from '@/api/modules/activity'
import { addSignUp, cancelSignUp, listMySignUpVOByPage } from '@/api/modules/signUp'
import { addFeedback, listFeedbackVOByPage } from '@/api/modules/feedback'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { errorToast, successToast } from '@/utils/notify'
import { activityStatusText, statusClass, withConcurrentRetry } from '@/utils/format'

const activityId = ref('')
const activity = ref<ActivityVO | null>(null)
const loading = ref(false)
const feedbackPage = ref<FeedbackPageVO | null>(null)
const feedbackList = ref<FeedbackVO[]>([])
const showFeedbackForm = ref(false)
const feedbackScore = ref(5)
const feedbackContent = ref('')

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
  uni.showModal({
    title: '取消报名',
    content: '确定取消该活动的报名吗？',
    success: (res) => {
      if (res.confirm) {
        doCancel()
      }
    },
  })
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

<style>
.detail { padding: 24rpx; font-size: 28rpx; color: #333; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 20rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; font-size: 32rpx; }
.section { font-weight: bold; }
.muted { color: #999; font-size: 24rpx; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 96rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.credit { color: #e6a23c; }
.desc { margin-top: 12rpx; white-space: pre-wrap; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-bottom: 20rpx; }
.dist { margin-bottom: 16rpx; }
.dist-row { display: flex; align-items: center; gap: 12rpx; margin-bottom: 6rpx; }
.bar-wrap { flex: 1; height: 16rpx; background: #eee; border-radius: 8rpx; overflow: hidden; }
.bar { height: 100%; background: #e6a23c; }
.fb { border-top: 1rpx solid #eee; padding-top: 12rpx; margin-top: 12rpx; }
.fb-user { font-weight: bold; }
.fb-content { margin: 8rpx 0; white-space: pre-wrap; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.empty-sm { text-align: center; color: #999; padding: 24rpx 0; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.badge-orange { background: #faecd8; color: #e6a23c; }
.badge-gray { background: #f0f0f0; color: #999; }
.mask { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.4); display: flex; align-items: center; justify-content: center; }
.form { width: 80%; background: #fff; border-radius: 12rpx; padding: 24rpx; }
.score-row { display: flex; gap: 8rpx; margin: 16rpx 0; }
.star { font-size: 40rpx; color: #ddd; }
.star.active { color: #e6a23c; }
.fb-input { width: 100%; height: 160rpx; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx; box-sizing: border-box; margin-bottom: 16rpx; }
</style>
