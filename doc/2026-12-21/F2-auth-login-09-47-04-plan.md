# F2 鉴权与登录 · 门禁 G-F2 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F2**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.4 §4 F2、§3.3-9/§6.2；交付规程 `.trae/skills/casp-stage-workflow`；[agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) 仅适用 §8 禁止事项与红线精神） |
| 主题前缀 | `F2-auth-login-09-47-04`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-21/` |
| 编写时间 | 2026-12-21 09-47-04（Git Bash `date "+%H-%M-%S"`） |
| 入口条件 | F1 已完成（2026-12-21）：`src/api/generated`（103 models）+ `src/api/modules/*`（65 端点，含 `user.ts`/`wx.ts`）+ `src/api/index.ts`；`http.ts`（token 注入 / `code===0` 解包 / `40100` 清 token / `requestBinary`）+ `token.ts`（`casp_login_token`）+ `base-url.ts`；G-F1-1～5 全达成。实测：HEAD `3173ee8`、status 149 行、8101 未运行（jar 136,032,159 B 现存）、MySQL 3306 + Redis 6379 存活、Node v24.23.0 / npm 11.21.3 |
| 出口门禁 | **G-F2**（根 plan §4 F2 四条 + 本轮新增回归判据 G-F2-5，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**；批准后写同前缀 task 并进入 build；本轮不改代码、不装依赖、不回写根 plan（回写为 build 完成后的强制动作，v3.4 → v3.5） |
| 上游交接 | [F1 build](./F1-api-layer-09-00-43-build.md) §10 对 F2 交接 5 条 · [F1 plan](./F1-api-layer-09-00-43-plan.md) §8 · [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) §3.4/§3.5/§4（鉴权、错误码、登录流程）· [R9 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md) T-DL09/T-DL16（后端 wx 全链路与真实联调已验证） |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（实测，带依据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | 本阶段以「页面 + 状态 + 守卫」为主，但需账号登录正向/负向与小程序绑定取证；`/user/register` 匿名可写，`/user/ban`、`/user/delete` 属管理端（F4 范围，不碰）；F1 因安全钩子拦截注册/登录 API 改用 SQL 夹具（DV-F1-02） | 零 DDL、零物理删除、不执行 `sql/create_table.sql`；优先复用 F0/F1 已验证的 `fx` 夹具范式（前缀+时间戳，逻辑删除，Redis 显式 DEL，禁 FLUSHDB）；保留账号 id=1/2/4/5 与种子数据不触碰；证据落 `target/fx-http/`（`F2-` 前缀）；不停 MySQL/Redis；不执行任何用户写接口（`/user/register`、`/user/ban`、`/user/delete`）以免触发钩子与脏数据 |
| **D-1** | 状态管理选型（Pinia vs 轻量 store） | 根 plan §8.2-3「状态管理是否引入 Pinia」列为待决策；`package.json` 无 pinia；F2 需跨页面共享「当前用户 / 登录态 / 角色 / needBind」。引入 Pinia 需新增依赖 + `main.ts` 注册；轻量方案为模块级 reactive store | **不引入 Pinia**（延续 F1 D-13「不新增无关依赖」纪律）：新增 `src/stores/user.ts`，用 Vue `reactive` 实现模块单例 `useUserStore`（state: profile / role / needBind / restored；actions: `restore`/`setLogin`/`setNeedBind`/`clear`）；F3/F4 页面规模扩大后可在后续阶段评估升级 Pinia（登记为待决策，不在 F2 引入） |
| **D-2** | 路由守卫实现方式（uni-app 无 vue-router） | uni-app 页面路由由 `pages.json` 管理，无 vue-router 的 `beforeEach`；需在页面 `onLoad`/`onShow` 校验登录态。F0 探针页为启动页 `pages/index/index`；F2 新增登录/绑定/个人中心页需改 `pages.json` | 采用「**统一守卫工具 + 页面显式调用**」：`src/utils/auth.ts` 提供 `requireLogin(redirectUrl)` / `requireRole(role)`，内部读 `tokenStore` + `useUserStore`，未登录 `uni.reLaunch` 到登录页；在受保护页面 `onLoad` 调用；**不使用 `uni.addInterceptor` 全局拦截**（避免影响匿名页与文档/支付等系统路由）；`App.vue onLaunch` 做登录态恢复（`getLoginUser()` 成功→恢复 store，40100→清态） |
| **D-3** | 40100/40330/40331/40337 错误码处理归属 | `http.ts` 已在 `code===40100` 时 `tokenStore.clear()`（F0 门禁）；40330（wx 未开启）/40331（code 无效或重放）/40337（绑定失败）为 wx 专属。`utils/notify.ts` 仅 `uni.showToast`（用后端 message） | **分层处理**：`http.ts` 保持现状不改行为（仅清 token，`40100` 不再加跳转逻辑，避免循环依赖）；新增 `src/utils/auth.ts` 的 `handleAuthError(err)` 将 40100→跳登录/引导重新 `wx.login`、40330→提示「小程序登录未开启」并隐藏 wx 入口、40331→提示重新登录、40337→展示后端 message；业务页面 catch 后调用；`notify.ts` 保持不变 |
| **D-4** | 小程序登录链路的取证形态（stub vs 真实 code） | 根 plan §4 F2 门禁字面要求「小程序真实 code 登录 `code=0`、同 code 重放 `40331`、绑定成功后 `needBind=false`、登出后旧 token `40100`」；R9 T-DL09（stub 全链路）与 T-DL16（真实 code 实联）已在**后端 HTTP 层**验证并关闭 TD-21；本机安全钩子会拦截命令内明文口令/凭据（DV-F1-02），真实凭据无法在本轮命令中注入；`CASP_WX_ENABLED` 当前默认 `false` | **双轨取证**：① 前端逻辑全链路用 **stub 模式**（`CASP_WX_ENABLED=true` + `CASP_WX_STUB_ENABLED=true`，stub code 格式见 R9 build §12）在 H5 dev + 小程序模拟器上验证 `login→session→bind→logout` 与全部负向（40331 重放、40337 错密、40330 开关关闭、40100 旧 token），作为 F2 可重复门禁证据；② **真实 code 端到端**沿用 R9 T-DL16 已关闭结论（后端层真实联调），前端层真实 code 补测并入 §6.3 F6 门禁，与 G-F0-4 同口径由用户裁决放行（本轮不注入真实凭据、不产生口令字面值）；门禁 G-F2-2 以 stub 证据判定，真实 code 项标注「继承 R9 + 顺延 F6」 |
| **D-5** | 页面清单与入口布局 | `pages.json` 当前仅 `pages/index/index`（F0 探针页）；F2 需新增账号登录页、小程序登录/绑定页、个人中心页；探针页须保留（F0 能力不回退） | 新增 3 页：`src/pages/login/index.vue`（账号注册/登录，双端）、`src/pages/wx-login/index.vue`（小程序登录 + 绑定，`#ifdef MP-WEIXIN`）、`src/pages/mine/index.vue`（当前用户/登出/角色展示）；启动页保留探针页并在其上加入口按钮（不删 F0 能力）；`pages.json` 注册 3 页；不做 TabBar（F3/F4 再定） |
| **D-6** | `getPhoneNumber` 入口与隐私协议 | 前端开发文档 §4.2/§6.3：真实 `getPhoneNumber` code 未联调、微信公众平台隐私协议未声明；R9 TD-21 残余边界明确「手机号成功路径未覆盖」 | F2 在 `wx-login` 页**仅保留手机号入口的占位与注释说明**，按钮默认 `v-if="false"` 隐藏（不触发 `wx.getPhoneNumber`，避免无隐私协议调用失败）；`wx.ts` 的 `phone()` 封装已在 F1 就绪，F2 不调用；真实手机号补测并入 §6.3 F6 门禁（需账号方提供隐私协议 + 真机 code） |
| **D-7** | 手机号/口令等凭据的取证边界 | 红线：密钥/token/口令/手机号不得入日志、审计、证据或仓库文件；F1 DV-F1-02 已因安全钩子改夹具 | 所有登录取证只记「code/message/id/userRole/needBind/token 长度与存在性」；token 仅内存流转、用完显式 DEL；证据不留手机号、口令、session_key；如安全钩子拦截页面自动化输入口令，退化为「后端层继承 R9 证据 + 前端层用 stub 夹具令牌验证守卫/状态」，并登记 DV |
| **D-8** | 本次不做范围（防蔓延） | 根 plan §8.3 / F1 D-15 | 不做页面业务交互（F3/F4）、不做学生端/管理端业务页、不做导出落盘/上传 UI、不引入 Pinia/UI 库/测试框架、不改后端（含 `CASP_WX_ENABLED` 配置文件，仅以启动参数注入）、不注入真实微信凭据、不 `git commit`、不重新 `gen:api`（F1 产物已就绪） |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 建立跨页面**用户态 store**（`src/stores/user.ts`）与**登录态恢复**机制（`App.vue onLaunch`），双端统一以 `X-Login-Token` 为鉴权主链路（H5 不新增 Cookie 兜底逻辑，避免通道误判）。
2. 实现**账号注册/登录/登出/当前用户**页面与**小程序 `wx.login`→`login`→`session`→`bind`→`logout`** 全链路页面（分端条件编译）。
3. 实现**守卫与错误码处理**：`40100` 跳登录 / 重新登录、`40101` 隐藏入口、`40330`/`40331`/`40337` 分码提示；`needBind=true` 强制引导绑定。
4. 以可复核证据通过 G-F2 四条门禁 + 回归判据，并回写《前端开发文档》§4 与根 plan。

### 1.2 G-F2 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F2-1** | 账号登录正向 + 错误密码负向：复用 `user.ts` 模块，登录成功 `code=0` 且 token 注入生效；错误密码返回后端 message 且不清已登录态 | `F2-T04-login-*.txt`（H5 dev 浏览器自动化页面快照 + 后端响应摘要，口令不落盘）；`F2-T04-type-check` 等回归 |
| **G-F2-2** | 小程序全链路（stub 模式）：`login` code=0、同 code 重放 `40331`、`session` 成功后 `needBind=false`（绑定后）、`logout` 后旧 token `40100`；开关关闭时 `40330` 提示正确 | `F2-T05-wx-*.txt`（小程序模拟器 + H5 dev 双端页面快照 / 响应摘要）；真实 code 项继承 R9 T-DL16 + 顺延 F6（build 标注边界） |
| **G-F2-3** | 小程序端登录态**不依赖 cookie/session**：仅 `X-Login-Token` 请求头即可完成 `getLoginUser`/`session`/业务读，禁用 `document.cookie` 读写 | `F2-T06-no-cookie.txt`（源码扫描 `document.cookie`/`JSESSIONID` 0 命中 + 双端运行态快照）；守卫工具调用清单 |
| **G-F2-4** | 登录态恢复与守卫：`App.onLaunch` 用 `getLoginUser()` 恢复；未登录访问受保护页 `reLaunch` 到登录页；`40100` 统一清 token 并跳登录 | `F2-T07-guard.txt`（页面快照 + 守卫调用记录 + `http.ts` 40100 行为未改证据） |
| **G-F2-5** | 回归判据（本轮新增）：`vue-tsc --noEmit` 0 error；`build:h5` 与 `build:mp-weixin` 成功；`src/**` 零 `process.env`；`src/api/generated` 未改（SHA256 与 F1 一致）；F0 探针页能力不回退 | `F2-T08-type-check.log`、`F2-T08-build-h5.log`、`F2-T08-build-mp.log`、`F2-T08-scan.txt`、`F2-T08-generated-sha.txt` |

> 任一判据未达成必须在 build §0 如实标注；未达成不得进入 F3。

### 1.3 明确不在本阶段范围（防蔓延）

- 学生端业务页（活动/报名/签到/评价/学分/通知/上传）与发起人/管理端页面（F3/F4）。
- 导出分端落盘、上传 UI（F4/F3）、TabBar/UI 组件库、Pinia、测试框架、eslint。
- 真实微信凭据注入、真实 `getPhoneNumber` code、微信公众平台隐私协议/合法域名（F6/账号方）。
- 用户写接口（`/user/register`、`/user/ban`、`/user/delete`、`/user/update` 等）的页面调用（F3/F4 管理端）。
- 后端任何改动（含 `CASP_WX_ENABLED` 配置文件）、重新 `gen:api`、`git commit`。

---

## 2. 现状核对结论（2026-12-21 实测，事实与设计分离）

### 2.1 仓库 / 环境 / Git / 进程

| 项 | 实测事实 |
| --- | --- |
| Git | HEAD `3173ee8`（`docs: 补充 P0-03 Git 基线已完成记录`）；`git status --short` 149 行（含 F0/F1 未提交产物）；未 commit |
| 工具链 | Node v24.23.0 / npm 11.21.3；`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS strict；`openapi-typescript-codegen@0.32.0`；无 pinia |
| 进程/端口 | 8101 未 LISTENING（jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B，2026-12-18 14:04）；MySQL 3306（PID 8164）、Redis 6379（PID 41136）存活 |
| 目录 | `doc/2026-12-21/` 现有 F1 三件套 + 上次对话记录；`target/fx-http/` 现有 34 个 `F1-*` 证据 + 31 个 `F0-*` 证据 |

### 2.2 前端代码盘点（可复用资产，带路径）

| 资产 | 事实 |
| --- | --- |
| API 模块 | `src/api/modules/user.ts`：`userRegister`/`userLogin`/`userLogout`/`getLoginUser`/`updateMyUser` 等 14 函数；`src/api/modules/wx.ts`：`login`/`session`/`bind`/`phone`/`logout` 5 函数（body 参数名 `code`/`studentNo`/`password` 已归一化，见 F1 §10.8） |
| 请求层 | `src/api/http.ts`：`request/get/post/requestBinary`；`code===0` 解包；`40100` 清 token（无跳转，留给业务层）；`X-Login-Token` 注入；`BASE_URL + url`（BASE_URL 已含 `/api`） |
| token | `src/api/token.ts`：`casp_login_token`，`get/set/clear`，uni storage，不依赖 Cookie/Session |
| 类型 | `src/api/generated/models/LoginUserVO.ts`（`id/userRole/loginToken?/...`，id 为 string）；`WxMiniLoginVO`（`loginToken?/needBind?/needPhone?/userId?/userInfo?`）、`WxMiniSessionVO`（`userId?/needBind?`）、`WxMiniBindVO`（`userId?`）、`WxMiniPhoneVO`（`phone?`） |
| 工具 | `src/utils/notify.ts`：`errorToast`（用后端 message）/`successToast`；`src/api/base-url.ts` 端×环境二维 |
| 页面 | `src/pages.json` 仅 `pages/index/index`（F0 探针页：分类/登录/当前用户/登出/清 token 5 按钮，双端运行态已验证）；`src/App.vue` 空生命周期；`src/main.ts` 仅 `createSSRApp`，无 store 注册 |
| 缺口 | 无 `src/stores/`、无 `src/utils/auth.ts`、无登录/绑定/个人中心页、无守卫、无路由恢复逻辑 |

### 2.3 后端接口事实（只读，不改）

| 项 | 事实 |
| --- | --- |
| 鉴权 | token 通道（`casp:auth:token:{token}`，TTL 604800s）+ session 兜底；取登录态 token 优先；`userRole` = `user`/`admin`/`ban`；未登录 `40100`、角色不足 `40101`（前端开发文档 §3.4） |
| 账号登录 | `POST /user/register`→id string；`POST /user/login`→`LoginUserVO`（含 loginToken）；`GET /user/get/login`→`LoginUserVO`（不含 token）；`POST /user/logout`→boolean（前端开发文档 §4.1） |
| 小程序 | `POST /wx/mini/login`（body `{code}`）→ `WxMiniLoginVO`；`POST /wx/mini/bind`（body `{studentNo,password}`，带 token）→ `WxMiniBindVO`；`POST /wx/mini/phone`（body `{code}`，带 token）；`GET /wx/mini/session`（带 token）→ `WxMiniSessionVO`；`POST /wx/mini/logout`（带 token）。code 一次性（重放 `40331`）；bind 10 分钟最多 5 次（超限 `40337`）；`/wx/**` 不写审计（前端开发文档 §4.2） |
| 错误码 | 40100/40101/40330/40331/40332/40333/40334/40335/40336/40337/40000/50000/50002（前端开发文档 §3.5） |
| 开关配置 | `casp.wx.enabled` 默认 false（`CASP_WX_ENABLED` 覆盖）；`stub-enabled` 默认 false（`CASP_WX_STUB_ENABLED`，prod 启用拒绝启动）；`appid/secret` 由 `WX_MINI_APPID`/`WX_MINI_SECRET` 注入；关闭时 `/wx/**` 返回 40330（`application.yml` L114-129） |
| 上游联调结论 | R9 T-DL09：stub 全链路（login 首建/复登、40331 重放、40337 错密、40336 已绑、session、bind 合并、logout 后 40100、Redis 登出清 key）PASS；T-DL16：真实 code 实联（login/session/bind/logout + 40331）PASS，TD-21 关闭，残余边界为 `getPhoneNumber` 成功路径（R9 build §4/§9） |

### 2.4 上游交接接收

| 上游结论（F1 build §10） | F2 接收口径 |
| --- | --- |
| 接口层就绪，复用 `user`/`wx` 模块 | F2 页面直接调用模块函数，不重写请求、不改生成物 |
| 类型口径：ID/计数 string、日期 string、状态 number | 页面展示直接用字符串，不 `Number(id)` |
| `/wx/mini/*` body 参数名 `request`、登录接口 `loginToken` 仅登录返回 | 页面按 F1 归一化后的 `code`/`studentNo`/`password` 组装；`getLoginUser` 不依赖 loginToken |
| 40100/40101/40330/40331/40337 在 `http.ts` + 业务层 | `http.ts` 不改；业务层 `auth.ts` 分码处理（D-3） |
| 遗留：真机 `.env`、appid、导出落盘、上传 UI、Pinia | Pinia 本轮不引入（D-1）；真机/appid/导出/上传继续挂 F4/F6；`.env` 真机验证挂 F6 |

---

## 3. 技术方案

### 3.1 用户态 store（`src/stores/user.ts`，D-1）

```ts
import { reactive } from 'vue'
import { getLoginUser } from '@/api/modules/user'
import { tokenStore } from '@/api/token'

interface UserState {
  profile: LoginUserVO | null
  role: string
  needBind: boolean
  restored: boolean
}

const state = reactive<UserState>({ profile: null, role: '', needBind: false, restored: false })

export function useUserStore() {
  return {
    state,
    async restore(): Promise<void> {
      if (!tokenStore.get()) { state.restored = true; return }
      try {
        const u = await getLoginUser()
        state.profile = u; state.role = u.userRole ?? ''; state.restored = true
      } catch { tokenStore.clear(); state.profile = null; state.role = ''; state.restored = true }
    },
    setLogin(u: LoginUserVO): void { state.profile = u; state.role = u.userRole ?? '' },
    setNeedBind(v: boolean): void { state.needBind = v },
    clear(): void { state.profile = null; state.role = ''; state.needBind = false; state.restored = false },
  }
}
```

- 模块单例（非 `createPinia`），页面 `import { useUserStore }` 即得共享状态；`main.ts` 不注册插件。
- token 真值仍在 `tokenStore`；store 只镜像用户资料与角色，避免双写 token。

### 3.2 守卫与错误码工具（`src/utils/auth.ts`，D-2/D-3）

```ts
export function requireLogin(redirectUrl = '/pages/login/index'): boolean {
  if (tokenStore.get()) return true
  uni.reLaunch({ url: redirectUrl })
  return false
}
export function requireRole(role: string): boolean {
  if (!requireLogin()) return false
  if (useUserStore().state.role !== role) { errorToast(new ApiError(40101, '无权限')); return false }
  return true
}
export function handleAuthError(err: unknown, wx = false): void {
  if (!(err instanceof ApiError)) { errorToast(err); return }
  switch (err.code) {
    case 40100: tokenStore.clear(); useUserStore().clear(); uni.reLaunch({ url: '/pages/login/index' }); break
    case 40330: errorToast(err); /* 隐藏 wx 入口 */ break
    case 40331: errorToast(err); wx && uni.reLaunch({ url: '/pages/wx-login/index' }); break
    case 40337: errorToast(err); break
    default: errorToast(err)
  }
}
```

- 页面 `onLoad` 先 `requireLogin()`，catch 中的 `ApiError` 交 `handleAuthError`；`http.ts` 不改行为。
- 40101 仅在管理端入口（F4）使用 `requireRole`，F2 只提供工具不接业务页。

### 3.3 登录态恢复（`src/App.vue onLaunch`，D-2）

```
onLaunch:
  #ifdef H5
  await useUserStore().restore()          // getLoginUser()；40100 → 清态（http.ts 已清 token）
  // H5 不读写 document.cookie（D-2/根 plan §3.3-9 推荐双端统一 token）
  // #endif
  #ifdef MP-WEIXIN
  if (tokenStore.get()) await useUserStore().restore()
  else 静默 wx.login → wx.login() → store.setLogin + setNeedBind(needBind)  // 不强制跳页，由首页引导
  // #endif
