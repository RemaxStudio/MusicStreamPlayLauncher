# MusicStreamPlayLauncher 自定义引导接入

## 2026-12-08 云端打包授权更新

用户已明确要求提交全部修改并通过 GitHub Actions 打包 GoogleRelease。默认仍只启用 LocalDebug；Actions 通过 `ORG_GRADLE_PROJECT_enableGoogleRelease=true` 显式启用 GoogleRelease，其他变体不启用。Glass / Guide Maven 凭据通过仓库 Secrets 注入。以下为此前接入和验证记录，其中“未启用 Release”描述的是本次授权前状态。

GoogleRelease 和 LocalDebug 均已接入共享自定义引导。收到用户正式交付后，GoogleRelease 已从临时 LocalDebug 参考切换到独立 `streamrelease:1.0.0`；禁止构建 Google 或 Release 的保护保持生效。

| 项目 | LocalDebug | GoogleRelease |
| --- | --- | --- |
| Guide 插件 / AAR | `0.1.1-debug01`，共享 implementation | 同一 Guide 版本；Glass 正式 API 契约已核对，Guide 的 Release 实测兼容性仍未验证 |
| Glass host 插件 | `1.0.13` | 共用插件配置；未启用构建 |
| Glass 交付 | `com.glass.launcher:com.leafmotivation.quizguessoncolor-MusicStreamPlayLauncher:1.0.0` | `com.glass.launcher:com.musicplay.stream.playlist.online.audio.mp3-streamrelease:1.0.0`，独立 BOM / integration ZIP |
| 资源生成 | `launcherGuide` 插件 onVariants 接入，共用 `app/launcher-guide` | 插件源码对所有启用变体接线；当前因构建保护不生成 GoogleRelease 任务，未运行生成任务 |
| Host / Application | src/main 的 GlassLauncherGuideHost / GlassStreamPlayApplication | 相同实现；src/googleRelease/AndroidManifest.xml 安装 |
| 入口 | src/localDebug Manifest 保留 Glass 图标 / HOME，移除业务重复 LAUNCHER | 对应 src/googleRelease overlay 同样接线；仅静态检查 |
| 包名 / Firebase | 保留现有 local 身份 | 保留 google 身份，不替换为测试包名 / Firebase |
| 验证 | LocalDebug 构建通过；独立模拟器 8/8 测试通过，真实云控内容待修正 | 正式 Glass 代码与配置已接入并静态核对；未构建、未运行 |

## 运行行为

- Glass.onCreate → 保留归因 / 错误监听 → 安装共享引导 Host → initialize 成功通知 Host。
- Adjust 仅在引导请求且 Glass 初始化成功后调用一次；不保证 SDK 内部加密元数据没有更早初始化行为。
- 云控通过 Glass 现有缓存 getter 和更新监听读取，没有另外发起配置请求；项目未发现其他 Glass 更新监听消费者。业务原有 Firebase / 广告入口保持。
- 三个云控 key：`launcher_onboarding_config`、`Paidlauncher_guide_content`、`loading_max_wait_time`。
- 买量设桌成功（包括缺配置回退旧版）到音乐内容；自然量成功到 Glass 桌面。取消、跳过和挽留按 SDK 分支处理。正常 HOME 进入桌面，桌面应用图标进入音乐，音乐首页返回进入 Glass 桌面。
- 法律链接使用现有 `BuildConfig.LEGAL_PRIVACY_URL` / `LEGAL_TERMS_URL`。
- 17 张图、29 × 9 语言字段、36 配色均为当前产品输入。来源和可重复加工记录在 `app/launcher-guide`。

## GoogleRelease 正式交付配置

用户提供的正式坐标已配置：

- AAR：`com.glass.launcher:com.musicplay.stream.playlist.online.audio.mp3-streamrelease:1.0.0`
- BOM：`com.glass.launcher:com.musicplay.stream.playlist.online.audio.mp3-streamrelease-bom:1.0.0`
- integration ZIP：插件按同一坐标的 `integration@zip` classifier 读取。
- `targetPackageName=com.musicplay.stream.playlist.online.audio.mp3`、`tag=streamrelease`、`sdkVersion=1.0.0`；与正式 Firebase 包名一致。
- 业务入口使用 `com.streamplay.music.MainActivity`；Activity 列表同时保留 `com.remax.launcherguide.LauncherGuideActivity`。

插件 1.0.13 只有全局交付配置，且会校验 Release 包名。因此全局 `glassHost` 配置正式交付，LocalDebug 的 implementation AAR、解析 AAR、integration ZIP 三处一起替换回原测试模块，并显式设置 LocalDebug 门面的 targetPackageName、version、coordinate。两个渠道分别使用自己的 BOM。共享资源、Host、Application、法律链接及渠道 Firebase 配置继续保留。

静态验证：正式 AAR HEAD 返回 200；下载并读取 BOM 与 integration ZIP，发布标记 complete、包名/坐标以及 ZIP 内 API 契约/consumer rules 的 SHA-256 一致。公开 API 契约的 61 个 action 和 32 个 convenience 的签名与已验证 LocalDebug 交付一致。未下载或校验正式 AAR 字节码/hash；契约核对不替代 Release 编译或运行验证。

