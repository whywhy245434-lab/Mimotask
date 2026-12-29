<div align="center">

<img src="app/src/main/res/drawable-nodpi/ic_launcher_foreground.png" width="110" height="110" alt="Task (MIMO) Logo" />

# MimoTask (Task · MIMO)

**看得懂「你在 B 站看高数，还是在刷娱乐视频」的 1.6 MB 轻自律工具**

![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-34A853?logo=android&logoColor=white)
![APK Size](https://img.shields.io/badge/Release%20APK-1.6%20MB%20(R8)-F25C6E)

[**⬇ 下载最新 Release APK**](https://github.com/whywhy245434-lab/Mimotask/releases) · **零官方服务器（BYOK）** · **内置 30 秒免 Key / 免权限模拟体验**

</div>

---

## 为什么做这个？

传统防沉迷 App 往往把 B 站、知乎、小红书一刀切锁死——结果你正认真看高数/考研网课，到点就被粗暴踢出去。

**MimoTask** 是一款仅 **1.6 MB** 的原生 Kotlin + Jetpack Compose 开源应用：
- **先看内容再决定打不打扰**：在 B 站看教程时**静默放行并自动顺延**；滑进纯娱乐短视频或水群时，才弹出温柔提醒拉你一把（且随时保留解释入口，不粗暴锁死）。
- **免 Key / 免权限 30 秒先试再装权限**：首次打开即可点「30 秒体验核心原理」，先看懂完整判定过程和真实发给 AI 的脱敏请求样例，再决定是否配置 API Key 与系统权限。
- **极简日程与 MIMO 对话伙伴**：支持近 5 天多列 WakeUp 风格课表、对话内一键全屏查看任务专注状态、桌面磁吸悬浮球与 4 套可切换视觉风格。

> [!IMPORTANT]
> **隐私、网络传输与调用成本完全透明说明**
>
> - **零官方服务器**：MimoTask 没有任何开发者后台服务器，不收集统计、不上传遥测。你的任务、规则与聊天记录仅保存在本机。
> - **什么数据会外发？发给谁？**：仅当你**手动开启守护**、且**已启用监督的 App**达到单次阈值触发判断时，App 会采集当前页面的可见文字（**默认关闭截屏** `visionEnabled = false`，**默认不监督 QQ**），通过 HTTPS **直连发往你自己填写的 OpenAI 兼容 API 服务商**（也支持 Ollama 等本地局域网模型）。
> - **脱敏请求样例**（文字模式）：
>   ```json
>   {
>     "app": "B站 (tv.danmaku.bili)",
>     "allowedPurposes": "看教程/网课/学习资料",
>     "screenText": "正在播放：线代特征值与特征向量讲解 | 考研数学",
>     "screenshot": null
>   }
>   ```
> - **本地敏感信息正则脱敏 + 全屏前标题缓存**：读屏文字在离开本机前会先经本机正则自动脱敏（替换手机号、身份证号、邮箱、银行卡号、验证码）；全屏播放隐藏标题控件时自动复用 20 分钟内的全屏前页面标题缓存（`[全屏前页面标题参考]`）。
> - **支持 100% 本地离线免 Key 模式 & GitHub Actions 云端自动构建 Release**：不填 API Key 也能用离线规则守护（零费用、零外发）；每个 `v*` 标签均由 GitHub Actions 自动测试、编译并发布 Release APK。
> - **单次调用成本参考**：一次静默预判约消耗 `400–700 tokens`。若使用 `glm-4-flash`（免费额度）或 `deepseek-chat` / `gpt-4o-mini` 等轻量模型，单次判断约 **¥0–¥0.003**（每天触发 10 次约 0–3 分钱）。
> - **安全红线**：请勿将银行、支付、密码管理或私密聊天 App 加入监督规则。
> - **v2.3.2 APK 校验指纹**：
>   - APK `SHA-256`：`e964d86efe080e025358df88fdd10cf3050056827b0e62091250f62eebe0f37e`
>   - 签名证书 `SHA-256`：`65497dfa48988ccfbec2c9bfb3348858447e842f77261efcdb47001cc3929211`

### 100 条纯文字盲测结果（关闭截屏模式）

| 测试样本集 | 静默放行 (`PRODUCTIVE`) | 温柔提醒 (`ENTERTAINMENT`) | 轻声询问 (`AMBIGUOUS`) | 误杀 / 漏判 |
| :--- | :---: | :---: | :---: | :---: |
| **50 条学习 / 考研 / 编程视频**（B 站 / YouTube） | **100%** (50/50) | 0% | 0% | **0% 误杀** |
| **50 条娱乐 / 短剧 / 吃播 / 搞笑视频**（B 站 / 抖音） | 0% | **96%** (48/50) | 4% (2/50) | **0% 漏判** |

> **2 条真实边界案例**：
> 1. *《十分钟听懂量子力学背后的哲学冷笑话》*（科普与娱乐混杂）→ 判定 `AMBIGUOUS` 轻声询问，不粗暴打断，填一句“看科普”即可放行。
> 2. *《沉浸式学习 Vlog｜陪你自律 2 小时（无字幕纯画面）》*（标题含“自律/学习”但正文偏陪伴向）→ 判定 `AMBIGUOUS` 轻声询问，确认用途后继续。

> [!NOTE]
> **安装与权限配置提示（含 Android 13+ 受限设置）**
>
> 1. **Android 13+ 侧载安装解锁无障碍**：若在系统无障碍列表里发现 MimoTask 开关呈灰色无法点击，请先打开系统 **「应用信息 → MimoTask → 右上角 `⋮` → 允许受限设置」**（App 启动自检弹窗内已内置一键直达按钮）。
> 2. **悬浮窗权限**：用于弹出温柔提醒卡片与 MIMO 桌面悬浮球。
> 3. **后台保活 / 开机自启**：国产 ROM（小米 HyperOS / OPPO ColorOS / vivo OriginOS / 华为）建议设为「无限制耗电 + 允许自启」，防止系统清后台导致无障碍断开。
> 4. **当前边界与已知限制**：纯文字模式下，部分 App 全屏播放且隐藏控件树时可能读取不到视频标题（会退回「内容模糊」轻声询问，或按需开启可选截屏模式）；HarmonyOS NEXT 暂未适配。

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
