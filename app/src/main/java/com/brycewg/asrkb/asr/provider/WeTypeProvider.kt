// Native built-in provider for the zero-config WeType (WeChat IME) streaming ASR engine.
package com.brycewg.asrkb.asr.provider

import com.brycewg.asrkb.R
import com.brycewg.asrkb.asr.AsrVendorRegistry
import com.brycewg.asrkb.asr.PcmBatchRecognizer
import com.brycewg.asrkb.asr.StreamingAsrEngine
import com.brycewg.asrkb.asr.WeTypeStreamAsrEngine
import com.brycewg.asrkb.store.Prefs

internal val WETYPE_PROVIDER_ID = ProviderId("wetype")

internal class WeTypeProvider(
    pickerOrder: Int = AsrVendorRegistry.descriptors.size + 1
) : AsrProvider {
    override val descriptor: ProviderDescriptor = ProviderDescriptor(
        id = WETYPE_PROVIDER_ID,
        legacyIds = setOf("wechat_ime"),
        displayName = LocalizedText.fromStringRes(R.string.vendor_wetype),
        description = LocalizedText.fromStringRes(R.string.wetype_description),
        version = ZERO_CONFIG_IME_PROVIDER_VERSION,
        source = ProviderSource.NATIVE_BUILTIN,
        hasBuiltinBaseline = false,
        pickerOrder = pickerOrder,
        tags = setOf(
            ProviderDisplayTag.ONLINE,
            ProviderDisplayTag.STREAMING,
            ProviderDisplayTag.ACCURATE
        ),
        capabilities = setOf(
            ProviderCapability.STREAMING,
            ProviderCapability.BACKUP_CANDIDATE
        ),
        configUi = ProviderConfigUi.NativeScreen(screenKey = WETYPE_SCREEN_KEY)
    )

    override fun isAvailable(request: ProviderAvailabilityRequest): Boolean = true

    override fun createBatchRecognizer(request: ProviderEngineRequest): PcmBatchRecognizer? = null

    override fun createStreamingEngine(request: ProviderEngineRequest): StreamingAsrEngine? {
        if (request.providerId != descriptor.id) return null
        return WeTypeStreamAsrEngine(
            context = request.context,
            scope = request.scope,
            prefs = Prefs(request.context),
            listener = request.listener,
            externalPcmMode = request.externalPcm
        )
    }
}
