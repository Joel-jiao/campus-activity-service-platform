<template>
  <view class="probe">
    <view class="title">CASP F0 联调探针</view>
    <view class="row">
      <text class="k">端类型</text>
      <text class="v">{{ platformText }}</text>
    </view>
    <view class="row">
      <text class="k">BASE_URL</text>
      <text class="v">{{ baseUrl }}</text>
    </view>
    <view class="row">
      <text class="k">token</text>
      <text class="v">{{ tokenState }}</text>
    </view>
    <view class="row">
      <text class="k">最近响应</text>
    </view>
    <view class="result">
      <view>code: {{ last.code }}</view>
      <view>message: {{ last.message }}</view>
      <view>data: {{ last.summary }}</view>
    </view>
    <view class="form">
      <input class="input" v-model="account" placeholder="账号（fx 前缀）" />
      <input class="input" v-model="password" password placeholder="口令" />
    </view>
    <view class="btns">
      <button size="mini" @click="onCategory">拉取分类(匿名)</button>
      <button size="mini" @click="onLogin">登录</button>
      <button size="mini" @click="onCurrentUser">当前用户</button>
      <button size="mini" @click="onLogout">登出</button>
      <button size="mini" @click="onClearToken">清 token</button>
    </view>
    <view class="nav">
      <button size="mini" @click="gotoLogin">登录页</button>
      <!-- #ifdef MP-WEIXIN -->
      <button size="mini" @click="gotoWxLogin">小程序登录页</button>
      <!-- #endif -->
      <button size="mini" @click="gotoMine">我的</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { BASE_URL } from '@/api/base-url'
import { get, post } from '@/api/http'
import { tokenStore } from '@/api/token'
import { ApiError } from '@/api/types'
import { errorToast, successToast } from '@/utils/notify'
import { useUserStore } from '@/stores/user'

interface LoginResp {
  id: string
  userName?: string
  userRole?: string
  loginToken: string
}

interface UserBrief {
  id: string
  userName?: string
  userRole?: string
}

interface CategoryBrief {
  id: string
  categoryName: string
}

interface ProbeResult {
  code: string
  message: string
  summary: string
}

let platformText = '未知端'
// #ifdef H5
platformText = 'H5'
// #endif
// #ifdef MP-WEIXIN
platformText = 'MP-WEIXIN'
// #endif

const baseUrl = BASE_URL
const userStore = useUserStore()
const account = ref('')
const password = ref('')
const hasToken = ref(tokenStore.get() !== '')
const tokenState = computed(() => (hasToken.value ? '有(profile=' + (userStore.state.profile ? '有' : '无') + ')' : '无'))

function gotoLogin(): void { uni.navigateTo({ url: '/pages/login/index' }) }
function gotoWxLogin(): void { uni.navigateTo({ url: '/pages/wx-login/index' }) }
function gotoMine(): void { uni.navigateTo({ url: '/pages/mine/index' }) }
const last = reactive<ProbeResult>({ code: '-', message: '-', summary: '-' })

function summarize(data: unknown): string {
  if (data === null || data === undefined) {
    return 'null'
  }
  if (Array.isArray(data)) {
    return `数组(${data.length})`
  }
  if (typeof data === 'object') {
    return JSON.stringify(data).slice(0, 200)
  }
  return String(data).slice(0, 200)
}

function recordSuccess(data: unknown, summary?: string): void {
  last.code = '0'
  last.message = 'ok'
  last.summary = summary ?? summarize(data)
}

function recordError(err: unknown): void {
  if (err instanceof ApiError) {
    last.code = String(err.code)
    last.message = err.message
  } else {
    last.code = '-1'
    last.message = '请求失败'
  }
  last.summary = '-'
  hasToken.value = tokenStore.get() !== ''
  errorToast(err)
}

async function onCategory(): Promise<void> {
  try {
    const list = await get<CategoryBrief[]>('/activityCategory/list')
    recordSuccess(list)
    successToast('拉取成功')
  } catch (err) {
    recordError(err)
  }
}

async function onLogin(): Promise<void> {
  if (!account.value || !password.value) {
    errorToast(new ApiError(40000, '请输入账号和口令'))
    return
  }
  try {
    const user = await post<LoginResp>('/user/login', {
      userAccount: account.value,
      userPassword: password.value,
    })
    tokenStore.set(user.loginToken)
    hasToken.value = true
    recordSuccess(user, `id=${user.id} userName=${user.userName ?? '-'} userRole=${user.userRole ?? '-'}`)
    successToast('登录成功')
  } catch (err) {
    recordError(err)
  }
}

async function onCurrentUser(): Promise<void> {
  try {
    const user = await get<UserBrief>('/user/get/login')
    recordSuccess(user, `id=${user.id} userName=${user.userName ?? '-'} userRole=${user.userRole ?? '-'}`)
    successToast('已获取当前用户')
  } catch (err) {
    recordError(err)
  }
}

async function onLogout(): Promise<void> {
  try {
    const ok = await post<boolean>('/user/logout')
    tokenStore.clear()
    hasToken.value = false
    recordSuccess(ok, '已登出并清除本地 token')
    successToast('已登出')
  } catch (err) {
    recordError(err)
  }
}

function onClearToken(): void {
  tokenStore.clear()
  hasToken.value = false
  last.code = '-'
  last.message = '已清除本地 token'
  last.summary = '-'
}
</script>

<style>
.probe {
  padding: 24rpx;
  font-size: 28rpx;
  color: #333;
}
.title {
  font-size: 36rpx;
  font-weight: bold;
  margin-bottom: 24rpx;
}
.row {
  display: flex;
  margin-bottom: 12rpx;
}
.k {
  width: 160rpx;
  color: #888;
}
.v {
  flex: 1;
  word-break: break-all;
}
.result {
  padding: 16rpx;
  background: #f5f5f5;
  border-radius: 8rpx;
  margin-bottom: 24rpx;
  word-break: break-all;
}
.form {
  margin-bottom: 16rpx;
}
.input {
  height: 72rpx;
  line-height: 72rpx;
  border: 1px solid #ddd;
  border-radius: 8rpx;
  padding: 0 16rpx;
  margin-bottom: 12rpx;
}
.btns {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}
.nav {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 16rpx;
  padding-top: 16rpx;
  border-top: 1px solid #eee;
}
</style>
