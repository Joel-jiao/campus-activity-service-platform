<template>
  <view class="dtp">
    <picker class="dtp-item" mode="date" :value="dateValue" :disabled="disabled" @change="onDateChange">
      <view class="dtp-box" :class="{ disabled }">{{ dateValue || placeholder }}</view>
    </picker>
    <picker class="dtp-item" mode="time" :value="timeValue" :disabled="disabled" @change="onTimeChange">
      <view class="dtp-box" :class="{ disabled }">{{ timeValue || '选择时间' }}</view>
    </picker>
    <text v-if="modelValue && !disabled" class="dtp-clear" @click="onClear">清除</text>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    /** yyyy-MM-dd HH:mm:ss 或空串 */
    modelValue: string
    placeholder?: string
    disabled?: boolean
  }>(),
  {
    placeholder: '选择日期',
    disabled: false,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
}>()

const dateValue = computed(() => (props.modelValue || '').slice(0, 10))
const timeValue = computed(() => {
  const value = props.modelValue || ''
  return value.length >= 16 ? value.slice(11, 16) : ''
})

function todayStr(): string {
  const now = new Date()
  const pad = (n: number): string => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

function onDateChange(event: { detail: { value: string | number } }): void {
  if (props.disabled) {
    return
  }
  const date = String(event.detail.value)
  const time = timeValue.value || '00:00'
  emit('update:modelValue', `${date} ${time}:00`)
}

function onTimeChange(event: { detail: { value: string | number } }): void {
  if (props.disabled) {
    return
  }
  const time = String(event.detail.value)
  const date = dateValue.value || todayStr()
  emit('update:modelValue', `${date} ${time}:00`)
}

function onClear(): void {
  if (props.disabled) {
    return
  }
  emit('update:modelValue', '')
}
</script>

<style>
.dtp { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.dtp-item { flex: 1; }
.dtp-box { border: 1rpx solid #ddd; border-radius: 8rpx; padding: 12rpx 16rpx; background: #fff; color: #333; }
.dtp-box.disabled { background: #f0f0f0; color: #999; }
.dtp-clear { color: #007aff; font-size: 26rpx; padding: 0 8rpx; }
</style>
