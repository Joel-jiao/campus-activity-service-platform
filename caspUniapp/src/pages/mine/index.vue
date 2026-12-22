<template>
  <view class="mine">
    <view class="title">个人中心</view>
    <view class="card">
      <view class="row"><text class="k">id</text><text class="v">{{ profile?.id ?? '-' }}</text></view>
      <view class="row"><text class="k">userName</text><text class="v">{{ profile?.userName ?? '-' }}</text></view>
      <view class="row"><text class="k">userRole</text><text class="v">{{ profile?.userRole ?? '-' }}</text></view>
      <view class="row"><text class="k">studentNo</text><text class="v">{{ profile?.studentNo ?? '-' }}</text></view>
    </view>
    <view class="btns">
      <button size="mini" @click="onRefresh">刷新用户信息</button>
      <button size="mini" @click="onChooseAvatar">上传头像</button>
      <button size="mini" @click="goCredit">我的学分</button>
      <button size="mini" @click="goFeedback">我的评价</button>
      <button size="mini" @click="goAdmin">{{ adminLabel }}</button>
      <button size="mini" @click="goProbe">能力探针页</button>
      <button size="mini" @click="onLogout">登出</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { getLoginUser, userLogout } from '@/api/modules/user'
import { logout as wxLogout } from '@/api/modules/wx'
import { uploadFile } from '@/api/modules/file'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { requireLogin, handleAuthError } from '@/utils/auth'
import { errorToast, successToast } from '@/utils/notify'

/** 头像上传约束（与后端 FileUploadBizEnum/校验对齐）：biz=user_avatar，≤1MB，后缀白名单 */
const AVATAR_MAX_BYTES = 1024 * 1024
const AVATAR_EXTS = ['jpeg', 'jpg', 'png', 'webp', 'svg']

const store = useUserStore()
const profile = computed(() => store.state.profile)
const adminLabel = computed(() => (store.state.role === 'admin' ? '管理工作台' : '发起人工作台'))

requireLogin()

/** F4 管理台入口（登录可见；admin 显示管理工作台，普通用户显示发起人工作台） */
function goAdmin(): void {
  uni.navigateTo({ url: '/pages-admin/index/index' })
}

async function onRefresh(): Promise<void> {
  try {
    store.setLogin(await getLoginUser())
    successToast('已刷新')
  } catch (err) {
    handleAuthError(err)
  }
}

function goCredit(): void {
  uni.navigateTo({ url: '/pages/credit/index' })
}

function goFeedback(): void {
  uni.navigateTo({ url: '/pages/feedback/index' })
}

/** F0 探针页保留注册（不再是启动页），入口改挂本页（F0 能力不回退） */
function goProbe(): void {
  uni.navigateTo({ url: '/pages/index/index' })
}

function onChooseAvatar(): void {
  if (!requireLogin()) {
    return
  }
  uni.chooseImage({
    count: 1,
    success: (res) => {
      const filePath = res.tempFilePaths?.[0]
      if (!filePath) {
        errorToast(new Error('未选择图片'))
        return
      }
      // 前端预校验（D-4）：大小 ≤1MB、后缀白名单；uni types 无 tempFiles 时跳过大小校验
      const files = (res as unknown as { tempFiles?: Array<{ size?: number; path?: string }> }).tempFiles
      const size = files?.[0]?.size
      if (typeof size === 'number' && size > AVATAR_MAX_BYTES) {
        errorToast(new Error('头像不得超过 1MB'))
        return
      }
      const ext = filePath.split('.').pop()?.toLowerCase() ?? ''
      if (!AVATAR_EXTS.includes(ext)) {
        errorToast(new Error(`仅支持 ${AVATAR_EXTS.join('/')} 格式`))
        return
      }
      doUploadAvatar(filePath)
    },
    fail: () => {
      errorToast(new Error('取消选择图片'))
    },
  })
}

async function doUploadAvatar(filePath: string): Promise<void> {
  try {
    // COS 未配置时后端返回 50000「上传失败」（G-F3-3 期望证据）；COS 注入后 F6 复验正向
    const url = await uploadFile(filePath, 'user_avatar')
    successToast('头像已更新')
    if (url) {
      store.setLogin(await getLoginUser())
    }
  } catch (err) {
    handleAuthError(err)
  }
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

<style>
.mine { padding: 32rpx; font-size: 28rpx; color: #333; }
.title { font-size: 40rpx; font-weight: bold; margin-bottom: 24rpx; }
.card { padding: 16rpx; background: #f5f5f5; border-radius: 8rpx; margin-bottom: 24rpx; }
.row { display: flex; margin-bottom: 8rpx; }
.k { width: 200rpx; color: #888; }
.v { flex: 1; word-break: break-all; }
.btns { display: flex; flex-wrap: wrap; gap: 12rpx; }
</style>
