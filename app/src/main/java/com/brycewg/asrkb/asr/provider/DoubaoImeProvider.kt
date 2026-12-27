// Native built-in provider for the zero-config Doubao IME streaming ASR engine.
package com.brycewg.asrkb.asr.provider

import com.brycewg.asrkb.R
import com.brycewg.asrkb.asr.AsrVendorRegistry
import com.brycewg.asrkb.asr.DoubaoImeStreamAsrEngine
import com.brycewg.asrkb.asr.PcmBatchRecognizer
import com.brycewg.asrkb.asr.StreamingAsrEngine
import com.brycewg.asrkb.store.Prefs

internal val DOUBAO_IME_PROVIDER_ID = ProviderId("doubao_ime")

internal class DoubaoImeProvider(
    pickerOrder: Int = AsrVendorRegistry.descriptors.size
) : AsrProvider {
    override val descriptor: ProviderDescriptor = ProviderDescriptor(
        id = DOUBAO_IME_PROVIDER_ID,
        legacyIds = setOf("doubaoime"),
        displayName = LocalizedText.fromStringRes(R.string.vendor_doubao_ime),
        description = LocalizedText.fromStringRes(R.string.doubao_ime_description),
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
        configUi = ProviderConfigUi.NativeScreen(screenKey = DOUBAO_IME_SCREEN_KEY)
    )

    override fun isAvailable(request: ProviderAvailabilityRequest): Boolean = true

    override fun createBatchRecognizer(request: ProviderEngineRequest): PcmBatchRecognizer? = null

    override fun createStreamingEngine(request: ProviderEngineRequest): StreamingAsrEngine? {
        if (request.providerId != descriptor.id) return null
        return DoubaoImeStreamAsrEngine(
            context = request.context,
            scope = request.scope,
            prefs = Prefs(request.context),
            listener = request.listener,
            externalPcmMode = request.externalPcm
        )
    }
}
