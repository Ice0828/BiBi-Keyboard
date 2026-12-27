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
  `assembleDebug` / `assembleRelease` / `ktlintCheck` 与
  `DoubaoImeAndWeTypeProtocolTest`、`ZeroConfigImeProviderCompatibilityTest` 后推送，
  冲突 issue 会自动关闭或手动关闭。

## 低耦合约定与冲突热点

豆包输入法 / 微信输入法已迁到上游 `AsrProvider` 架构，不再向旧 `AsrVendor` 枚举与 engine factory 加分支：

- 新增供应商与注册（独立文件，不改上游代码）：
  - `asr/provider/ZeroConfigImeProviders.kt`：共享版本号、`NativeScreen` screenKey 常量与 provider 列表。
  - `asr/provider/DoubaoImeProvider.kt` / `WeTypeProvider.kt`：`ProviderId("doubao_ime")` /
    `ProviderId("wetype")`，`NATIVE_BUILTIN`，capabilities 仅 `STREAMING` + `BACKUP_CANDIDATE`
    （无 `BATCH`），`legacyIds` 兼容 `doubaoime` / `wechat_ime`，`isAvailable` 恒为 true。
  - 引擎/协议实现仍在独立文件：`DoubaoImeStreamAsrEngine.kt`、`WeTypeStreamAsrEngine.kt`、
    `RawOpusProtobufCodec.kt`；只多一行 `concentus` 依赖（`app/build.gradle.kts`）。
- 设置界面：`ZeroConfigStreamVendorConfig.kt` 独立组件，按 `ProviderConfigUi.NativeScreen.screenKey`
  分发；`AsrSettingsRouteContent.kt` 只保留通用的 `nativeProviderSettingsScreenFor` 挂载分支，无 vendor 名称特判。

以下上游文件已恢复为与 `upstream/main` **零 diff**（合并时直接取上游版本即可）：

- `app/src/main/java/com/brycewg/asrkb/asr/AsrVendor.kt`
- `app/src/main/java/com/brycewg/asrkb/store/PrefsAsrVendorFields.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrVendorRegistry.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrDirectMicrophoneEngineFactory.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrPushPcmEngineFactory.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrEngineModeResolver.kt`
- `app/src/main/java/com/brycewg/asrkb/asr/AsrRecordedAudioRouteResolver.kt`

仍需保留的最小通用改动（合并冲突时优先取上游结构，再重放这些通用 hook）：

- `asr/provider/AsrProviderRegistry.kt`：仅 1 行 `addAll(ZeroConfigImeProviders.all)` 注册入口。
- `asr/provider/ProviderDescriptorJsSupport.kt`：新增通用的
  `supportsNativeProviderExecution`（非 legacy 的 `NATIVE_BUILTIN` 且具备 `BATCH`/`STREAMING`），
  并入 `supportsPrimaryJsExecution` / `supportsBackupJsExecution`。
- `asr/provider/AsrEntryRoute.kt`：`NATIVE_BUILTIN`/`LEGACY_ONLINE` 在 `LegacyVendorIdMapper` 无映射时，
  若 provider 支持执行则路由为 `AsrEntryRoute.JsProvider`（复用现有 provider 路径，不新增路由变体）。
- `ui/settings/compose/screens/AsrPickerSheetFactories.kt`：供应商选择器对无 legacy vendor 的
  `NATIVE_BUILTIN` provider 通用放行并按 provider 配置判断已配置状态。
- `asr/ParallelAsrEngine.kt`：provider leg 的主路流式判定改为按 `ProviderCapability.STREAMING` 通用判断。
- `ui/settings/compose/screens/AsrSettingsRouteContent.kt`：仅保留 `nativeProviderSettingsScreenFor`
  通用 `NativeScreen` 挂载分支（约 10 行）。
- `store/Prefs.kt`：读取/写入 `primaryProviderId`/`backupProviderId` 与旧 vendor key 时通过
  `AsrProviderRegistry.providerIdForLegacyId` 归一化别名；`NATIVE_BUILTIN` 且无 legacy 映射的 provider
  在选择时把 `providerId.value` 同步写回 `KEY_ASR_VENDOR` / `KEY_BACKUP_ASR_VENDOR`。
- `store/PrefsBackup.kt`：导出旧字段时优先用 `LegacyVendorIdMapper` 的 legacy id，否则回退
  `providerId.value`；并继续导出/导入 `KEY_PRIMARY_PROVIDER_ID` / `KEY_BACKUP_PROVIDER_ID`。
- `store/LegacyProviderConfigMigrator.kt`：`mapLegacyVendorId` 先用
  `AsrProviderRegistry.providerIdForLegacyId` 解析 provider 别名，再回退 `LegacyVendorIdMapper`。

兼容性约定：

- 新规范 ID 为 `wetype` / `doubao_ime`；持久化兼容 `KEY_ASR_VENDOR` 中的 `wetype` / `wechat_ime` /
  `doubao_ime` / `doubaoime` 及旧备份，读写时自动归一化。
- `ProviderCapability.STREAMING`（无 `BATCH`）驱动录音回放默认走 `REPLAY_STREAM`；`BACKUP_CANDIDATE`
  驱动并行/备用候选。
- 测试：新增 `ZeroConfigImeProviderCompatibilityTest` 覆盖旧键/别名归一化、备份导出导入往返与旧备份迁移；
  `DoubaoImeAndWeTypeProtocolTest` 已改为 provider 注册/路由/可用性断言。
- 已知上游 `upstream/main` 有 3 个旧单测文件因 `VadTuning` API 变更无法编译
  （`VadDetectorTuningTest`、`InputConnectionHelperStreamingPreviewTest`、`KeyboardLayoutBundleTest`），
  与 fork 无关；运行定向测试时临时排除或等待上游修复即可。

## 后续收敛评估

当前迁移已完成，fork 自身只需维护 provider/engine/UI/strings 独立文件与
`AsrProviderRegistry.kt` 的一行注册；其余 9 个上游文件的通用 hook 仍建议逐步 upstream：

- 把“非 legacy `NATIVE_BUILTIN` provider 走 `JsProvider` 路由、选择器、并行流式判定”提给上游，
  让 `ProviderDescriptorJsSupport` / `AsrEntryRoute` / `AsrPickerSheetFactories` / `ParallelAsrEngine`
  的 fork diff 归零；
- 把 `ProviderDescriptor.legacyIds` 作为 `Prefs` / `LegacyProviderConfigMigrator` / `PrefsBackup`
  的统一别名解析来源（当前经 `AsrProviderRegistry.providerIdForLegacyId` 调用），减少 store 层 3 个文件改动；
- 若上游增加通用 `NativeScreen` 设置页注册机制，可再移除 `AsrSettingsRouteContent.kt` 的挂载 hook。
