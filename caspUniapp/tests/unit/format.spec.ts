import { describe, expect, it } from 'vitest'
import {
  activityStatusText,
  checkInStatusText,
  checkInTypeText,
  combineDateTime,
  creditTypeText,
  creditUnit,
  formatRemaining,
  isBlank,
  operationTypeText,
  signUpStatusText,
  stripEmptyParams,
  userRoleText,
} from '@/utils/format'

describe('userRoleText', () => {
  it('四角色文案与 host 活动发起人', () => {
    expect(userRoleText('user')).toBe('用户')
    expect(userRoleText('host')).toBe('活动发起人')
    expect(userRoleText('admin')).toBe('管理员')
    expect(userRoleText('ban')).toBe('已封禁')
  })

  it('未知角色原样返回，空值返回 -', () => {
    expect(userRoleText('guest')).toBe('guest')
    expect(userRoleText('')).toBe('-')
    expect(userRoleText(undefined)).toBe('-')
  })
})

describe('creditTypeText / creditUnit', () => {
  it('五值类型文案', () => {
    expect(creditTypeText('A')).toBe('A类思想品德素质')
    expect(creditTypeText('B')).toBe('B类科学文化素质')
    expect(creditTypeText('C')).toBe('C类身体心理素质')
    expect(creditTypeText('D')).toBe('D类就业创业能力')
    expect(creditTypeText('STUDY_HOURS')).toBe('学时')
  })

  it('未知/空类型与单位', () => {
    expect(creditTypeText('X')).toBe('X')
    expect(creditTypeText(undefined)).toBe('-')
    expect(creditUnit('STUDY_HOURS')).toBe('学时')
    expect(creditUnit('A')).toBe('分')
    expect(creditUnit(undefined)).toBe('分')
  })
})

describe('状态文案与边界', () => {
  it('活动状态文案', () => {
    expect(activityStatusText(0)).toBe('待审核')
    expect(activityStatusText(1)).toBe('已通过')
    expect(activityStatusText(5)).toBe('已取消')
    expect(activityStatusText(99)).toBe('99')
    expect(activityStatusText(undefined)).toBe('-')
  })

  it('报名状态文案', () => {
    expect(signUpStatusText(0)).toBe('待审核')
    expect(signUpStatusText(3)).toBe('已签到')
    expect(signUpStatusText(4)).toBe('爽约')
    expect(signUpStatusText(5)).toBe('已驳回')
    expect(signUpStatusText(undefined)).toBe('-')
  })

  it('签到状态与类型文案', () => {
    expect(checkInStatusText(1)).toBe('正常')
    expect(checkInStatusText(4)).toBe('无效')
    expect(checkInStatusText(undefined)).toBe('-')
    expect(checkInTypeText(1)).toBe('扫码')
    expect(checkInTypeText(4)).toBe('补签')
    expect(checkInTypeText(null as unknown as number)).toBe('-')
  })

  it('审计操作类型文案', () => {
    expect(operationTypeText('CREATE')).toBe('新增')
    expect(operationTypeText('LOGIN')).toBe('登录')
    expect(operationTypeText('UNKNOWN')).toBe('UNKNOWN')
    expect(operationTypeText(undefined)).toBe('-')
  })
})

describe('通用工具', () => {
  it('formatRemaining 名额计算', () => {
    expect(formatRemaining(0, 10)).toBe('不限')
    expect(formatRemaining(10, 3)).toBe('7')
    expect(formatRemaining(5, 9)).toBe('0')
    expect(formatRemaining(undefined, undefined)).toBe('不限')
  })

  it('combineDateTime 组合日期时间', () => {
    expect(combineDateTime('2026-12-27', '20:30')).toBe('2026-12-27 20:30:00')
    expect(combineDateTime('2026-12-27', '20:30:45')).toBe('2026-12-27 20:30:45')
    expect(combineDateTime('', '20:30')).toBe('')
  })

  it('isBlank 空值判断', () => {
    expect(isBlank(null)).toBe(true)
    expect(isBlank(undefined)).toBe(true)
    expect(isBlank('   ')).toBe(true)
    expect(isBlank('x')).toBe(false)
    expect(isBlank(0)).toBe(false)
  })

  it('stripEmptyParams 剔除空串/null/undefined', () => {
    expect(stripEmptyParams({ a: '', b: null, c: undefined, d: 0, e: 'x' })).toEqual({ d: 0, e: 'x' })
  })
})
