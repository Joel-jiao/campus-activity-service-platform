<template>
  <view class="casp-page mine">
    <view class="title">个人中心</view>
    <view class="card">
      <view class="row"><text class="k">角色</text><text class="v">{{ userRoleText(profile?.userRole) }}</text></view>
      <view class="row"><text class="k">学号</text><text class="v">{{ profile?.studentNo ?? '-' }}</text></view>
      <view class="row"><text class="k">姓名</text><text class="v">{{ profile?.userName ?? '-' }}</text></view>
      <view class="row"><text class="k">学院</text><text class="v">{{ profile?.userCollege ?? '-' }}</text></view>
      <view class="row"><text class="k">班级</text><text class="v">{{ profile?.userClass ?? '-' }}</text></view>
    </view>

    <view class="menu">
      <view v-for="item in menus" :key="item.url" class="menu-item" @click="onMenuClick(item)">
        <text class="menu-name">{{ item.name }}</text>
        <text class="menu-desc">{{ item.desc }}</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { userLogout } from '@/api/modules/user'
import { logout as wxLogout } from '@/api/modules/wx'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { userRoleText } from '@/utils/format'
import { successToast } from '@/utils/notify'

const store = useUserStore()
const profile = computed(() => store.state.profile)
const isAdmin = computed(() => store.state.role === 'admin')
const isHost = computed(() => store.state.role === 'host')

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
  { name: '用户管理', desc: '用户新增/编辑/封禁/重置口令', url: '/pages-admin/user-manage/index' },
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

requireLogin()

function onMenuClick(item: MenuItem): void {
  if (item.action === 'logout') {
    onLogout()
    return
  }
  uni.navigateTo({ url: item.url })
}

async function onLogout(): Promise<void> {
  try {
    // #ifdef H5
    await userLogout()
    // #endif
    // #ifdef MP-WEIXIN
    await wxLogout()
    // #endif
    tokenStore.clear()
    store.clear()
    successToast('已登出')
    uni.reLaunch({ url: '/pages/login/index' })
  } catch (err) {
    handleAuthError(err)
  }
}
</script>
