// Compatibility tests for persisted zero-config IME ASR selections and backups.
package com.brycewg.asrkb.store

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.brycewg.asrkb.asr.AsrVendor
import com.brycewg.asrkb.asr.provider.AsrEntryRoute
import com.brycewg.asrkb.asr.provider.AsrProviderRegistry
import com.brycewg.asrkb.asr.provider.ProviderId
import com.brycewg.asrkb.asr.provider.isAsrEntryRouteConfigured
import com.brycewg.asrkb.asr.provider.resolveAsrEntryRoute
import com.brycewg.asrkb.asr.provider.resolvePrimaryAsrEntryRoute
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ZeroConfigImeProviderCompatibilityTest {
    private lateinit var context: Context
    private lateinit var sharedPrefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sharedPrefs = context.getSharedPreferences("asr_prefs", Context.MODE_PRIVATE)
        sharedPrefs.edit().clear().commit()
    }

    @Test
    fun legacyVendorKeysAndAliasesResolveToRegisteredProviders() {
        sharedPrefs.edit()
            .putString(KEY_ASR_VENDOR, "wetype")
            .putString(KEY_BACKUP_ASR_VENDOR, "doubaoime")
            .commit()
        val prefs = Prefs(context)

        assertEquals(ProviderId("wetype"), prefs.primaryProviderId)
        assertEquals(ProviderId("doubao_ime"), prefs.backupProviderId)
        assertEquals(ProviderId("wetype"), AsrProviderRegistry.providerIdForLegacyId("wetype"))
        assertEquals(ProviderId("wetype"), AsrProviderRegistry.providerIdForLegacyId("wechat_ime"))
        assertEquals(ProviderId("doubao_ime"), AsrProviderRegistry.providerIdForLegacyId("doubao_ime"))
        assertEquals(ProviderId("doubao_ime"), AsrProviderRegistry.providerIdForLegacyId("doubaoime"))
        assertTrue(AsrVendor.fromId("wetype") in AsrVendor.entries)
        assertTrue(AsrVendor.fromId("wechat_ime") in AsrVendor.entries)

        val route = resolvePrimaryAsrEntryRoute(prefs)
        val providerRoute = route as? AsrEntryRoute.JsProvider
        assertNotNull(providerRoute)
        assertEquals(ProviderId("wetype"), providerRoute?.providerId)
        assertNotNull(AsrProviderRegistry.findById(ProviderId("wetype")))
        assertTrue(isAsrEntryRouteConfigured(context, prefs, route))

        val aliasRoute = resolveAsrEntryRoute(prefs, ProviderId("wechat_ime"))
        assertEquals(ProviderId("wetype"), aliasRoute.providerId)
        assertTrue(isAsrEntryRouteConfigured(context, prefs, aliasRoute))
    }

    @Test
    fun aliasesInExplicitProviderKeysCanonicalizeOnReadAndWrite() {
        sharedPrefs.edit()
            .putString(KEY_PRIMARY_PROVIDER_ID, "wechat_ime")
            .putString(KEY_BACKUP_PROVIDER_ID, "doubaoime")
            .commit()
        val prefs = Prefs(context)

        assertEquals(ProviderId("wetype"), prefs.primaryProviderId)
        assertEquals(ProviderId("doubao_ime"), prefs.backupProviderId)

        prefs.primaryProviderId = ProviderId("wechat_ime")
        assertEquals("wetype", sharedPrefs.getString(KEY_PRIMARY_PROVIDER_ID, null))
        assertEquals("wetype", sharedPrefs.getString(KEY_ASR_VENDOR, null))

        prefs.backupProviderId = ProviderId("doubaoime")
        assertEquals("doubao_ime", sharedPrefs.getString(KEY_BACKUP_PROVIDER_ID, null))
        assertEquals("doubao_ime", sharedPrefs.getString(KEY_BACKUP_ASR_VENDOR, null))
    }

    @Test
    fun backupExportAndImportRoundTripZeroConfigSelections() {
        val prefs = Prefs(context)
        prefs.primaryProviderId = ProviderId("wetype")
        prefs.backupAsrEnabled = true
        prefs.backupProviderId = ProviderId("doubao_ime")

        val exported = prefs.exportJsonString()
        val json = JSONObject(exported)
        assertEquals("wetype", json.getString(KEY_ASR_VENDOR))
        assertEquals("wetype", json.getString(KEY_PRIMARY_PROVIDER_ID))
        assertEquals("doubao_ime", json.getString(KEY_BACKUP_ASR_VENDOR))
        assertEquals("doubao_ime", json.getString(KEY_BACKUP_PROVIDER_ID))

        sharedPrefs.edit().clear().commit()
        val restored = Prefs(context)
        assertTrue(restored.importJsonString(exported))
        assertEquals(ProviderId("wetype"), restored.primaryProviderId)
        assertEquals(ProviderId("doubao_ime"), restored.backupProviderId)
    }

    @Test
    fun legacyBackupWithOnlyVendorAliasesRestoresCanonicalSelections() {
        val legacyBackup = """{"_version":2,"asr_vendor":"wechat_ime","backup_asr_vendor":"doubaoime"}"""
        val restored = Prefs(context)
        assertTrue(restored.importJsonString(legacyBackup))

        assertEquals(ProviderId("wetype"), restored.primaryProviderId)
        assertEquals(ProviderId("doubao_ime"), restored.backupProviderId)
    }

    @Test
    fun legacyConfigMigratorSelectionResolvesAliases() {
        val backup = JSONObject()
            .put(KEY_ASR_VENDOR, "wechat_ime")
            .put(KEY_BACKUP_ASR_VENDOR, "doubaoime")
        val prefs = Prefs(context)

        val migrated = LegacyProviderConfigMigrator.mergeLegacyBackup(backup, prefs)
        assertEquals(ProviderId("wetype"), migrated.selection.primaryProviderId)
        assertEquals(ProviderId("doubao_ime"), migrated.selection.backupProviderId)

        sharedPrefs.edit()
            .putString(KEY_ASR_VENDOR, "wechat_ime")
            .putString(KEY_BACKUP_ASR_VENDOR, "doubaoime")
            .commit()
        val converted = LegacyProviderConfigMigrator.convert(Prefs(context))
        assertEquals(ProviderId("wetype"), converted.selection.primaryProviderId)
        assertEquals(ProviderId("doubao_ime"), converted.selection.backupProviderId)
    }
}
