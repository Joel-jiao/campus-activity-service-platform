<template>
  <view class="casp-page mine">
    <view class="title">个人中心</view>
    <view class="card">
      <view class="section-title">个人信息</view>
      <view class="row"><text class="k">角色</text><text class="v">{{ userRoleText(profile?.userRole) }}</text></view>
      <view class="row"><text class="k">学号</text><text class="v">{{ profile?.studentNo ?? '-' }}</text></view>
      <view class="row"><text class="k">姓名</text><text class="v">{{ profile?.userName ?? '-' }}</text></view>
      <view class="row"><text class="k">学院</text><text class="v">{{ profile?.userCollege ?? '-' }}</text></view>
      <view class="row"><text class="k">班级</text><text class="v">{{ profile?.userClass ?? '-' }}</text></view>
      <view class="row"><text class="k">手机号</text><text class="v">{{ profile?.userPhone ?? '-' }}</text></view>
      <view class="row"><text class="k">简介</text><text class="v">{{ profile?.userProfile ?? '-' }}</text></view>
      <view class="btns">
        <wd-button type="primary" size="small" @click="openEdit">编辑资料</wd-button>
      </view>
    </view>

    <view class="menu">
      <view v-for="item in menus" :key="item.url" class="menu-item" @click="onMenuClick(item)">
        <text class="menu-name">{{ item.name }}</text>
        <text class="menu-desc">{{ item.desc }}</text>
      </view>
    </view>

    <wd-popup
      v-model="showEdit"
      position="center"
      closable
      custom-style="width: 86vw; max-width: 520px; background: transparent; overflow: visible;"
    >
      <view class="modal">
        <view class="modal-title">编辑个人信息</view>
        <view class="field">
          <text class="label">姓名 *</text>
          <wd-input v-model="form.userName" class="input" :maxlength="64" placeholder="请输入姓名（必填，≤64）" clearable />
        </view>
        <view class="field">
          <text class="label">学号 *</text>
          <wd-input v-model="form.studentNo" class="input" :maxlength="32" placeholder="请输入学号（必填，≤32）" clearable />
        </view>
        <view class="field">
          <text class="label">学院</text>
          <wd-input v-model="form.userCollege" class="input" :maxlength="64" placeholder="请输入学院（选填，≤64）" clearable />
        </view>
        <view class="field">
          <text class="label">班级</text>
          <wd-input v-model="form.userClass" class="input" :maxlength="64" placeholder="请输入班级（选填，≤64）" clearable />
        </view>
        <view class="field">
          <text class="label">手机号</text>
          <wd-input v-model="form.userPhone" class="input" type="tel" :maxlength="20" placeholder="请输入手机号（选填，11 位）" clearable />
        </view>
        <view class="field">
          <text class="label">个人简介</text>
          <wd-input v-model="form.userProfile" class="input" :maxlength="512" placeholder="请输入个人简介（选填，≤512）" clearable />
        </view>
        <view class="hint">手机号留空将保持原手机号不变</view>
        <view v-if="formError" class="error-text">{{ formError }}</view>
        <view class="btns">
          <wd-button type="info" size="small" @click="showEdit = false">取消</wd-button>
          <wd-button type="primary" size="small" :disabled="submitting" @click="submitEdit">
            {{ submitting ? '保存中…' : '保存' }}
          </wd-button>
        </view>
      </view>
    </wd-popup>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { UserUpdateMyRequest } from '@/api/generated'
import { getLoginUser, updateMyUser, userLogout } from '@/api/modules/user'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { showTip, userRoleText, withConcurrentRetry } from '@/utils/format'
import { successToast } from '@/utils/notify'

const store = useUserStore()
const profile = computed(() => store.state.profile)
const isAdmin = computed(() => store.state.role === 'admin')
const isHost = computed(() => store.state.role === 'host')

const PHONE_PATTERN = /^1[3-9]\d{9}$/
const CONTROL_CHAR_PATTERN = /[\u0000-\u001f\u007f]/

interface MenuItem {
  name: string
  desc: string
  url: string
  action?: 'logout'
}

