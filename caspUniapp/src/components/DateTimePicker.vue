<template>
  <view class="dtp">
    <wd-datetime-picker
      class="dtp-item"
      :model-value="dateValue"
      type="date"
      :disabled="disabled"
      @confirm="onDateConfirm"
    >
      <view class="dtp-box" :class="{ disabled }">{{ dateValue || placeholder }}</view>
    </wd-datetime-picker>
    <wd-datetime-picker
      class="dtp-item"
      :model-value="timeValue"
      type="time"
      :disabled="disabled"
      @confirm="onTimeConfirm"
    >
      <view class="dtp-box" :class="{ disabled }">{{ timeValue || '选择时间' }}</view>
    </wd-datetime-picker>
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

function onDateConfirm(event: { value?: string | number }): void {
  if (props.disabled) {
    return
  }
  const date = String(event.value ?? '')
  if (!date) {
    return
  }
  const time = timeValue.value || '00:00'
  emit('update:modelValue', `${date} ${time}:00`)
}

function onTimeConfirm(event: { value?: string | number }): void {
  if (props.disabled) {
    return
  }
  const time = String(event.value ?? '')
  if (!time) {
    return
  }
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

<style scoped>
.dtp {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.dtp-item {
  flex: 1 1 140px;
  min-width: 0;
}

.dtp-box {
  box-sizing: border-box;
  width: 100%;
  min-height: 40px;
  padding: 8px 12px;
  font-size: 13px;
  line-height: 1.5;
  color: #1d1d1f;
  background: #ffffff;
  border: 1px solid #d2d2d7;
  border-radius: 10px;
}

.dtp-box.disabled {
  color: #6e6e73;
  background: #f5f5f7;
}

.dtp-clear {
  flex: 0 0 auto;
  padding: 4px 6px;
  font-size: 12px;
  color: #0071e3;
  cursor: pointer;
}
</style>
