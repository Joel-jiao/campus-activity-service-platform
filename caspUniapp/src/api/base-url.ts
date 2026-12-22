// baseURL 按【端 × 环境】二维配置：仅静态引用 import.meta.env 的固定键（编译期替换），
// 不使用 Node 全局 process 的环境变量，也不使用 import.meta.env 的动态键名（小程序真机无 process，动态键无法静态替换）。
let baseUrl = ''

// #ifdef H5
baseUrl = import.meta.env.VITE_API_BASE_URL_H5
// #endif

// #ifdef MP-WEIXIN
baseUrl = import.meta.env.VITE_API_BASE_URL_MP
// #endif

export const BASE_URL = baseUrl