const ADMIN_MENUS: MenuItem[] = [
  { name: '数据看板', desc: '总览指标与活动趋势', url: '/pages-admin/dashboard/index' },
  { name: '活动管理', desc: '活动增删改查/统计/重算', url: '/pages-admin/activity-manage/index' },
  { name: '活动审核', desc: '待审核活动通过与驳回', url: '/pages-admin/activity-audit/index' },
  { name: '分类管理', desc: '活动分类新增/编辑/删除', url: '/pages-admin/category-manage/index' },
  { name: '学分管理', desc: '学分发放/记录/导出', url: '/pages-admin/credit-manage/index' },
  { name: '通知群发', desc: '按用户批量发送通知', url: '/pages-admin/notification-send/index' },
  { name: '审计日志', desc: '操作日志多条件筛选', url: '/pages-admin/operation-log/index' },
  { name: '用户管理', desc: '用户新增/编辑/封禁/重置密码', url: '/pages-admin/user-manage/index' },
]

const HOST_MENUS: MenuItem[] = [
  { name: '我发起的活动', desc: '活动新增/编辑/名单/签到/学分', url: '/pages-admin/activity-manage/index' },
]

const ACTION_MENUS: MenuItem[] = [
  { name: '我的学分', desc: '查看学分明细与汇总', url: '/pages/credit/index' },
  { name: '我的评价', desc: '查看我提交的活动评价', url: '/pages/feedback/index' },
  { name: '登出', desc: '退出当前登录账号', url: 'logout', action: 'logout' },
]

const menus = computed<MenuItem[]>(() => {
  if (isAdmin.value) {
    return [...ADMIN_MENUS, ...ACTION_MENUS]
  }
  if (isHost.value) {
    return [...HOST_MENUS, ...ACTION_MENUS]
  }
  return ACTION_MENUS
})

const showEdit = ref(false)
const submitting = ref(false)
const formError = ref('')
const form = reactive({
  userName: '',
  studentNo: '',
  userCollege: '',
  userClass: '',
  userPhone: '',
  userProfile: '',
})

requireLogin()

function onMenuClick(item: MenuItem): void {
  if (item.action === 'logout') {
    onLogout()
    return
  }
  uni.navigateTo({ url: item.url })
}

function openEdit(): void {
  const current = profile.value
  form.userName = current?.userName ?? ''
  form.studentNo = current?.studentNo ?? ''
  form.userCollege = current?.userCollege ?? ''
  form.userClass = current?.userClass ?? ''
  form.userPhone = current?.userPhone ?? ''
  form.userProfile = current?.userProfile ?? ''
  formError.value = ''
  showEdit.value = true
}

function validateText(label: string, value: string, maxLength: number, required: boolean): string | null {
  if (CONTROL_CHAR_PATTERN.test(value)) {
    return `${label}包含非法字符`
  }
  const trimmed = value.trim()
  if (required && !trimmed) {
    return `${label}不能为空`
  }
  if (trimmed.length > maxLength) {
    return `${label}长度不能超过${maxLength}`
  }
  return null
}

async function submitEdit(): Promise<void> {
  if (submitting.value) {
    return
  }
  formError.value = ''
  const error =
    validateText('姓名', form.userName, 64, true) ??
    validateText('学号', form.studentNo, 32, true) ??
    validateText('学院', form.userCollege, 64, false) ??
    validateText('班级', form.userClass, 64, false) ??
    validateText('简介', form.userProfile, 512, false)
  if (error) {
    formError.value = error
    showTip(error)
    return
  }
  if (CONTROL_CHAR_PATTERN.test(form.userPhone)) {
    formError.value = '手机号格式不正确'
    showTip('手机号格式不正确')
    return
  }
  const userPhone = form.userPhone.trim()
  if (userPhone && !PHONE_PATTERN.test(userPhone)) {
    formError.value = '手机号格式不正确'
    showTip('手机号格式不正确')
    return
  }
  const body: UserUpdateMyRequest = {
    userName: form.userName.trim(),
    studentNo: form.studentNo.trim(),
    userCollege: form.userCollege.trim(),
    userClass: form.userClass.trim(),
    userProfile: form.userProfile.trim(),
  }
  if (userPhone) {
    body.userPhone = userPhone
  }
  submitting.value = true
  try {
    await withConcurrentRetry(() => updateMyUser(body))
    const latest = await getLoginUser()
    store.setLogin(latest)
    showEdit.value = false
    successToast('保存成功')
  } catch (err) {
    handleAuthError(err)
  } finally {
    submitting.value = false
  }
}

async function onLogout(): Promise<void> {
  try {
    await userLogout()
    tokenStore.clear()
    store.clear()
    successToast('已登出')
    uni.reLaunch({ url: '/pages/login/index' })
  } catch (err) {
    handleAuthError(err)
  }
}
</script>
