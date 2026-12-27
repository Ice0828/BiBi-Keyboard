// Capability predicates for JS plugin provider descriptors.
package com.brycewg.asrkb.asr.provider

internal val ProviderDescriptor.isJsPluginProvider: Boolean
    get() = source == ProviderSource.JS_BUILTIN || source == ProviderSource.JS_USER

/** Any declared JS execution mode wired into the shared engine construction path. */
internal val ProviderDescriptor.supportsJsExecution: Boolean
    get() = isJsPluginProvider &&
        !isLocalSherpaProvider &&
        (
            ProviderCapability.BATCH in capabilities ||
                ProviderCapability.STREAMING in capabilities
            )

/** Declarative local_sherpa plugins execute through the native sherpa runtime, never QuickJS. */
internal val ProviderDescriptor.supportsLocalSherpaExecution: Boolean
    get() = isLocalSherpaProvider &&
        (
            ProviderCapability.LOCAL in capabilities ||
                ProviderCapability.BATCH in capabilities
            )

/**
 * Batch-only predicate used by the batch-only trial/editor paths. Streaming-only, dual-mode, and
 * local_sherpa manifests stay outside those batch-only surfaces.
 */
internal val ProviderDescriptor.supportsBatchOnlyJsExecution: Boolean
    get() = supportsJsExecution &&
        !isLocalSherpaProvider &&
        ProviderCapability.BATCH in capabilities &&
        ProviderCapability.STREAMING !in capabilities

/** Native Kotlin provider without a legacy AsrVendor binding routed through the provider path. */
internal val ProviderDescriptor.supportsNativeProviderExecution: Boolean
    get() = source == ProviderSource.NATIVE_BUILTIN &&
        LegacyVendorIdMapper.legacyVendorFor(id) == null &&
        (
            ProviderCapability.BATCH in capabilities ||
                ProviderCapability.STREAMING in capabilities
            )

/**
 * Primary picker and route eligibility for provider-backed engines (JS online, local_sherpa,
 * and native built-ins that are not backed by a legacy AsrVendor entry).
 */
internal val ProviderDescriptor.supportsPrimaryJsExecution: Boolean
    get() = supportsJsExecution || supportsLocalSherpaExecution || supportsNativeProviderExecution

/**
 * Backup eligibility for provider-backed engines: any wired execution mode and explicit
 * BACKUP_CANDIDATE opt-in. Primary selection does not require this predicate.
 */
internal val ProviderDescriptor.supportsBackupJsExecution: Boolean
    get() = supportsPrimaryJsExecution && ProviderCapability.BACKUP_CANDIDATE in capabilities
