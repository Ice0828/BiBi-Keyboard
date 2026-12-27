/**
 * 零配置输入法语音接口（豆包输入法 / 微信输入法）设置区独立组件。
 * 通过 ProviderConfigUi.NativeScreen 的 screenKey 通用挂载，单独成文件以降低与上游设置页的合并冲突面。
 *
 * 归属模块：ui/settings/compose/screens
 */
@file:Suppress("FunctionName")

package com.brycewg.asrkb.ui.settings.compose.screens

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.brycewg.asrkb.R
import com.brycewg.asrkb.asr.DoubaoImeIdentityStore
import com.brycewg.asrkb.asr.WeTypeIdentityStore
import com.brycewg.asrkb.asr.provider.DOUBAO_IME_PROVIDER_ID
import com.brycewg.asrkb.asr.provider.DOUBAO_IME_SCREEN_KEY
import com.brycewg.asrkb.asr.provider.ProviderConfigUi
import com.brycewg.asrkb.asr.provider.ProviderDescriptor
import com.brycewg.asrkb.asr.provider.ProviderId
import com.brycewg.asrkb.asr.provider.WETYPE_PROVIDER_ID
import com.brycewg.asrkb.asr.provider.WETYPE_SCREEN_KEY
import com.brycewg.asrkb.ui.settings.compose.components.resolveLocalizedText
import com.brycewg.asrkb.ui.settings.compose.core.BibiUiMode

internal data class NativeProviderSettingsScreen(
    val itemCount: Int,
    val content: @Composable (
        uiMode: BibiUiMode,
        providerId: ProviderId,
        primaryIndexOffset: Int,
        primaryGroupCount: Int
    ) -> Unit
)

internal fun nativeProviderSettingsScreenFor(descriptor: ProviderDescriptor): NativeProviderSettingsScreen? {
    val screenKey = (descriptor.configUi as? ProviderConfigUi.NativeScreen)?.screenKey ?: return null
    return when (screenKey) {
        DOUBAO_IME_SCREEN_KEY,
        WETYPE_SCREEN_KEY -> NativeProviderSettingsScreen(
            itemCount = ZERO_CONFIG_SCREEN_ITEM_COUNT,
            content = { uiMode, providerId, primaryIndexOffset, primaryGroupCount ->
                ZeroConfigStreamVendorConfig(
                    uiMode = uiMode,
                    providerId = providerId,
                    primaryIndexOffset = primaryIndexOffset,
                    primaryGroupCount = primaryGroupCount
                )
            }
        )
        else -> null
    }
}

@Composable
internal fun NativeProviderSettingsSection(
    uiMode: BibiUiMode,
    descriptor: ProviderDescriptor,
    screen: NativeProviderSettingsScreen,
    onPickProvider: () -> Unit
) {
    AsrSection(
        uiMode = uiMode,
        titleRes = R.string.label_asr_vendor
    ) {
        AsrValuePreference(
            titleRes = R.string.label_asr_vendor,
            value = descriptor.displayName.resolveLocalizedText(),
            uiMode = uiMode,
            highlightId = "asr_vendor",
            index = 0,
            count = screen.itemCount,
            onClick = onPickProvider
        )
        screen.content(
            uiMode,
            descriptor.id,
            1,
            screen.itemCount
        )
    }
}

@Composable
private fun ZeroConfigStreamVendorConfig(
    uiMode: BibiUiMode,
    providerId: ProviderId,
    primaryIndexOffset: Int,
    primaryGroupCount: Int? = null
) {
    val context = LocalContext.current
    val itemCount = primaryGroupCount ?: ZERO_CONFIG_SCREEN_ITEM_COUNT
    val actionId: String
    val actionTitleRes: Int
    val descriptionRes: Int
    val toastMessageRes: Int
    when (providerId) {
        DOUBAO_IME_PROVIDER_ID -> {
            actionId = "doubao_ime_reset_identity"
            actionTitleRes = R.string.btn_doubao_ime_reset_identity
            descriptionRes = R.string.doubao_ime_description
            toastMessageRes = R.string.toast_doubao_ime_identity_reset
        }
        WETYPE_PROVIDER_ID -> {
            actionId = "wetype_reset_identity"
            actionTitleRes = R.string.btn_wetype_reset_identity
            descriptionRes = R.string.wetype_description
            toastMessageRes = R.string.toast_wetype_identity_reset
        }
        else -> return
    }
    AsrActionPreference(
        id = actionId,
        titleRes = actionTitleRes,
        index = primaryIndexOffset,
        count = itemCount,
        onClick = {
            if (providerId == DOUBAO_IME_PROVIDER_ID) {
                DoubaoImeIdentityStore.resetIdentity(context)
            } else {
                WeTypeIdentityStore.resetIdentity(context)
            }
            Toast.makeText(context, context.getString(toastMessageRes), Toast.LENGTH_SHORT).show()
        }
    )
    AsrBodyText(
        uiMode = uiMode,
        textRes = descriptionRes,
        index = primaryIndexOffset + 1,
        count = itemCount
    )
}

private const val ZERO_CONFIG_SCREEN_ITEM_COUNT = 3
