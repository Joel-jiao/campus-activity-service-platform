<template>
  <view class="user-manage">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else>
      <view class="filters">
        <input v-model="filterId" class="kw" placeholder="用户 ID" />
        <input v-model="filterUserName" class="kw" placeholder="用户名" />
      </view>
      <view class="filters">
        <input v-model="filterStudentNo" class="kw" placeholder="学号" />
        <picker :range="roleLabels" @change="onRoleChange">
          <view class="picker">{{ roleLabels[roleIndex] }}</view>
        </picker>
      </view>
      <view class="toolbar">
        <button size="mini" @click="onSearch">查询</button>
        <button size="mini" @click="openAdd">新增用户</button>
        <text class="muted">共 {{ paged.total.value }} 条</text>
      </view>

      <view v-if="!paged.loading.value && paged.list.value.length === 0" class="empty-sm">暂无用户</view>

      <view v-for="item in paged.list.value" :key="item.id" class="card">
        <view class="row-head">
          <text class="title">{{ item.userName || '-' }}（{{ item.id ?? '-' }}）</text>
          <text :class="isBanned(item) ? 'badge badge-red' : item.userRole === 'admin' ? 'badge badge-orange' : 'badge badge-green'">
            {{ userRoleText(item.userRole) }}
          </text>
        </view>
        <view class="row"><text class="k">学号</text><text class="v">{{ item.studentNo ?? '-' }}</text></view>
        <view class="row"><text class="k">学院/班级</text><text class="v">{{ item.userCollege ?? '-' }} / {{ item.userClass ?? '-' }}</text></view>
        <view class="row"><text class="k">手机</text><text class="v">{{ item.userPhone ?? '-' }}</text></view>
        <view class="row"><text class="k">创建时间</text><text class="v">{{ item.createTime ?? '-' }}</text></view>
        <view v-if="isReserved(item.id)" class="reserved">保留账号不可修改</view>
        <view class="btns">
          <button size="mini" :disabled="isReserved(item.id)" @click="openEdit(item)">编辑</button>
          <button
            size="mini"
            :disabled="isReserved(item.id) || (item.userRole === 'admin')"
            @click="onBan(item)"
          >{{ isBanned(item) ? '解封' : '封禁' }}</button>
          <button size="mini" :disabled="isReserved(item.id)" @click="openReset(item)">重置口令</button>
          <button size="mini" :disabled="isReserved(item.id)" @click="onDelete(item)">删除</button>
        </view>
      </view>

      <view v-if="paged.list.value.length > 0" class="foot">
        {{ paged.loading.value ? '加载中…' : paged.finished.value ? '没有更多了' : '上拉加载更多' }}
      </view>
    </view>

    <view v-if="showForm" class="mask" @click="showForm = false">
      <view class="modal" @click.stop>
        <view class="modal-title">{{ formMode === 'add' ? '新增用户' : '编辑用户' }}</view>
        <view v-if="formMode === 'add'" class="hint">新增用户初始口令为 12345678</view>
        <input v-if="formMode === 'add'" v-model="form.userAccount" class="input" placeholder="账号 userAccount（必填）" />
        <input v-model="form.userName" class="input" placeholder="用户名" />
        <picker :range="formRoleLabels" @change="onFormRoleChange">
          <view class="input">角色：{{ formRoleLabels[formRoleIndex] }}</view>
        </picker>
        <input v-model="form.studentNo" class="input" placeholder="学号" />
        <input v-model="form.userCollege" class="input" placeholder="学院" />
        <input v-model="form.userClass" class="input" placeholder="班级" />
        <input v-model="form.userPhone" class="input" placeholder="手机号" />
        <input v-model="form.userAvatar" class="input" placeholder="头像 URL" />
        <input v-if="formMode === 'edit'" v-model="form.userProfile" class="input" placeholder="个人简介" />
        <view class="btns">
          <button size="mini" @click="showForm = false">取消</button>
          <button size="mini" :disabled="submitting" @click="submitForm">{{ submitting ? '提交中…' : '确定' }}</button>
        </view>
      </view>
    </view>

    <view v-if="showReset" class="mask" @click="showReset = false">
      <view class="modal" @click.stop>
        <view class="modal-title">重置口令：{{ resetTarget?.userName ?? '' }}（{{ resetTarget?.id ?? '' }}）</view>
        <input v-model="resetPasswordValue" class="input" password placeholder="新口令（≥8 位）" maxlength="64" />
        <view class="btns">
          <button size="mini" @click="showReset = false">取消</button>
          <button size="mini" :disabled="resetting" @click="doReset">{{ resetting ? '提交中…' : '确认重置' }}</button>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import type { UserQueryRequest, UserVO } from '@/api/generated'
