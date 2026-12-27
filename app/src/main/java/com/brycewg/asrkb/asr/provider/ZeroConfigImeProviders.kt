// Built-in zero-config streaming ASR providers for IME reverse-engineered protocols.
package com.brycewg.asrkb.asr.provider

internal const val ZERO_CONFIG_IME_PROVIDER_VERSION = "1.0.0"
internal const val DOUBAO_IME_SCREEN_KEY = "native_doubao_ime"
internal const val WETYPE_SCREEN_KEY = "native_wetype"

internal object ZeroConfigImeProviders {
    val all: List<AsrProvider> = listOf(
        DoubaoImeProvider(),
        WeTypeProvider()
    )
}
