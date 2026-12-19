# QQ Module SDK

面向 QQ / TIM Xposed 模块的 Kotlin SDK。把各模块重复实现的宿主适配与通用能力收拢为一套稳定契约：

```
模块 → 调用 SDK → QQ 最终实现
```

当前处于 M2/M3 阶段：纯 JVM 核心（`sdk/api`、`sdk/hook`、`sdk/event`、`sdk/core`、`sdk/store`、`sdk/feature`、`sdk/task`、`sdk/qq-protocol`、`sdk/test`、`sdk/annotations`、`sdk/processor`、`sdk/stubs`）与 Android 侧 `sdk/hook-legacy`、`sdk/hook-libxposed`、`sdk/runtime`、`sdk/store-android`、`sdk/qq`、`sdk/qq-ui`、`sdk/dexkit` 已落地。`samples/demo-module` 通过一次 `SdkRuntime.install` 完成 Bootstrap、配置存储、EventBus、TaskScheduler、FeatureRegistry/FeatureLifecycle 与首帧后阶段接线，并在 QQ 设置页顶部注入「SDK 调试」入口，打开进程内调试面板：运行状态、功能开关、选项编辑，以及账号/群列表/群成员、事件总线、协议编解码（WUP/OIDB）、配置备份/监听/迁移、任务调度、DexKit 会话、启动阶段序列、宿主 Toast、Dry-Run 便捷 API、协程调度与消息元素映射自检；消息菜单中也注入了可点击的「SDK 调试」项。121 个单测通过、示例 APK 可构建。反射网关现覆盖文本/At/图片/语音/视频/文件/回复/卡片元素发送、好友判断/好友列表、群列表、撤回、全员禁言、成员禁言/踢人/设管理/改名片、异步群成员列表与禁言列表（`SdkCallback`）、拍一拍/名片赞、`MessageService` 便捷发送（图片/语音/视频/文件/卡片/引用回复/艾特）与本地 JSON 灰条；`QqMessageMapper` 支持 At / 语音 / 回复映射；`sdk/qq-ui` 的 `QqMenuInjector` 用 DexMaker 运行时生成宿主抽象菜单项子类并 hook AIO 内容组件菜单列表；`sdk/store` 提供 `ObservableConfigStore` 与版本化 `ConfigMigrations`；`sdk/runtime` 提供 `SdkRuntime` 门面与 `ModuleScope` 协程作用域；测试含 6 条架构守卫并接入 GitHub Actions CI；`sdk/runtime` 提供 `HostResources` 宿主资源解析；`FeatureLifecycle` + `AndroidActivityTracker` + `AndroidFirstFrameAwaiter` 已接入 demo，CRITICAL/EARLY 同步安装、DEFERRED/BACKGROUND 在首帧后执行；仍待完善：AIO 视图/灰条宿主注入、MMKV 后端、Maven/Dokka/R8 发布工程化、libxposed 单测、Zygisk 引擎（计划后置）；引擎、Bootstrap、设置入口、DexKit 与反射网关均待 QQ/TIM 真机验证。

## 身份

| 项 | 值 |
|---|---|
| 项目名 | `qq-module-sdk` |
| SDK 包名 | `com.yuinijika.qq-module-sdk` |
| JVM 包根 | `com.yuinijika.qqmodulesdk`（JVM 包名不允许 `-`，统一去掉连字符） |
| 语言 / 平台 | Kotlin / Android |
| 许可证 | [MIT](./LICENSE) |

## 文档

文档只在线上维护，与 XBase 相同：**QQ模块开发文档** 分区 <https://blog.miomoe.cn/docs/qq-module/index>。

| 页面 | 内容 |
|---|---|
| [综述](https://blog.miomoe.cn/docs/qq-module/index) | 定位、目标链路、SDK 身份、文档导航 |
| [架构设计](https://blog.miomoe.cn/docs/qq-module/architecture) | 分层、依赖规则、Gradle 模块划分、调用链路 |
| [接口范围](https://blog.miomoe.cn/docs/qq-module/interfaces) | 启动、钩子、查找、宿主服务、协议、配置、事件、诊断 |
| [兼容策略](https://blog.miomoe.cn/docs/qq-module/compatibility) | SDK 版本、宿主版本与热更、引擎兼容、多模块并存 |
| [测试验证](https://blog.miomoe.cn/docs/qq-module/testing) | 测试金字塔、验收口径、设备矩阵 |

## 工程结构

目录结构与当前进度（未列出的模块为规划项，后续按里程碑补齐）：

| 路径 | 内容 |
|---|---|
| `sdk/api` | 公开契约：服务接口、模型、事件、错误码、注解 |
| `sdk/core` | 纯 JVM 实现：注册表、启动计划、钩子生命周期、符号解析、条件求值 |
| `sdk/hook`、`sdk/hook-legacy`、`sdk/hook-libxposed`、`sdk/hook-zygisk` | Hook 契约与引擎实现 |
| `sdk/runtime` | Android 适配：`SdkRuntime` 门面、`ModuleScope` 协程作用域、ClassLoader 捕获、四阶段启动与首帧调度、Activity 跟踪、宿主资源解析 |
| `sdk/store`、`sdk/store-android`、`sdk/event`、`sdk/dexkit`、`sdk/task` | 配置存储与 Android SharedPreferences 后端、可监听包装、版本化备份与迁移、事件总线、DexKit 会话与缓存策略、延迟/周期任务调度 |
| `sdk/qq`、`sdk/qq-protocol`、`sdk/qq-ui` | QQ / TIM 宿主适配（模型、服务、反射网关、消息映射与事件桥）、OIDB/WUP 编解码、Servlet 注入与 ServiceMsg 拦截、设置页入口与消息菜单注入（DexMaker）、宿主 Toast |
| `sdk/feature`、`sdk/annotations`、`sdk/processor` | 可选 Feature 模型、注解与 KSP 注册表生成 |
| `sdk/stubs`、`sdk/test` | QQ 宿主类编译桩（`compileOnly`，不随运行时加载）、测试夹具与契约测试套件、架构守卫测试 |
| `samples/` | 示例模块与迁移适配示例 |

完整的依赖规则与模块边界见线上 [架构设计](https://blog.miomoe.cn/docs/qq-module/architecture)。本地构建与测试：`./gradlew test`；示例模块：`./gradlew :samples:demo-module:assembleDebug`；CI 见 `.github/workflows/ci.yml`。

## 参考项目与致谢

本 SDK 的架构、接口形态与调用链路设计参考了以下四个开源 QQ 模块，在此致谢：

[QFun](https://github.com/oneQAQone/QFun) · 
[TCQT](https://github.com/callng/TCQT) · 
[QAuxiliary](https://github.com/cinit/QAuxiliary) · 
[XAutoDaily](https://github.com/LuckyPray/XAutoDaily)

本 SDK 采用 MIT 许可证。

## 许可证

[MIT](./LICENSE) © 2026 YuiNijika