import {
  addUser,
  banUser,
  deleteUser,
  listUserVOByPage,
  resetPassword,
  updateUser,
} from '@/api/modules/user'
import { ApiError } from '@/api/types'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {stripEmptyParams, userRoleText, withConcurrentRetry, showTip} from '@/utils/format'

const RESERVED_IDS = ['1', '2', '4', '5']
const roleLabels = ['全部角色', '用户', '管理员', '已封禁']
const ROLE_VALUES: Array<string | undefined> = [undefined, 'user', 'admin', 'ban']

const ready = ref(false)
const filterId = ref('')
const filterUserName = ref('')
const filterStudentNo = ref('')
const roleIndex = ref(0)

const showForm = ref(false)
const formMode = ref<'add' | 'edit'>('add')
const submitting = ref(false)
const form = reactive({
  id: '',
  userAccount: '',
  userName: '',
  userRole: 'user',
  studentNo: '',
  userCollege: '',
  userClass: '',
  userPhone: '',
  userAvatar: '',
  userProfile: '',
})

const showReset = ref(false)
const resetTarget = ref<UserVO | null>(null)
const resetPasswordValue = ref('')
const resetting = ref(false)

const formRoleLabels = computed(() => (formMode.value === 'add' ? ['用户', '管理员'] : ['用户', '管理员', '已封禁']))
const formRoleValues = computed(() => (formMode.value === 'add' ? ['user', 'admin'] : ['user', 'admin', 'ban']))
const formRoleIndex = computed(() => {
  const idx = formRoleValues.value.findIndex((v) => v === form.userRole)
  return idx >= 0 ? idx : 0
})

function fetcher(query: UserQueryRequest): Promise<PageResult<UserVO>> {
  const body = stripEmptyParams(query as unknown as Record<string, unknown>) as UserQueryRequest
  return listUserVOByPage(body)
}

const paged = usePagedList<UserQueryRequest, UserVO>(fetcher, {}, 10)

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

function isReserved(id?: string): boolean {
  return RESERVED_IDS.includes(id ?? '')
}

function isBanned(item: UserVO): boolean {
  return item.userRole === 'ban'
}

function onRoleChange(event: { detail: { value: string | number } }): void {
  roleIndex.value = Number(event.detail.value)
  onSearch()
}

function onSearch(): void {
  paged
    .reload({
      id: filterId.value.trim() || undefined,
      userName: filterUserName.value.trim() || undefined,
      studentNo: filterStudentNo.value.trim() || undefined,
      userRole: ROLE_VALUES[roleIndex.value],
    } as Partial<UserQueryRequest>)
    .catch((err: unknown) => handleAuthError(err))
}

function openAdd(): void {
  formMode.value = 'add'
  form.id = ''
  form.userAccount = ''
  form.userName = ''
  form.userRole = 'user'
  form.studentNo = ''
  form.userCollege = ''
  form.userClass = ''
  form.userPhone = ''
  form.userAvatar = ''
  form.userProfile = ''
  showForm.value = true
}

function openEdit(item: UserVO): void {
  if (isReserved(item.id)) {
    showTip('保留账号不可修改')
    return
  }
  formMode.value = 'edit'
  form.id = item.id ?? ''
  form.userAccount = ''
  form.userName = item.userName ?? ''
  form.userRole = item.userRole ?? 'user'
  form.studentNo = item.studentNo ?? ''
  form.userCollege = item.userCollege ?? ''
  form.userClass = item.userClass ?? ''
  form.userPhone = item.userPhone ?? ''
  form.userAvatar = item.userAvatar ?? ''
  form.userProfile = item.userProfile ?? ''
  showForm.value = true
}

function onFormRoleChange(event: { detail: { value: string | number } }): void {
  form.userRole = formRoleValues.value[Number(event.detail.value)] ?? 'user'
}

