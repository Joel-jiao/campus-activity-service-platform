<template>
  <view class="casp-page mine">
    <view class="title">个人中心</view>
    <view class="card">
      <view class="row"><text class="k">id</text><text class="v">{{ profile?.id ?? '-' }}</text></view>
      <view class="row"><text class="k">userName</text><text class="v">{{ profile?.userName ?? '-' }}</text></view>
      <view class="row"><text class="k">userRole</text><text class="v">{{ profile?.userRole ?? '-' }}</text></view>
      <view class="row"><text class="k">studentNo</text><text class="v">{{ profile?.studentNo ?? '-' }}</text></view>
    </view>

    <view class="menu">
      <view v-for="item in menus" :key="item.url" class="menu-item" @click="go(item.url)">
        <text class="menu-name">{{ item.name }}</text>
        <text class="menu-desc">{{ item.desc }}</text>
      </view>
    </view>

    <view class="btns">
      <wd-button size="medium" type="info" @click="goCredit">我的学分</wd-button>
      <wd-button size="medium" type="info" @click="goFeedback">我的评价</wd-button>
      <wd-button size="medium" type="info" @click="onLogout">登出</wd-button>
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
import { successToast } from '@/utils/notify'

const store = useUserStore()
const profile = computed(() => store.state.profile)
const isAdmin = computed(() => store.state.role === 'admin')
const isHost = computed(() => store.state.role === 'host')

interface MenuItem {
  name: string
  desc: string
  url: string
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

const menus = computed<MenuItem[]>(() => {
  if (isAdmin.value) {
    return ADMIN_MENUS
  }
  if (isHost.value) {
    return HOST_MENUS
  }
  return []
})

requireLogin()

function go(url: string): void {
  uni.navigateTo({ url })
}

function goCredit(): void {
  uni.navigateTo({ url: '/pages/credit/index' })
}

function goFeedback(): void {
  uni.navigateTo({ url: '/pages/feedback/index' })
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
