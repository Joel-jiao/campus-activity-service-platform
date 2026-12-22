<template>
  <view class="portal">
    <view class="header">
      <view class="title">管理工作台</view>
      <view class="subtitle">
        {{ profile?.userName ?? '-' }}（{{ profile?.userRole ?? '-' }}）
      </view>
    </view>

    <view class="menu">
      <view v-for="item in menus" :key="item.url" class="menu-item" @click="go(item.url)">
        <text class="menu-name">{{ item.name }}</text>
        <text class="menu-desc">{{ item.desc }}</text>
      </view>
    </view>

    <view class="btns">
      <button size="mini" @click="backMine">返回个人中心</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useUserStore } from '@/stores/user'
import { requireLogin } from '@/utils/auth'

const store = useUserStore()
const profile = computed(() => store.state.profile)
const isAdmin = computed(() => store.state.role === 'admin')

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

const USER_MENUS: MenuItem[] = [
  { name: '我发起的活动', desc: '活动新增/编辑/名单/签到/学分', url: '/pages-admin/activity-manage/index' },
]

const menus = computed<MenuItem[]>(() => (isAdmin.value ? ADMIN_MENUS : USER_MENUS))

requireLogin()

function go(url: string): void {
  uni.navigateTo({ url })
}

function backMine(): void {
  uni.switchTab({ url: '/pages/mine/index' })
}
</script>

<style>
.portal { padding: 32rpx; font-size: 28rpx; color: #333; }
.header { margin-bottom: 24rpx; }
.title { font-size: 40rpx; font-weight: bold; }
.subtitle { color: #888; margin-top: 8rpx; }
.menu { display: flex; flex-direction: column; gap: 16rpx; }
.menu-item { padding: 24rpx; background: #f7f7f7; border-radius: 12rpx; display: flex; flex-direction: column; gap: 6rpx; }
.menu-name { font-size: 32rpx; font-weight: bold; }
.menu-desc { color: #999; font-size: 24rpx; }
.btns { margin-top: 32rpx; }
</style>