```

- 恢复失败不阻塞启动（catch 清态）；`needBind=true` 时由 `wx-login` 页拦截引导绑定。

### 3.4 页面与交互（D-5/D-6）

| 页面 | 端 | 关键交互 | 状态/守卫 |
| --- | --- | --- | --- |
| `src/pages/login/index.vue` | 双端 | 账号 + 口令输入 → `userLogin()` → `tokenStore.set(loginToken)` + `store.setLogin()` → `reLaunch` 探针页/我的页；注册入口（可选，复用 `userRegister`，但本轮不调写接口，D-0/D-8）；错误密码 → `handleAuthError` | 匿名页；已登录可跳过 |
| `src/pages/wx-login/index.vue` | 仅 MP-WEIXIN | `uni.login()`→`code`→`wx.login({code})`→存 token + `setNeedBind`；`needBind=true` 显示学号/口令 → `wx.bind()` → 成功后 `wx.session()` 校验 `needBind=false` → `store.setNeedBind(false)`；`wx.logout()` → 清 token/store；手机号入口 `v-if=false` 隐藏（D-6） | 匿名页；`needBind` 拦截；40330/40331/40337 分码提示；code 一次性，重放重新 `uni.login()` |
| `src/pages/mine/index.vue` | 双端 | 展示 `store.state.profile`（id/userName/userRole/studentNo）；`getLoginUser()` 刷新；`userLogout()`（H5）/ `wx.logout()`（MP，条件编译）→ 清 token/store → `reLaunch` 登录页 | `onLoad` 调 `requireLogin()`；未登录跳登录 |
| `src/pages/index/index.vue`（F0 探针页） | 双端 | 保留 5 按钮；追加入口按钮：登录 / 小程序登录（MP）/ 我的 | 不删 F0 能力；登录态徽标读 store |

- 所有页面用 `uni.showToast`（`notify.ts`）提示；输入校验（空值）用 `ApiError(40000, ...)` 交 `handleAuthError`。
- 条件编译：`#ifdef MP-WEIXIN` 包裹 wx 专属按钮与调用；`#ifndef MP-WEIXIN` 隐藏 wx 入口（H5 侧不显示）。
- 不做 TabBar；页面跳转用 `uni.navigateTo`/`uni.reLaunch`。

