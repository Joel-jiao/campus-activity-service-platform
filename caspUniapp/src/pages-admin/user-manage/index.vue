<template>
  <view class="casp-page user-manage">
    <view v-if="!ready" class="empty">加载中…</view>

    <view v-else class="content casp-grid">
      <view class="filters">
        <view class="picker picker-trigger" @click="showUserPicker = true">
          <text class="picker-text" :class="{ placeholder: !filterUserLabel }">{{ filterUserLabel || '全部用户' }}</text>
          <text v-if="filterId" class="picker-clear" @click.stop="clearFilterUser">清除</text>
        </view>
        <wd-input v-model="filterUserName" placeholder="用户名" clearable />
      </view>
      <view class="filters">
        <wd-input v-model="filterStudentNo" placeholder="学号" clearable />
        <wd-picker
          :columns="roleLabels"
          :model-value="roleLabels[roleIndex]"
          @confirm="onRolePicked"
        />
      </view>
      <view class="toolbar">
        <wd-button type="primary" size="small" @click="onSearch">查询</wd-button>
        <wd-button type="info" size="small" @click="openAdd">新增用户</wd-button>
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
          <wd-button type="info" size="small" :disabled="isReserved(item.id)" @click="openEdit(item)">编辑</wd-button>
          <wd-button
            type="info"
            size="small"
            :disabled="isReserved(item.id) || (item.userRole === 'admin')"
            @click="onBan(item)"
          >{{ isBanned(item) ? '解封' : '封禁' }}</wd-button>
          <wd-button type="info" size="small" :disabled="isReserved(item.id)" @click="openReset(item)">重置密码</wd-button>
          <wd-button type="error" size="small" :disabled="isReserved(item.id)" @click="onDelete(item)">删除</wd-button>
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
        <view class="modal-title">{{ formMode === 'add' ? '新增用户' : '编辑用户' }}</view>
        <view v-if="formMode === 'add'" class="hint">新增用户初始密码为 12345678</view>
        <wd-input v-if="formMode === 'add'" v-model="form.userAccount" placeholder="账号 userAccount（必填）" clearable />
        <wd-input v-model="form.userName" placeholder="用户名" clearable />
        <wd-picker
          :columns="formRoleLabels"
          :model-value="formRoleLabels[formRoleIndex]"
          label="角色"
          root-portal
          @confirm="onFormRolePicked"
        />
        <wd-input v-model="form.studentNo" placeholder="学号" clearable />
        <wd-input v-model="form.userCollege" placeholder="学院" clearable />
        <wd-input v-model="form.userClass" placeholder="班级" clearable />
        <wd-input v-model="form.userPhone" placeholder="手机号" clearable />
        <wd-input v-model="form.userAvatar" placeholder="头像 URL" clearable />
        <wd-input v-if="formMode === 'edit'" v-model="form.userProfile" placeholder="个人简介" clearable />
        <view class="btns">
          <wd-button type="info" size="small" @click="showForm = false">取消</wd-button>
          <wd-button type="primary" size="small" :disabled="submitting" @click="submitForm">{{ submitting ? '提交中…' : '确定' }}</wd-button>
        </view>
      </view>
    </wd-popup>

    <wd-popup
      v-model="showReset"
      position="center"
      closable
      custom-style="width: 86vw; max-width: 520px; background: transparent; overflow: visible;"
    >
      <view class="modal">
        <view class="modal-title">重置密码：{{ resetTarget?.userName ?? '' }}（{{ resetTarget?.id ?? '' }}）</view>
        <wd-input v-model="resetPasswordValue" show-password placeholder="新密码（≥8 位）" :maxlength="64" clearable />
        <view class="btns">
          <wd-button type="info" size="small" @click="showReset = false">取消</wd-button>
          <wd-button type="primary" size="small" :disabled="resetting" @click="doReset">{{ resetting ? '提交中…' : '确认重置' }}</wd-button>
        </view>
      </view>
    </wd-popup>
    <UserPickerPopup
      v-model="showUserPicker"
      :selected="filterId ? [{ id: filterId }] : []"
      title="筛选用户"
      @select="onFilterUserSelected"
    />
    <wd-message-box />
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
import { useMessage } from 'wot-design-uni'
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
import UserPickerPopup, { type PickerUser } from '@/components/UserPickerPopup.vue'
import { usePagedList, type PageResult } from '@/hooks/usePagedList'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole } from '@/utils/auth'
import { successToast } from '@/utils/notify'
import {stripEmptyParams, userRoleText, withConcurrentRetry, showTip} from '@/utils/format'

const RESERVED_IDS: string[] = [] //保留账号不可修改
const roleLabels = ['全部角色', '用户', '活动发起人', '管理员', '已封禁']
const ROLE_VALUES: Array<string | undefined> = [undefined, 'user', 'host', 'admin', 'ban']

const message = useMessage()
const ready = ref(false)
const filterId = ref('')
const filterUserLabel = ref('')
const filterUserName = ref('')
const filterStudentNo = ref('')
const roleIndex = ref(0)
const showUserPicker = ref(false)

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

const formRoleLabels = computed(() => (formMode.value === 'add'
  ? ['用户', '活动发起人', '管理员']
  : ['用户', '活动发起人', '管理员', '已封禁']))
const formRoleValues = computed(() => (formMode.value === 'add'
  ? ['user', 'host', 'admin']
  : ['user', 'host', 'admin', 'ban']))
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
    uni.switchTab({ url: '/pages/mine/index' })
  }
}

function isReserved(id?: string): boolean {
  return RESERVED_IDS.includes(id ?? '')
}

function isBanned(item: UserVO): boolean {
  return item.userRole === 'ban'
}

function onRolePicked(event: { value?: string | number }): void {
  const index = roleLabels.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  roleIndex.value = index
  onSearch()
}

function onFilterUserSelected(user: PickerUser): void {
  filterId.value = user.id
  const name = user.userName || '未命名用户'
  const studentNo = user.studentNo ? `（${user.studentNo}）` : ''
  filterUserLabel.value = `${name}${studentNo}`
  onSearch()
}

function clearFilterUser(): void {
  filterId.value = ''
  filterUserLabel.value = ''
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

function onFormRolePicked(event: { value?: string | number }): void {
  const index = formRoleLabels.value.indexOf(String(event.value ?? ''))
  if (index < 0) {
    return
  }
  form.userRole = formRoleValues.value[index] ?? 'user'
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
      successToast('新增成功（初始密码 12345678）')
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
  message
    .confirm({
      title: banned ? '解封用户' : '封禁用户',
      msg: banned
        ? `确定解封用户「${item.userName ?? ''}」吗？`
        : `确定封禁用户「${item.userName ?? ''}」吗？封禁后其登录态将失效。`,
    })
    .then((res) => {
      if (res.action === 'confirm') {
        doBan(item.id as string, !banned)
      }
    })
    .catch(() => {})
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
    showTip('新密码不能少于 8 位')
    return
  }
  resetting.value = true
  try {
    await withConcurrentRetry(() =>
      resetPassword({ id: resetTarget.value?.id as string, userPassword: resetPasswordValue.value }),
    )
    resetPasswordValue.value = ''
    showReset.value = false
    successToast('密码已重置')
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
  message
    .confirm({
      title: '删除用户',
      msg: `确定删除用户「${item.userName ?? ''}」吗？`,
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

