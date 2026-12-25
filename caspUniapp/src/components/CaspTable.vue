<template>
  <view class="casp-table">
    <wd-table :data="rows" :border="true" :stripe="true" :row-height="44" :ellipsis="false">
      <wd-table-col
        v-for="col in columns"
        :key="col.prop"
        :prop="col.prop"
        :label="col.label"
        :width="col.width ?? 120"
        :align="col.align ?? 'left'"
      >
        <template #value="{ row }">
          <slot v-if="col.slot === 'action'" name="action" :row="row" />
          <slot v-else-if="col.slot === 'completed'" name="completed" :row="row" />
          <slot v-else-if="col.slot === 'totalScore'" name="totalScore" :row="row" />
          <text v-else>{{ formatCell(row, col) }}</text>
        </template>
      </wd-table-col>
    </wd-table>
    <view v-if="rows.length === 0" class="casp-table__empty">{{ emptyText }}</view>
  </view>
</template>

<script setup lang="ts">
export interface CaspTableColumn {
  prop: string
  label: string
  width?: number | string
  align?: 'left' | 'center' | 'right'
  /** 需要自定义单元格时声明静态插槽（跨端不使用动态插槽名） */
  slot?: 'action' | 'completed' | 'totalScore'
  formatter?: (row: Record<string, any>) => string
}

withDefaults(
  defineProps<{
    columns: CaspTableColumn[]
    rows: Array<Record<string, any>>
    emptyText?: string
  }>(),
  {
    emptyText: '暂无数据',
  },
)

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
  width: 100%;
  background: #ffffff;
  border-radius: 12px;
  overflow: hidden;
}

.casp-table__empty {
  padding: 28px 12px;
  text-align: center;
  font-size: 13px;
  color: #6e6e73;
}
</style>