### 3.5 类型对齐与纪律（继承 F1）

- ID 一律 string；日期字符串直显；状态 number；`/wx/mini/*` 用生成模型（`WxMiniLoginRequest` 等），不手写字段。
- 只 `import type` 生成模型；运行走 `http.ts`；不在 `generated/` 新增/修改文件；不重跑 `gen:api`。
- 页面不直接 `uni.request`（仅 `http.ts` 与 `modules/file.ts` 允许）；F2 不新增直接请求。

---

## 4. 数据、环境与清理方案

- **零 DDL / 零物理删除**；不执行 `sql/create_table.sql`。
- **写库**：本轮默认不调用 `/user/register`（安全钩子 + 脏数据，D-0/D-8）；登录正向用 F0/F1 已验证的 `fx` 夹具范式——若需新账号，走「SQL INSERT fx 前缀用户（口令占位、不可登录）+ Redis 令牌」夹具（DV-F1-02 先例，经用户本 plan 批准授权），阶段末带主键+前缀条件逻辑删除 + 显式 DEL token 键；或复用 F0 已清理的账号范式（重新建、重新清）。
- **stub 模式启动**：`CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 启动现有 jar（dev，不重新打包、不 `mvn clean`）；stub code 格式见 R9 build §12（`stub|<openid>||n1`、`stub-phone|<手机号>|n1`）。手机号 stub code 仅用于后端层验证，不在前端页面触发（D-6）。
- **清理**：fx 账号 `UPDATE user SET deleteTime=NOW() WHERE id=<fxId> AND userAccount LIKE 'fx%' AND deleteTime IS NULL`（先 SELECT 计数、记录影响行数、残留 0）；Redis `DEL casp:auth:token:{token}` 与 `casp:wx:sess:idx:{id}`（禁 FLUSHDB，记录 DBSIZE 前后）；停自建 jar 确认 8101 FREE；MySQL/Redis 保持存活。
- **对账**：活跃计数回到基线（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426）；`operation_log` 只增（记录入口值与终态值）。
- **凭据**：token/口令仅内存流转，证据只记存在性与长度；结束前复扫 `target/fx-http/**` 与 `caspUniapp/**` 口令字面值与非空 token 0 命中。

---

## 5. 测试与取证计划

F2 不引入测试框架；验证 = 模块复用 + 页面自动化（H5 dev 浏览器快照 + 小程序模拟器）+ 静态核对 + 回归。证据目录 `target/fx-http/`，文件名 `F2-` 前缀。

| 编号 | 场景 | 动作 | 期望 | 证据 |
| --- | --- | --- | --- | --- |
| T-F2-00 | 基线 | node/npm、git HEAD/status、8101/3306/6379、jar、`src` 文件清单、`pages.json`、DB 计数、Redis DBSIZE 快照 | 与 §2 一致 | `F2-T00-baseline.txt` |
| T-F2-01 | 静态核对 | 扫描 `src/**` 无 `document.cookie`/`JSESSIONID`、无越界 `uni.request`、无 `process.env`；核对 `generated/` SHA256 与 F1 一致 | 0 命中 / SHA 一致 | `F2-T01-scan.txt` |
| T-F2-02 | 账号登录正向/负向（H5） | H5 dev server + 浏览器自动化：输入 fx 账号+口令登录（复用 F0 范式，口令不落盘）→ `getLoginUser` → 错误密码输入 → 页面快照 | 正向 code=0、token 有、当前用户 id 一致；负向展示后端 message、不清已登录态 | `F2-T04-login-h5.txt` |
| T-F2-03 | 小程序全链路（stub，双端） | stub jar 启动；MP 模拟器 + H5 dev 浏览器：wx.login→login→session→bind→logout；重放 code→40331；错密→40337；旧 token→40100 | 各步 code/needBind 符合 R9 T-DL09；双端快照一致 | `F2-T05-wx-*.txt` |
| T-F2-04 | 开关关闭（40330） | 默认 jar（不开 wx）启动，访问 wx-login 页点登录 | 提示「小程序登录未开启」、wx 入口隐藏 | `F2-T05-wx-disabled.txt` |
| T-F2-05 | 无 cookie 验证 | 抓取 wx 登录/会话运行态 + 源码扫描 | `document.cookie`/`JSESSIONID` 0 命中；仅 token 头可用 | `F2-T06-no-cookie.txt` |
| T-F2-06 | 守卫/恢复 | 未登录访问 mine → 跳登录；登录后 onLaunch 恢复 profile；40100 后清态跳登录 | 跳转与 store 状态正确 | `F2-T07-guard.txt` |
| T-F2-07 | 回归 | `type-check` + `build:h5` + `build:mp-weixin` | 0 error / EXIT=0 | `F2-T08-type-check.log`、`F2-T08-build-*.log` |
| T-F2-08 | 清理对账 | 停 jar、fx 逻辑删除、Redis DEL、DB 计数、凭据复扫 | 8101 FREE、残留 0、基线一致、凭据 0 | `F2-T11-*.txt` |

> 真实 code 端到端：继承 R9 T-DL16（后端层已 PASS），前端层真实 code 补测顺延 F6 §6.3（D-4）。浏览器自动化截图不可用时，以页面快照文本 + 后端响应摘要为证据（F0 T-F0-06～08 同口径）。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| 安全钩子拦截口令/凭据（DV-F1-02 重现） | 账号登录正向/小程序绑定取证无法用真实凭据 | 优先 stub + SQL 夹具令牌；口令仅内存；如需真实 code 则顺延 F6 由用户裁决；登记 DV |
| 小程序 end-to-end 只用 stub，真实链路未在本轮前端重放 | 门禁字面「真实 code」未完全满足 | 继承 R9 T-DL16 后端层结论 + 顺延 F6 前端补测（D-4），build §0 如实标注「条件达成」 |
| `uni.addInterceptor` 全局守卫误伤匿名页/系统路由 | 探针/文档页被拦截 | 不用全局拦截，页面显式调用 `requireLogin`（D-2） |
| `http.ts` 40100 加跳转导致循环依赖/重复跳 | 登录页自身请求 40100 死循环 | 不改 `http.ts`，业务层 `handleAuthError` 统一跳（D-3） |
| 页面改 `pages.json` / 新增页破坏 F0 探针页 | F0 能力回退 | 保留探针页为启动页，仅加入口按钮；回归含 F0 能力核对 |
| 登录态双写（tokenStore + store）不同步 | 登出后 store 仍显示已登录 | token 真值仅在 tokenStore，store 只镜像 profile；`handleAuthError`/登出统一清两处 |
| 凭据/手机号入证据 | 红线违规 | 证据只记存在性/长度；收尾复扫 0 命中 |
| 范围膨胀（提前做 F3/F4） | 阶段失焦 | D-8 + §1.3；task 逐条对照 |

**回滚点**：新增文件（stores/auth/3 页）删除即回滚；`pages.json`/`App.vue`/探针页改动按 F0 状态还原（git diff 可对账）；数据仅 fx 逻辑删除（无需物理回滚）；Redis 仅显式 DEL；jar 停止即可。不 commit。

**偏差通道**：统一编号 `DV-F2-NN`，登记在 build §9（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界），必要时回写根 plan §2.3/§12。预留：安全钩子退化、真实 code 顺延 F6、浏览器自动化截图不可用、页面自动化受限改静态核验。

---

## 7. 验收命令与证据清单

```powershell
# 环境与基线（在仓库根）
node -v; npm -v; git log --oneline -3; git status --short | wc -l
netstat -ano | Select-String ":8101|:6379.*LISTENING"
Get-ChildItem caspUniapp\src -Recurse -File | Select-Object FullName,Length

# 静态核对（在 caspUniapp/）
Select-String -Path src\**\*.ts,src\**\*.vue -Pattern 'document.cookie','JSESSIONID','process.env','uni.request('
Get-FileHash src\api\generated\**\*.ts -Algorithm SHA256   # 与 F1 基线一致

# 后端（不重新打包）：默认 jar 验 40330；stub jar 验全链路
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar                         # 默认（wx 关）
$env:CASP_WX_ENABLED="true"; $env:CASP_WX_STUB_ENABLED="true"
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar                         # stub（全链路）

# 前端运行态
npm run dev:h5            # 浏览器自动化（页面快照文本）
npm run dev:mp-weixin     # 微信开发者工具模拟器自动化
npm run type-check; npm run build:h5; npm run build:mp-weixin

# 收尾：停 jar → 8101 FREE → fx 逻辑删除 → Redis DEL → DB 对账 → 凭据复扫
```

证据目录：`target/fx-http/`（`F2-` 前缀，沿用 F1 证据规范；凭据类临时文件不入证据，收尾复扫）。

---

## 8. 对 F3（学生端核心业务）的交接备忘（plan 预判，build 定稿）

1. **可直接复用**：`src/stores/user.ts`（用户态）、`src/utils/auth.ts`（守卫/错误处理）、`src/pages/mine/index.vue`（个人中心）、登录/绑定页；F3 页面 `onLoad` 调 `requireLogin()` 即可。
2. **鉴权口径**：双端统一 `X-Login-Token`；`40100` 清 token 跳登录、`40101` 用 `requireRole('admin')` 隐藏入口（F4）；token 真值只在 `tokenStore`。
3. **页面清单**：F2 新增 3 页 + 探针页入口；F3 在其上接活动/报名/签到/评价/学分/通知页，建议 F3 起引入 TabBar（届时再决策）。
4. **F2 遗留待办**：真实微信 code 前端补测 + 手机号 `getPhoneNumber` 正向（均并入 §6.3 F6）、小程序真机 `.env` 验证（F6）、appid 三处不一致（D-7）、Pinia 升级评估（页面规模扩大后）。
5. **可复用资产**：`target/fx-http/F2-*` 证据规范、`F2-T01-scan.txt` 静态核对脚本思路、`auth.ts` 分码处理范式。
