import { computed, reactive, ref } from 'vue'
import type { Ref } from 'vue'

/** 与生成模型 Page_*_ 对齐（current/size/total 为 string） */
export interface PageResult<T> {
  records?: Array<T> | null
  total?: string
  current?: string
  size?: string
}

export interface PagedQuery {
  current?: number
  pageSize?: number
  sortField?: string
  sortOrder?: string
  [key: string]: unknown
}

/**
 * F3 统一分页列表 hook（D-2）：所有列表页复用，禁止页面手写分页状态机。
 * - refresh()：current=1 替换列表（onPullDownRefresh / onShow / 筛选变更）
 * - loadMore()：追加下一页（onReachBottom），finished 后忽略
 * - goPage(page)：分页模式，仅保留目标页记录（替换列表，页码钳制在 1..totalPages）
 * - loading 期间忽略新触发；失败向上抛错（由页面 catch，保留已加载数据）
 */
export function usePagedList<Q extends PagedQuery, T>(
  fetcher: (query: Q) => Promise<PageResult<T>>,
  initQuery: Omit<Q, 'current' | 'pageSize'>,
  pageSize = 10,
) {
  const list: Ref<T[]> = ref([])
  const total = ref(0)
  const loading = ref(false)
  const finished = ref(false)
  const page = ref(1)
  const query = reactive({ ...initQuery, current: 1, pageSize }) as Q
  const totalPages = computed(() => {
    const size = Number(query.pageSize) || pageSize
    return Math.max(1, Math.ceil(total.value / size))
  })

  async function loadPage(reset: boolean, targetPage?: number): Promise<void> {
    if (loading.value) {
      return
    }
    if (!reset && targetPage === undefined && finished.value) {
      return
    }
    loading.value = true
    try {
      const target = targetPage ?? (reset ? 1 : query.current ?? 1)
      const size = Number(query.pageSize) || pageSize
      const result = await fetcher({ ...query, current: target, pageSize: size } as Q)
      const records = result.records ?? []
      const totalNum = Number(result.total ?? 0)
      if (targetPage === undefined) {
        list.value = reset ? [...records] : list.value.concat(records)
        finished.value = list.value.length >= totalNum || records.length < size
      } else {
        list.value = [...records]
        finished.value = target >= Math.max(1, Math.ceil(totalNum / size))
      }
      total.value = totalNum
      query.current = target + 1
      page.value = target
    } finally {
      loading.value = false
    }
  }

  function refresh(): Promise<void> {
    return loadPage(true)
  }

  function loadMore(): Promise<void> {
    return loadPage(false)
  }

  function goPage(target: number): Promise<void> {
    const next = Math.min(Math.max(1, Math.floor(target)), totalPages.value)
    return loadPage(true, next)
  }

  function reload(patch: Partial<Q>): Promise<void> {
    Object.assign(query, patch)
    return loadPage(true)
  }

  return { list, total, loading, finished, page, totalPages, query, refresh, loadMore, goPage, reload }
}
