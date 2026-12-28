<template>
  <view class="dtp">
    <wd-datetime-picker
      class="dtp-item"
      :model-value="datePickerValue"
      type="date"
      :disabled="disabled"
      @confirm="onDateConfirm"
    >
      <view class="dtp-box" :class="{ disabled }">{{ dateValue || placeholder }}</view>
    </wd-datetime-picker>
    <wd-datetime-picker
      class="dtp-item"
      :model-value="timePickerValue"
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

const DATE_PREFIX = /^(\d{4})-(\d{2})-(\d{2})/
const TIME_PREFIX = /^(\d{2}:\d{2})/

function pad(n: number): string {
  return String(n).padStart(2, '0')
}

function formatDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function formatTime(date: Date): string {
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** 解析 yyyy-MM-dd 前缀为本地日期；非法返回 null */
function parseDatePrefix(value: string): Date | null {
  const matched = DATE_PREFIX.exec(value)
  if (!matched) {
    return null
  }
  const date = new Date(Number(matched[1]), Number(matched[2]) - 1, Number(matched[3]))
  return Number.isNaN(date.getTime()) ? null : date
}

const dateValue = computed(() => {
  const date = parseDatePrefix(props.modelValue || '')
  return date ? formatDate(date) : ''
})

const timeValue = computed(() => {
  const value = props.modelValue || ''
  if (!DATE_PREFIX.test(value)) {
    return ''
  }
  const matched = TIME_PREFIX.exec(value.slice(10).trim())
  return matched ? matched[1] : ''
})

/** wd-datetime-picker（date 类型）要求毫秒时间戳；未选值时默认定位到当前日期 */
const datePickerValue = computed(() => {
  const date = parseDatePrefix(props.modelValue || '')
  return (date ?? new Date()).getTime()
})

/** wd-datetime-picker（time 类型）要求 HH:mm 字符串；未选值时默认定位到当前时间 */
const timePickerValue = computed(() => timeValue.value || formatTime(new Date()))

function onDateConfirm(event: { value?: string | number }): void {
  if (props.disabled) {
    return
  }
  const raw = event.value
  let date = ''
  if (typeof raw === 'number' || (typeof raw === 'string' && /^\d+$/.test(raw))) {
    const timestamp = Number(raw)
    // 组件回传毫秒时间戳；兼容秒级时间戳
    const parsed = new Date(timestamp < 1e12 ? timestamp * 1000 : timestamp)
    if (!Number.isNaN(parsed.getTime())) {
      date = formatDate(parsed)
    }
  } else if (typeof raw === 'string') {
    const parsed = parseDatePrefix(raw)
    if (parsed) {
      date = formatDate(parsed)
    }
  }
  if (!date) {
    return
  }
  const time = timeValue.value || formatTime(new Date())
  emit('update:modelValue', `${date} ${time}:00`)
}

function onTimeConfirm(event: { value?: string | number }): void {
  if (props.disabled) {
    return
  }
  const matched = TIME_PREFIX.exec(String(event.value ?? ''))
  if (!matched) {
    return
  }
  const date = dateValue.value || formatDate(new Date())
  emit('update:modelValue', `${date} ${matched[1]}:00`)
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
