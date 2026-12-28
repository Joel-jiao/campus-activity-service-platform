<template>
  <view class="casp-table">
    <!-- 表头与表体同处一个横向 scroll-view，原生同步滚动；不使用滚动事件回写 scrollLeft，避免表头延迟与抖动 -->
    <scroll-view class="casp-table__scroll" scroll-x>
      <view class="casp-table__inner" :style="innerStyle">
        <view class="casp-table__row casp-table__row--header">
          <view
            v-for="col in columns"
            :key="col.prop"
            class="casp-table__cell casp-table__cell--header"
            :class="alignClass(col)"
            :style="cellStyle(col)"
          >
            <text class="casp-table__value">{{ col.label }}</text>
          </view>
        </view>
        <view
          v-for="(row, rowIndex) in rows"
          :key="rowKey(row, rowIndex)"
          class="casp-table__row"
          :class="{ 'is-stripe': rowIndex % 2 === 1 }"
        >
          <view
            v-for="col in columns"
            :key="col.prop"
            class="casp-table__cell"
            :class="alignClass(col)"
            :style="cellStyle(col)"
          >
            <slot v-if="col.slot === 'action'" name="action" :row="row" />
            <slot v-else-if="col.slot === 'completed'" name="completed" :row="row" />
            <slot v-else-if="col.slot === 'totalScore'" name="totalScore" :row="row" />
            <text v-else class="casp-table__value">{{ formatCell(row, col) }}</text>
          </view>
        </view>
      </view>
    </scroll-view>
    <view v-if="rows.length === 0" class="casp-table__empty">{{ emptyText }}</view>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'

export interface CaspTableColumn {
  prop: string
  label: string
  width?: number | string
  align?: 'left' | 'center' | 'right'
  /** 需要自定义单元格时声明静态插槽（跨端不使用动态插槽名） */
  slot?: 'action' | 'completed' | 'totalScore'
  formatter?: (row: Record<string, any>) => string
}

const props = withDefaults(
  defineProps<{
    columns: CaspTableColumn[]
    rows: Array<Record<string, any>>
    emptyText?: string
  }>(),
  {
    emptyText: '暂无数据',
  },
)

function numericWidth(width: number | string | undefined): number {
  if (typeof width === 'number') {
    return width
  }
  if (typeof width === 'string' && /^\d+(\.\d+)?(px)?$/.test(width.trim())) {
    return parseFloat(width)
  }
  return 120
}

/** 列宽合计：容器更宽时由单元格按比例拉伸铺满，容器更窄时保持列宽横向滚动 */
const totalWidth = computed(() => props.columns.reduce((sum, col) => sum + numericWidth(col.width), 0))

const innerStyle = computed(() => ({
  width: `${totalWidth.value}px`,
  minWidth: '100%',
}))

function cellStyle(col: CaspTableColumn): Record<string, string> {
  const width = col.width ?? 120
  if (typeof width === 'number' || /^\d+(\.\d+)?(px)?$/.test(String(width).trim())) {
    const px = numericWidth(width)
    return { flex: `${px} 0 ${px}px`, minWidth: `${px}px` }
  }
  return { flex: `1 0 ${width}`, minWidth: String(width) }
}

function alignClass(col: CaspTableColumn): string {
  return `is-${col.align ?? 'left'}`
}

function rowKey(row: Record<string, any>, index: number): string {
  const id = row.id ?? row.activityId
  return id === undefined || id === null || id === '' ? `row-${index}` : String(id)
}

function formatCell(row: Record<string, any>, col: CaspTableColumn): string {
  if (col.formatter) {
    return col.formatter(row)
  }
  const value = row[col.prop]
  if (value === undefined || value === null || value === '') {
    return '-'
  }
  return String(value)
}
</script>

<style scoped>
.casp-table {
  box-sizing: border-box;
  width: 100%;
  overflow: hidden;
  background: #ffffff;
  border: 1px solid #e8e8ed;
  border-radius: 12px;
}

.casp-table__scroll {
  width: 100%;
}

.casp-table__inner {
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
}

.casp-table__row {
  display: flex;
  width: 100%;
  box-sizing: border-box;
}

.casp-table__row.is-stripe {
  background: #fafafa;
}

.casp-table__cell {
  display: flex;
  align-items: center;
  box-sizing: border-box;
  min-height: 44px;
  padding: 8px 12px;
  font-size: 13px;
  line-height: 1.5;
  color: #424245;
  border-right: 1px solid #e8e8ed;
  border-bottom: 1px solid #e8e8ed;
}

.casp-table__cell:last-child {
  border-right: none;
}

.casp-table__row--header .casp-table__cell {
  font-weight: 600;
  color: #1d1d1f;
  background: #ffffff;
}

.casp-table__cell.is-left {
  justify-content: flex-start;
  text-align: left;
}

.casp-table__cell.is-center {
  justify-content: center;
  text-align: center;
}

.casp-table__cell.is-right {
  justify-content: flex-end;
  text-align: right;
}

.casp-table__value {
  min-width: 0;
  white-space: normal;
  overflow-wrap: anywhere;
}

.casp-table__empty {
  padding: 28px 12px;
  text-align: center;
  font-size: 13px;
  color: #6e6e73;
}
</style>