Gradle 配置与依赖解析检查确认：LocalDebug runtime 中无正式模块，三个 LocalDebug Glass 输入和门面仍为原测试交付，Google BOM 为正式坐标；不存在 assembleGoogleRelease、assembleGoogleDebug、assembleLocalRelease 任务。只运行 LocalDebug dry-run 和临时只读配置检查，未运行应用编译、资源生成、Manifest 处理或打包。

现有 `beforeVariants` 仍只启用 LocalDebug，没有增加 Release opt-in 或触发 CI。正式交付缺项已解除；Guide Release 实际兼容性、正式环境归因/云控/导航仍未实测。未来正式构建仍需用户明确变更构建限制。LocalDebug 的壁纸云控内容问题见下节，不能从正式坐标推断该问题已解决。

本次交付检查记录位于 `build/reports/glass-production-delivery/`。版本配置仍为 1.0.1 / 2，LocalDebug 仍加 `-local-debug` 后缀；上一轮 APK 未重新构建或安装。

## 验证边界

模拟器分支测试的归因 / 云控替身仅放在 androidTest；真实系统设桌和 HOME 导航照常运行。它不能证明真实买量归因、后台配置隔离或埋点到账，也不会改动共享 Firebase 后台。

## 真实云控发现（2026-12-07）

独立 API 29 模拟器的真实首次启动（无归因/云控替身）成功显示 Music Stream Play 欢迎页和加载页。Glass 返回 `paidUser=false`，但测试 Firebase 的在线 organic 配置为 `enabled=true, voice_enabled=false, skip_top_left_enabled=true, cta_animation_enabled=false, retry_popup_enabled=true`，加载上限 15 秒。`Paidlauncher_guide_content` 返回 live wallpapers 文案，因此页面显示音乐图片、壁纸气泡文案。这是现有测试交付/后台配置不匹配，不能算音乐产品真实云控验收通过。

没有覆盖后台或在生产 Host 屏蔽真实云控。`launcher-guide-remote-values.json` 提供当前产品的三个逻辑参数值（并非 Firebase 全量导入模板），供在产品隔离条件或独立项目下配置；对象值按 JSON 字符串填入对应参数。不要直接覆盖共享默认值影响其他项目。实际证据：`build/reports/launcher-guide/real-startup/guide.png`、`guide.xml`、`guide.log`。

## 本轮验证结果

- 构建：`:app:assembleLocalDebug :app:assembleLocalDebugAndroidTest`，先 `--dry-run` 检查 114 个任务；无 Google/Release 变体。最终增量构建成功，96 个 actionable tasks。
- 设备：新建独立 `codex_streamplay_guide`，`emulator-5556`，Android 10 / API 29。未覆盖原 `emulator-5554` 上的应用。验证后已关闭本轮专用模拟器，保留 AVD 便于复跑。
- 安装：LocalDebug 主 APK 和 instrumentation APK 均成功。真实启动欢迎、加载、在线设桌页有截图/XML/日志；在线内容问题见上节。
- 自动化：`LauncherGuideFlowTest` **8/8 通过**（52.692 秒）。覆盖新版跳过→挽留→No thanks、新版设桌取消→重试→取消、买量新版成功→音乐→HOME桌面→图标回音乐、缺配置回退旧版取消、旧版跳过、自然量旧版成功→Got it→桌面→图标回音乐、买量缺配置旧版成功→Got it→音乐、音乐首页 Activity 重建后 Back→桌面。测试结束恢复原 HOME 角色和正式 Host。
- 视觉：检查欢迎、加载、新版设桌、挽留、旧版设桌和成功提示；当前图片、产品名、颜色与本地音乐文案显示正确。语音按钮可见性有断言，模拟器禁音，未验证实际语音声音。
- 静态：LocalDebug 合并 Manifest 只有一个 Glass LAUNCHER 入口，业务 MainActivity 无重复图标入口，Guide Activity 与 HOME 注册完整；GoogleRelease 对应 overlay、共享 Host、依赖与插件变体接线静态核对；正式 Firebase 包名仍为 `com.musicplay.stream.playlist.online.audio.mp3`。`git diff --check` 通过。

输出：

- APK：`app/build/outputs/apk/local/debug/app-local-debug.apk`
- SHA-256：`cfd6dc1067a4b960b5bd2971348034f367a93c1e17bb9eaf0ee978c0675b837f`
- 测试结果：`build/reports/launcher-guide/instrumentation.txt`
- 汇总：`build/reports/launcher-guide/result.json`
- 截图/XML：`build/reports/launcher-guide/flow/`、`real-startup/`
- 构建/任务图：`build/reports/launcher-guide/build.log`、`task-graph.log`

复跑测试（先按构建限制确认 Debug 任务图，并安装对应两个 APK 到专用模拟器）：

```sh
adb -s emulator-5556 shell am instrument -w -r \
  -e class com.streamplay.music.LauncherGuideFlowTest \
  com.leafmotivation.quizguessoncolor.test/androidx.test.runner.AndroidJUnitRunner
```

本轮仅修改接入相关文件，保留工作区原有播放器、Gradle 升级等未提交改动；未提交或推送代码。
