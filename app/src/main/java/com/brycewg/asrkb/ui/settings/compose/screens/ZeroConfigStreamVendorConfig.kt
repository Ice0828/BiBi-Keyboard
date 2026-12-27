/**
 * 零配置输入法语音接口（豆包输入法 / 微信输入法）设置区独立组件。
 * 单独成文件以降低与上游设置页注册点的合并冲突面。
 *
 * 归属模块：ui/settings/compose/screens
 */
@file:Suppress("FunctionName")

package com.brycewg.asrkb.ui.settings.compose.screens

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.brycewg.asrkb.R
import com.brycewg.asrkb.asr.AsrVendor
import com.brycewg.asrkb.asr.DoubaoImeIdentityStore
import com.brycewg.asrkb.asr.WeTypeIdentityStore
import com.brycewg.asrkb.asr.provider.ProviderDescriptor
import com.brycewg.asrkb.ui.settings.compose.core.BibiUiMode

internal fun ProviderDescriptor.zeroConfigStreamVendorOrNull(): AsrVendor? = when (id.value) {
    AsrVendor.DoubaoIme.id -> AsrVendor.DoubaoIme
    AsrVendor.WeType.id -> AsrVendor.WeType
    else -> null
}

@Composable
internal fun ZeroConfigStreamVendorConfig(
    uiMode: BibiUiMode,
    vendor: AsrVendor,
    primaryIndexOffset: Int,
    primaryGroupCount: Int? = null
) {
    val context = LocalContext.current
    val itemCount = primaryGroupCount ?: 2
    val actionId: String
    val actionTitleRes: Int
    val descriptionRes: Int
    val toastMessageRes: Int
    when (vendor) {
        AsrVendor.DoubaoIme -> {
            actionId = "doubao_ime_reset_identity"
            actionTitleRes = R.string.btn_doubao_ime_reset_identity
            descriptionRes = R.string.doubao_ime_description
            toastMessageRes = R.string.toast_doubao_ime_identity_reset
        }
        AsrVendor.WeType -> {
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
            if (vendor == AsrVendor.DoubaoIme) {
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
