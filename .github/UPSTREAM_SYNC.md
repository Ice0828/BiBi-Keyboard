# 上游同步与功能分支维护

本仓库的 `feat/doubao-wetype-ime-asr` 在 `upstream/main` 之上叠加豆包输入法 / 微信输入法流式 ASR。
上游 BryceWG/BiBi-Keyboard 的 `main` 迭代很快，且会频繁重构 ASR 注册点与设置页结构；功能分支一旦
落后，冲突直到每日自动发版失败才暴露。

## 同步节奏

- **自动（每日）**：`.github/workflows/sync-upstream-feature.yml` 每天 UTC 00:30（北京时间 08:30）
  尝试把 `upstream/main` 合入 `feat/doubao-wetype-ime-asr`，排在每日发版检查（UTC 02:00）之前。
  - 无冲突：自动创建普通 merge 提交并推送功能分支（不强推），同时自动关闭历史冲突 issue。
  - 有冲突：中止合并并让 workflow 失败，通过 `::error::` 注解与 step summary 列出冲突文件；
    仓库启用 Issues 时还会创建/更新 issue `Upstream sync conflict on feat/doubao-wetype-ime-asr`
    （当前仓库禁用 Issues，因此以 workflow 失败告警为准）。
- **手动**：每周至少检查一次同步状态；上游发布新 Release 前可手动触发
  `workflow_dispatch`（`.github/workflows/sync-upstream-feature.yml`）或本地执行同样合并。
- **冲突处理**：在功能分支解决冲突、优先保留上游新结构再把 fork 的最小代码挂回，验证
  `assembleDebug` / `assembleRelease` / `ktlintCheck` 与 `DoubaoImeAndWeTypeProtocolTest` 后推送，
  冲突 issue 会自动关闭或手动关闭。

## 低耦合约定与冲突热点

已收敛的改动：

- `AsrOnlineVendorConfigs.kt` 已被上游删除；豆包/微信设置区收敛在独立文件
  `ZeroConfigStreamVendorConfig.kt`，通过 `ProviderDescriptor.zeroConfigStreamVendorOrNull()`
  在 `AsrSettingsRouteContent.kt` 只保留最小挂载分支。
- `AsrRecordedAudioRouteResolver.kt` 改为按 provider capabilities（无 BATCH 且有 STREAMING）
  通用判定 streaming-only 回放，不再逐个 vendor 特判。
- `AsrFileRecognizerFactory.kt` 不再保留 fork 特判分支，沿用上游 `else -> error(...)`。
- `AsrVendorRegistry.kt` 新增 vendor 沿用 `core.size` 动态 `pickerOrder`，减少上游增删 vendor 时的编号冲突。

仍需修改上游注册点的文件（合并冲突时优先重放这些最小改动）：

- `app/src/main/java/com/brycewg/asrkb/asr/AsrVendor.kt`
- `app/src/main/java/com/brycewg/asrkb/store/PrefsAsrVendorFields.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrVendorRegistry.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrDirectMicrophoneEngineFactory.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrPushPcmEngineFactory.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrEngineModeResolver.kt`
- `app/src/main/java/com/brycewg/asrkb/ui/settings/compose/screens/AsrSettingsRouteContent.kt`

## 后续收敛评估（暂未实施）

上游已把在线供应商迁到 `AsrProvider` / `AsrProviderRegistry`，但 `resolveAsrEntryRoute` 仍把
`NATIVE_BUILTIN` 路由回 `LegacyVendorIdMapper`。若后续把豆包/微信改成独立的
`DoubaoImeProvider` / `WeTypeProvider`（实现 `AsrProvider`，在 `AsrProviderRegistry.builtInProviders()`
一个扩展点注册）：

- 收益：可移除 `AsrVendor` 枚举、两个 engine factory 与 `AsrEngineModeResolver` 中的 vendor 分支，
  把冲突面从约 7 个文件收敛到 1 个注册入口 + 2 个独立 provider/engine 文件。
- 改造量：约 0.5–1 人日（需同时兼容旧 `primaryProviderId` / `KEY_ASR_VENDOR` 与历史备份，
  并等待上游稳定 `NATIVE_BUILTIN` 路由语义）；本轮不做大规模重构。