async function submitForm(): Promise<void> {
  if (submitting.value) {
    return
  }
  if (formMode.value === 'add' && !form.userAccount.trim()) {
    showTip('账号不能为空')
    return
  }
  submitting.value = true
  try {
    if (formMode.value === 'add') {
      await withConcurrentRetry(() =>
        addUser({
          userAccount: form.userAccount.trim(),
          userName: form.userName.trim() || undefined,
          userRole: form.userRole,
          studentNo: form.studentNo.trim() || undefined,
          userCollege: form.userCollege.trim() || undefined,
          userClass: form.userClass.trim() || undefined,
          userPhone: form.userPhone.trim() || undefined,
          userAvatar: form.userAvatar.trim() || undefined,
        }),
      )
      successToast('新增成功（初始口令 12345678）')
    } else {
      await withConcurrentRetry(() =>
        updateUser({
          id: form.id,
          userName: form.userName.trim() || undefined,
          userRole: form.userRole,
          studentNo: form.studentNo.trim() || undefined,
          userCollege: form.userCollege.trim() || undefined,
          userClass: form.userClass.trim() || undefined,
          userPhone: form.userPhone.trim() || undefined,
          userAvatar: form.userAvatar.trim() || undefined,
          userProfile: form.userProfile.trim() || undefined,
        }),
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

function onBan(item: UserVO): void {
  if (!item.id) {
    return
  }
  if (isReserved(item.id)) {
    showTip('保留账号不可修改')
    return
  }
  if (item.userRole === 'admin') {
    showTip('不能封禁管理员账号')
    return
  }
  const banned = isBanned(item)
  uni.showModal({
    title: banned ? '解封用户' : '封禁用户',
    content: banned
      ? `确定解封用户「${item.userName ?? ''}」吗？`
      : `确定封禁用户「${item.userName ?? ''}」吗？封禁后其登录态将失效。`,
    success: (res) => {
      if (res.confirm) {
        doBan(item.id as string, !banned)
      }
    },
  })
}

async function doBan(id: string, banned: boolean): Promise<void> {
  try {
    await withConcurrentRetry(() => banUser({ id, banned }))
    successToast(banned ? '已封禁' : '已解封')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  }
}

function openReset(item: UserVO): void {
  if (isReserved(item.id)) {
    showTip('保留账号不可修改')
    return
  }
  resetTarget.value = item
  resetPasswordValue.value = ''
  showReset.value = true
}

async function doReset(): Promise<void> {
  if (resetting.value || !resetTarget.value?.id) {
    return
  }
  if (resetPasswordValue.value.length < 8) {
    showTip('新口令不能少于 8 位')
    return
  }
  resetting.value = true
  try {
    await withConcurrentRetry(() =>
      resetPassword({ id: resetTarget.value?.id as string, userPassword: resetPasswordValue.value }),
    )
    resetPasswordValue.value = ''
    showReset.value = false
    successToast('口令已重置')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    resetPasswordValue.value = ''
    handleAuthError(err)
  } finally {
    resetting.value = false
  }
}

function onDelete(item: UserVO): void {
  if (!item.id) {
    return
  }
  if (isReserved(item.id)) {
    showTip('保留账号不可修改')
    return
  }
  uni.showModal({
    title: '删除用户',
    content: `确定删除用户「${item.userName ?? ''}」吗？`,
    success: (res) => {
      if (res.confirm) {
        doDelete(item.id as string)
      }
    },
  })
}

async function doDelete(id: string): Promise<void> {
  try {
    await withConcurrentRetry(() => deleteUser({ id }))
    successToast('已删除')
    paged.refresh().catch((err: unknown) => handleAuthError(err))
  } catch (err) {
    onActionError(err)
  }
}

function onActionError(err: unknown): void {
  handleAuthError(err)
  if (!(err instanceof ApiError) || (err.code !== 40100 && err.code !== 40101)) {
    paged.refresh().catch((err2: unknown) => handleAuthError(err2))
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
.user-manage { padding: 24rpx; font-size: 28rpx; color: #333; }
.filters { display: flex; gap: 12rpx; margin-bottom: 12rpx; align-items: center; }
.kw { flex: 1; border: 1rpx solid #ddd; border-radius: 8rpx; padding: 8rpx 16rpx; height: 56rpx; background: #fff; }
.picker { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; }
.toolbar { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.muted { color: #999; font-size: 24rpx; margin-left: auto; }
.card { padding: 20rpx; background: #f7f7f7; border-radius: 8rpx; margin-bottom: 16rpx; }
.row-head { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.title { flex: 1; font-weight: bold; }
.row { display: flex; margin-bottom: 6rpx; }
.k { width: 140rpx; color: #888; flex-shrink: 0; }
.v { flex: 1; word-break: break-all; }
.reserved { color: #e6a23c; font-size: 24rpx; margin: 8rpx 0; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.badge { flex-shrink: 0; padding: 2rpx 12rpx; border-radius: 6rpx; font-size: 24rpx; }
.badge-green { background: #e1f3d8; color: #67c23a; }
.badge-orange { background: #faecd8; color: #e6a23c; }
.badge-red { background: #fde2e2; color: #f56c6c; }
.empty { text-align: center; color: #999; padding: 80rpx 0; }
.empty-sm { text-align: center; color: #999; padding: 32rpx 0; }
.foot { text-align: center; color: #999; padding: 16rpx 0; }
.mask { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.4); display: flex; align-items: center; justify-content: center; }
.modal { width: 640rpx; max-height: 80vh; overflow-y: auto; background: #fff; border-radius: 12rpx; padding: 24rpx; }
.modal-title { font-weight: bold; margin-bottom: 12rpx; }
.hint { color: #e6a23c; font-size: 24rpx; margin-bottom: 12rpx; }
.input { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; margin-bottom: 12rpx; background: #fff; }
</style>
