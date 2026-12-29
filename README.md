<div align="center">

<img src="app/src/main/res/drawable-nodpi/ic_launcher_foreground.png" width="110" height="110" alt="Task (MIMO) Logo" />

# MimoTask (Task · MIMO)

**原生 Android 强 AI 日常任务栏 + 温柔娱乐守护助手**

![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-34A853?logo=android&logoColor=white)
![APK Size](https://img.shields.io/badge/Release%20APK-~1.5%20MB%20(R8)-F25C6E)

</div>

---

## 这是什么？

**Task** 是一款基于 **Kotlin + Jetpack Compose** 开发的原生轻量级 Android 应用（经 R8 代码与资源深度压缩后仅约 **1.5 MB**），内置人格化 AI 专注伙伴 **MIMO**。

它不想做一个令人窒息的“手机监狱”，而是做一个**懂分寸、少打扰、有温度**的专注搭子：
- 你在 B 站认真看教程、在 QQ 正常聊天沟通时，**静默放行零打扰**；
- 当你不小心滑进水群搬运段子、纯娱乐短视频或连续刷手机太久时，**轻声提醒你换换节奏**；
- 不用翻一堆表单和按钮，直接跟 **MIMO** 聊天（或在任意 App 呼出悬浮球）就能管理任务、规则和提醒。

> [!IMPORTANT]
> **隐私与数据安全提醒**
>
> 当**已启用监督的 App**触发静默预判或随机抽查时，Task 会采集当前屏幕的可见文字（以及开启「视觉截屏双模式」时的临时压缩截屏），发送给你**自行配置的 AI 接口服务商**以判断当前使用内容。
> - **请勿将银行、支付、密码管理或涉及机密/高度敏感隐私的 App 加入监督规则。**
> - 若将 QQ、微信等社交软件加入监督，在浏览私密聊天或敏感信息时，建议先暂停守护，或在「配置」页关闭「视觉截屏双模式」。
> - 建议使用你信任的 API 服务商（或本地自部署的 OpenAI 兼容模型）。Task 本身没有后台服务器，所有数据仅保存在本机，截屏仅在内存中压缩并立刻回收，不会在本地落盘保存。

> [!NOTE]
> **使用前必须完成权限配置**
>
> 首次安装后请先进入 App 底部 **「配置」** 页开启以下权限，否则守护与悬浮交互无法生效：
> 1. **无障碍服务（必需）**：用于监听娱乐软件切换、静默读屏与 Android 11+ 按需截屏（Android 13+ 侧载安装需先在系统「应用管理 → Task → 右上角 `⋮` → 允许受限设置」解锁）。
> 2. **悬浮窗权限（必需）**：用于弹出温柔提醒卡片、解释输入框以及 MIMO 桌面悬浮球。
> 3. **通知权限（推荐）**：用于低功耗前台保活、自动任务推荐与定时提醒通知。
> 4. **省电策略（推荐）**：建议在系统电池设置中将 Task 设为「无限制 / 允许后台运行」，避免后台守护被系统误杀。

---

## 核心特性

### 1. 对话式 AI 伙伴「MIMO」与随时呼出的悬浮球
- **自然语言掌控全局**：直接对 MIMO 说“帮我加三个任务”“把抖音改成每天最多 20 分钟”“把 QQ 加进监督，正常聊天可以，水群搬shi不行”“20 分钟后发通知提醒我写周报”，MIMO 直接执行并给出回执。
- **桌面可拖动悬浮球 + 悬浮迷你对话窗**：在任意 App 上方轻点 MIMO 头像小圆球即可展开迷你对话窗，随时随地聊天与下达指令，记录与主界面实时同步。
- **长期偏好记忆 & 语音输入**：MIMO 会自动记住你的目标、作息与偏好（清空对话不丢失）；支持语音输入与对话文字长按选中 / 一键复制。

### 2. 「先静默预判，再决定是否打扰」三分类智能分流
当受监督的娱乐/社交软件达到单次阈值时，Task **先不粗暴弹窗**，而是静默采集一次当前页面文字（及 Android 11+ 可选按需截屏），由 AI 结合该 App 的「正当用途参考」归为三类：
- **在做正事 / 正常交流（`PRODUCTIVE`）**：零打扰静默放行，自动延长专注时间并记录「静默放行」档案。
- **内容模糊（`AMBIGUOUS`）**：弹出 Google 四色炫彩风温柔询问窗，听你说一声原因再放行并随机抽查。
- **明显纯娱乐 / 水群搬运（`ENTERTAINMENT`）**：首次弹出轻声提醒卡片，连续偏离则弹出明亮温柔的休息页（页内依然保留解释输入框防止误判）。

### 3. 连续用机提醒 & 主动任务推荐通知
- **连续用机过长提醒**：亮屏连续使用超过设定阈值（默认 45 分钟，息屏自动重置）后，弹出悬浮卡片与通知，从你的任务栏里推荐一件值得做的事。
- **定时 AI 微任务推送**：开启守护且亮屏时，按间隔自动结合当前时段和未完成待办推送一条轻松可执行的小建议通知；也支持随时在聊天中向 MIMO 预约定时通知。

### 4. 娱乐/社交软件精细规则
- 预置 **抖音、B站、小红书、YouTube、微博、QQ、王者荣耀**，并支持一键从本机已安装应用添加。
- 可为每款软件单独配置：单次超时阈值、每日总上限、随机抽查间隔、正当用途参考以及夜间休息时段。

---

## 工程亮点

- **极低能耗与内存占用**：
  - 无障碍服务仅订阅 `typeWindowStateChanged`（**不监听高频滚动事件**）。
  - 非娱乐软件前台**零轮询**，息屏自动休眠取消所有计时器。
  - Android 11+ 截屏仅在抽查瞬间按需触发，立即缩放压缩为低体积 JPEG 并在内存中立刻 `Bitmap.recycle()`，不落盘留存。
- **零冗余依赖**：纯 `HttpURLConnection` + `org.json` 对接任意 OpenAI 兼容接口，配合 R8 Full Mode，正式包体积仅 ~1.5 MB。
- **开放可改的外部配置**：支持 App 内直接填写，也可编辑手机目录 `Android/data/com.task.ai/files/config/ai_config.json` 后点击「从文件重读」。

---

## 快速上手

### 1. 安装与权限配置
1. 安装编译好的 `Task.apk`（Android 8.0 及以上，视觉截屏双模式需 Android 11+）。
2. 打开 **Task** → 底部 **「配置」** 页，依次开启：
   - **无障碍服务**：在系统「无障碍 → 已下载的应用 / 已安装的服务」中打开 **Task 娱乐守护无障碍服务**。
     > *Android 13+ 侧载安装若提示「受限设置」，先到「系统设置 → 应用管理 → Task → 右上角 `⋮` → 允许受限设置」解锁即可。*
   - **悬浮窗权限**：用于温柔提醒卡片、解释窗口和 MIMO 悬浮球。
   - **通知权限**：用于前台低功耗保活与 AI 任务推荐推送。
   - *（使用情况访问为可选辅助权限，不开启也不影响核心守护。）*

### 2. 配置 AI 接口（OpenAI 兼容）
在 **「配置」** 页填入任意 OpenAI 兼容接口的 `Base URL`、`API Key` 和 `模型名称`（内置算舟 AI、智谱 GLM、阿里云百炼、OpenRouter 等快捷预设），点击 **「测试连接」** 即可。

也可以直接编辑手机文件 `Android/data/com.task.ai/files/config/ai_config.json`：

```json
{
  "providerName": "自定义 OpenAI 兼容",
  "baseUrl": "https://api.openai.com/v1",
  "apiKey": "YOUR_API_KEY",
  "model": "gpt-4o-mini",
  "visionEnabled": true,
  "temperature": 0.3,
  "maxTokens": 512
}
```

---

## 本地构建

环境要求：**JDK 17**、**Android SDK (compileSdk 35)**、**Gradle 8.10+**。

```bash
# 1. 克隆仓库
git clone https://github.com/whywhy245434-lab/Mimotask.git
cd MimoTask

# 2. 配置 local.properties（指向你的 Android SDK 路径）
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

# 3. 编译 Release APK（启用 R8 压缩与资源裁剪）
gradle assembleRelease
```

编译产物位于 `app/build/outputs/apk/release/`。如需正式签名，可在 `app/release.keystore` 放入自己的签名密钥并调整 `app/build.gradle.kts` 中的 `signingConfigs`。

---

## 项目结构

```text
app/src/main/java/com/task/ai/
├── MainActivity.kt                  # 全面屏主入口与底栏导航（键盘弹出自动避让）
├── TaskApp.kt                       # Application 初始化
├── ai/
│   ├── OpenAiClient.kt              # OpenAI 兼容客户端（对话 / 微活动 / 审核 / 三分类预判 / 视觉抽查）
│   └── AiActionExecutor.kt          # MIMO 自然语言动作执行引擎
├── data/
│   ├── Models.kt                    # 数据模型与预置规则
│   └── AppRepository.kt             # JSON 状态持久化与外部 ai_config.json 读写
├── guard/
│   ├── GuardEngine.kt               # 低功耗守护、三分类静默预判、连续用机提醒与定时通知调度
│   ├── GuardAccessibilityService.kt # 事件驱动应用切换监听、读屏文字与按需截屏回收
│   ├── GuardForegroundService.kt    # 前台低功耗保活与息屏休眠广播监听
│   ├── OverlayController.kt         # Google 四色炫彩风悬浮提醒/解释/休息窗口
│   ├── FloatingMimoController.kt    # 可拖动 MIMO 桌面悬浮球与迷你悬浮对话窗
│   ├── TaskNotificationHelper.kt    # 主动系统横幅通知通道
│   └── PermissionHelper.kt          # 系统权限状态检测与快捷跳转
└── ui/
    ├── Theme.kt                     # 珊瑚粉 + 暖白/深紫灰 Material 3 主题
    ├── AiChatScreen.kt              # MIMO 对话首页（语音、悬浮球开关、可复制气泡）
    ├── TasksScreen.kt               # 日常任务栏与 AI 微活动推荐
    ├── RulesScreen.kt               # 娱乐/社交软件精细规则与本机应用选择器
    ├── AuditScreen.kt               # 闭环演练模拟器与自律档案
    └── ConfigScreen.kt              # 权限清单、连续用机设置与 AI 接口配置
```

---

## 版本日志

完整更新记录请查看 [CHANGELOG.md](CHANGELOG.md)。
