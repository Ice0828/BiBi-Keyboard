package com.brycewg.asrkb.asr

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.brycewg.asrkb.asr.provider.AsrEntryRoute
import com.brycewg.asrkb.asr.provider.AsrProviderRegistry
import com.brycewg.asrkb.asr.provider.ProviderAvailabilityRequest
import com.brycewg.asrkb.asr.provider.ProviderCapability
import com.brycewg.asrkb.asr.provider.ProviderConfigUi
import com.brycewg.asrkb.asr.provider.ProviderEngineRequest
import com.brycewg.asrkb.asr.provider.ProviderId
import com.brycewg.asrkb.asr.provider.ProviderSource
import com.brycewg.asrkb.asr.provider.isAsrEntryRouteConfigured
import com.brycewg.asrkb.asr.provider.recordVendorId
import com.brycewg.asrkb.asr.provider.resolveAsrEntryRoute
import com.brycewg.asrkb.store.Prefs
import io.github.jaredmdobson.concentus.OpusApplication
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DoubaoImeAndWeTypeProtocolTest {

    @Test
    fun opusEncoderProducesPacketsFor10msAnd20msFrames() {
        val encoder10ms = RawOpusFrameEncoder(
            sampleRate = 16000,
            channels = 1,
            application = OpusApplication.OPUS_APPLICATION_AUDIO,
            bitrate = 32000,
            useVbr = false,
            frameSamples = 160
        )
        val packets10ms = mutableListOf<ByteArray>()
        encoder10ms.feed(ByteArray(320 * 2 + 100)) { packets10ms += it }
        assertEquals(2, packets10ms.size)
        encoder10ms.flush { packets10ms += it }
        assertEquals(3, packets10ms.size)
        assertTrue(packets10ms.all { it.isNotEmpty() })

        val encoder20ms = RawOpusFrameEncoder(
            sampleRate = 16000,
            channels = 1,
            application = OpusApplication.OPUS_APPLICATION_VOIP,
            bitrate = 64000,
            useVbr = true,
            complexity = 9,
            frameSamples = 320
        )
        val packets20ms = mutableListOf<ByteArray>()
        encoder20ms.feed(ByteArray(640 * 3 + 50)) { packets20ms += it }
        assertEquals(3, packets20ms.size)
        encoder20ms.flush { packets20ms += it }
        assertEquals(4, packets20ms.size)
        assertTrue(packets20ms.all { it.isNotEmpty() })
    }

    @Test
    fun doubaoImeProtobufRoundtripAndTtEncryptHeader() {
        val encoded = DoubaoImeProtocol.encodeRequest(
            namespace = "ASR",
            event = "TaskRequest",
            taskId = "task-123",
            appkey = "",
            payload = "{\"extra\":{}}",
            audio = byteArrayOf(1, 2, 3, 4),
            seqId = 7L
        )
        val fields = LiteProtobuf.parseFields(encoded)
        assertEquals("ASR", LiteProtobuf.lastString(fields, 3))
        assertEquals("TaskRequest", LiteProtobuf.lastString(fields, 5))
        assertEquals("{\"extra\":{}}", LiteProtobuf.lastString(fields, 6))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), LiteProtobuf.lastBytes(fields, 7))
        assertEquals("task-123", LiteProtobuf.lastString(fields, 8))
        assertEquals(7L, LiteProtobuf.lastInt(fields, 9))

        val respBytes = ByteArrayOutputStream().apply {
            write(LiteProtobuf.encodeString(1, "task-123"))
            write(LiteProtobuf.encodeString(4, "SessionFinished"))
            write(LiteProtobuf.encodeInt(5, 200L))
            write(LiteProtobuf.encodeString(6, "ok"))
            write(LiteProtobuf.encodeString(7, "{\"results\":[{\"text\":\"你好\"}]}"))
            write(LiteProtobuf.encodeInt(9, 12L))
        }.toByteArray()
        val resp = DoubaoImeProtocol.decodeResponse(respBytes)
        assertEquals("task-123", resp.taskId)
        assertEquals("SessionFinished", resp.event)
        assertEquals(200, resp.statusCode)
        assertEquals("ok", resp.statusText)
        assertEquals("{\"results\":[{\"text\":\"你好\"}]}", resp.payload)
        assertEquals(12L, resp.seqId)

        val salt = ByteArray(32) { it.toByte() }
        val ttEncrypted = DoubaoImeIdentityStore.encodeTtEncrypt(byteArrayOf(0x1F, 0x8B.toByte(), 0x08), salt)
        assertArrayEquals(
            byteArrayOf(0x74, 0x63, 0x05, 0x10, 0x00, 0x00),
            ttEncrypted.copyOfRange(0, 6)
        )
        assertArrayEquals(salt, ttEncrypted.copyOfRange(6, 38))
        assertTrue(ttEncrypted.size > 38)
    }

    @Test
    fun weTypeCryptoEcdhAesAndSnappyRoundtrip() {
        val privA = WeTypeCrypto.randomScalar()
        val privB = WeTypeCrypto.randomScalar()
        val pubA = WeTypeCrypto.encodeUncompressedPoint(WeTypeCrypto.pointMul(privA)!!)
        val pubB = WeTypeCrypto.encodeUncompressedPoint(WeTypeCrypto.pointMul(privB)!!)
        val sharedA = WeTypeCrypto.sharedKey(privA, pubB)
        val sharedB = WeTypeCrypto.sharedKey(privB, pubA)
        assertEquals(32, sharedA.size)
        assertArrayEquals(sharedA, sharedB)

        val payload = "WeType Snappy + AES-256-ECB test payload 中文测试 1234567890".repeat(3)
            .toByteArray(Charsets.UTF_8)
        val compressed = WeTypeCrypto.snappyCompress(payload)
        val encrypted = WeTypeCrypto.aesCrypt(sharedA, compressed, encrypt = true)
        val decrypted = WeTypeCrypto.aesCrypt(sharedB, encrypted, encrypt = false)
        val decompressed = WeTypeCrypto.snappyDecompress(decrypted)
        assertArrayEquals(payload, decompressed)

        // 验证 ECDH 乘法满足交换律且标量 1 返回基点
        val gPoint = WeTypeCrypto.pointMul(BigInteger.ONE)!!
        assertEquals(66, WeTypeCrypto.encodeUncompressedPoint(gPoint).length)
    }

    @Test
    fun weTypeRpcClientCompletesMockHandshakeAndVoice() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WeTypeIdentityStore.resetIdentity(context)
        val serverPriv = WeTypeCrypto.randomScalar()
        val serverPub = WeTypeCrypto.encodeUncompressedPoint(WeTypeCrypto.pointMul(serverPriv)!!)
        var negotiatedKey: ByteArray? = null

        val rpc = WeTypeRpcClient { frame ->
            val outer = LiteProtobuf.parseFields(frame)
            val httpBytes = LiteProtobuf.lastBytes(outer, 5)!!
            val httpFields = LiteProtobuf.parseFields(httpBytes)
            val path = LiteProtobuf.lastString(httpFields, 3)
            val body = LiteProtobuf.lastBytes(httpFields, 6) ?: ByteArray(0)

            val (respBody, respHeaders) = when (path) {
                "/timestamp" -> LiteProtobuf.encodeInt(1, 1_760_000_000_000L) to emptyList<Pair<String, String>>()
                "/oauth_pubkey_v2" -> {
                    val req = LiteProtobuf.parseFields(WeTypeCrypto.aesCrypt(WeTypeCrypto.BOOT_KEY, body, false))
                    val clientPub = LiteProtobuf.lastString(req, 1)
                    negotiatedKey = WeTypeCrypto.sharedKey(serverPriv, clientPub)
                    val reply = LiteProtobuf.encodeString(2, serverPub) + LiteProtobuf.encodeString(4, "tok-1")
                    WeTypeCrypto.aesCrypt(WeTypeCrypto.BOOT_KEY, reply, true) to emptyList()
                }
                "/gen_uin_v2" -> {
                    val reply = LiteProtobuf.encodeInt(2, 987654321L)
                    WeTypeCrypto.aesCrypt(negotiatedKey!!, reply, true) to emptyList()
                }
                "/api_v2" -> {
                    val plain = WeTypeCrypto.aesCrypt(negotiatedKey!!, body, false)
                    if (plain.isEmpty()) {
                        WeTypeCrypto.aesCrypt(negotiatedKey!!, ByteArray(0), true) to emptyList()
                    } else {
                        val innerReply = LiteProtobuf.encodeString(4, "测试") + LiteProtobuf.encodeString(14, "测试。")
                        val respCompressed = WeTypeCrypto.snappyCompress(LiteProtobuf.encodeBytes(1, innerReply))
                        WeTypeCrypto.aesCrypt(negotiatedKey!!, respCompressed, true) to listOf("Kb-CompressionType" to "2")
                    }
                }
                else -> error("Unexpected path: $path")
            }

            val httpResp = ByteArrayOutputStream().apply {
                write(LiteProtobuf.encodeInt(2, 200L))
                respHeaders.forEach { (k, v) ->
                    write(LiteProtobuf.encodeBytes(4, LiteProtobuf.encodeString(1, k) + LiteProtobuf.encodeString(2, v)))
                }
                write(LiteProtobuf.encodeBytes(5, respBody))
            }.toByteArray()
            LiteProtobuf.encodeBytes(4, httpResp)
        }

        rpc.handshake(context)
        val (raw, finalText) = rpc.voice(
            voiceId = "vid-1",
            opus = byteArrayOf(1, 2, 3),
            seq = 1,
            total = 3,
            end = true
        )
        assertEquals("测试", raw)
        assertEquals("测试。", finalText)
        WeTypeIdentityStore.resetIdentity(context)
    }

    @Test
    fun weTypeVoiceRetriesAfterSessionKeyExpiredAndParsesEndFlag() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WeTypeIdentityStore.resetIdentity(context)
        WeTypeIdentityStore.save(context, WeTypeIdentityStore.Identity(device = "cached-device", uin = "12345"))
        val serverPriv = WeTypeCrypto.randomScalar()
        val serverPub = WeTypeCrypto.encodeUncompressedPoint(WeTypeCrypto.pointMul(serverPriv)!!)
        var negotiatedKey: ByteArray? = null
        var dhCalls = 0
        var voiceAttempts = 0
        val requestCompression = mutableListOf<String>()

        val rpc = WeTypeRpcClient { frame ->
            val req = parseWeTypeRequest(frame)
            when (req.path) {
                "/timestamp" -> weTypeResponseFrame(200, emptyList(), LiteProtobuf.encodeInt(1, 1_760_000_000_000L))
                "/oauth_pubkey_v2" -> {
                    dhCalls++
                    val dhReq = LiteProtobuf.parseFields(WeTypeCrypto.aesCrypt(WeTypeCrypto.BOOT_KEY, req.body, false))
                    negotiatedKey = WeTypeCrypto.sharedKey(serverPriv, LiteProtobuf.lastString(dhReq, 1))
                    val reply = LiteProtobuf.encodeString(2, serverPub) + LiteProtobuf.encodeString(4, "tok-2")
                    weTypeResponseFrame(200, emptyList(), WeTypeCrypto.aesCrypt(WeTypeCrypto.BOOT_KEY, reply, true))
                }
                "/api_v2" -> {
                    val key = negotiatedKey ?: error("Missing negotiated key")
                    val plain = WeTypeCrypto.aesCrypt(key, req.body, false)
                    if (plain.isEmpty()) {
                        weTypeResponseFrame(200, emptyList(), WeTypeCrypto.aesCrypt(key, ByteArray(0), true))
                    } else {
                        voiceAttempts++
                        val compression = req.headers["Kb-CompressionType"].orEmpty()
                        requestCompression += compression
                        val payload = if (compression == "2") WeTypeCrypto.snappyDecompress(plain) else plain
                        assertEquals(1, LiteProtobuf.parseFields(payload).first().first)
                        if (voiceAttempts == 1) {
                            weTypeResponseFrame(5004, emptyList(), ByteArray(0))
                        } else {
                            val innerReply = LiteProtobuf.encodeString(4, "重试") +
                                LiteProtobuf.encodeString(14, "重试。") +
                                LiteProtobuf.encodeInt(5, 1L)
                            val body = WeTypeCrypto.snappyCompress(LiteProtobuf.encodeBytes(1, innerReply))
                            weTypeResponseFrame(
                                200,
                                listOf("kb-compressiontype" to "2"),
                                WeTypeCrypto.aesCrypt(key, body, true)
                            )
                        }
                    }
                }
                else -> error("Unexpected path: ${req.path}")
            }
        }

        try {
            rpc.handshake(context)
            assertEquals(1, dhCalls)

            val reply = rpc.voice("vid-1", byteArrayOf(1, 2, 3), 1, 3, true)
            assertEquals("重试", reply.rawText)
            assertEquals("重试。", reply.finalText)
            assertTrue(reply.endFlag)
            assertEquals(2, dhCalls)
            assertEquals(2, voiceAttempts)
            assertEquals(listOf("1", "1"), requestCompression)

            val largeReply = rpc.voice("vid-1", ByteArray(600) { 1 }, 2, 603, false)
            assertEquals("重试", largeReply.rawText)
            assertEquals(listOf("1", "1", "2"), requestCompression)
        } finally {
            WeTypeIdentityStore.resetIdentity(context)
        }
    }

    @Test
    fun weTypeServerPushFramesAreNotTreatedAsReplies() {
        val push = LiteProtobuf.encodeInt(1, 0L) +
            LiteProtobuf.encodeInt(2, 0L) +
            LiteProtobuf.encodeBytes(3, byteArrayOf(1, 2, 3))
        assertTrue(WeTypeRpcClient.isServerPushFrame(push))

        val reply = LiteProtobuf.encodeInt(2, 7L) +
            LiteProtobuf.encodeBytes(4, LiteProtobuf.encodeInt(2, 200L))
        assertFalse(WeTypeRpcClient.isServerPushFrame(reply))

        val pushWithHttp = LiteProtobuf.encodeInt(2, 0L) + LiteProtobuf.encodeBytes(4, byteArrayOf())
        assertFalse(WeTypeRpcClient.isServerPushFrame(pushWithHttp))
        assertFalse(WeTypeRpcClient.isServerPushFrame(byteArrayOf(0x08, 0x01)))
    }

    private data class ParsedWeTypeRequest(
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray
    )

    private fun parseWeTypeRequest(frame: ByteArray): ParsedWeTypeRequest {
        val outer = LiteProtobuf.parseFields(frame)
        val httpBytes = LiteProtobuf.lastBytes(outer, 5)!!
        val httpFields = LiteProtobuf.parseFields(httpBytes)
        val headers = LinkedHashMap<String, String>()
        for ((num, value) in httpFields) {
            if (num != 5 || value !is ByteArray) continue
            val kv = LiteProtobuf.parseFields(value)
            val name = LiteProtobuf.lastString(kv, 1)
            if (name.isNotEmpty()) headers[name] = LiteProtobuf.lastString(kv, 2)
        }
        return ParsedWeTypeRequest(
            path = LiteProtobuf.lastString(httpFields, 3),
            headers = headers,
            body = LiteProtobuf.lastBytes(httpFields, 6) ?: ByteArray(0)
        )
    }

    private fun weTypeResponseFrame(
        status: Long,
        headers: List<Pair<String, String>>,
        body: ByteArray
    ): ByteArray {
        val httpResp = ByteArrayOutputStream().apply {
            write(LiteProtobuf.encodeInt(2, status))
            headers.forEach { (k, v) ->
                write(
                    LiteProtobuf.encodeBytes(
                        4,
                        LiteProtobuf.encodeString(1, k) + LiteProtobuf.encodeString(2, v)
                    )
                )
            }
            write(LiteProtobuf.encodeBytes(5, body))
        }.toByteArray()
        return LiteProtobuf.encodeBytes(4, httpResp)
    }

    @Test
    fun zeroConfigImeProvidersRegisterAndRouteThroughProviderPath() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("asr_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val prefs = Prefs(context)
        val cases = listOf(
            Triple(ProviderId("doubao_ime"), "doubaoime", DoubaoImeStreamAsrEngine::class.java),
            Triple(ProviderId("wetype"), "wechat_ime", WeTypeStreamAsrEngine::class.java)
        )

        for ((providerId, alias, engineClass) in cases) {
            val provider = AsrProviderRegistry.findById(providerId)
            assertNotNull("Provider $providerId should be registered", provider)
            val descriptor = requireNotNull(provider).descriptor
            assertEquals(ProviderSource.NATIVE_BUILTIN, descriptor.source)
            assertTrue(ProviderCapability.STREAMING in descriptor.capabilities)
            assertTrue(ProviderCapability.BACKUP_CANDIDATE in descriptor.capabilities)
            assertFalse(ProviderCapability.BATCH in descriptor.capabilities)
            assertTrue(alias in descriptor.legacyIds)
            assertTrue(descriptor.configUi is ProviderConfigUi.NativeScreen)
            assertTrue(descriptor.displayName.hasContent)
            assertTrue(provider.isAvailable(ProviderAvailabilityRequest(providerId, context)))

            val request = ProviderEngineRequest(
                providerId = providerId,
                context = context,
                scope = this,
                listener = object : StreamingAsrEngine.Listener {
                    override fun onFinal(text: String) = Unit
                    override fun onError(message: String) = Unit
                },
                externalPcm = true
            )
            assertNull(provider.createBatchRecognizer(request))
            val engine = provider.createStreamingEngine(request)
            assertNotNull(engine)
            assertTrue(engineClass.isInstance(engine))

            prefs.primaryProviderId = providerId
            prefs.backupAsrEnabled = false
            val route = resolveAsrEntryRoute(prefs, providerId)
            val providerRoute = route as? AsrEntryRoute.JsProvider
            assertNotNull("Route for $providerId should use the provider path", providerRoute)
            assertEquals(providerId, providerRoute?.providerId)
            assertSame(provider, providerRoute?.provider)
            assertEquals(providerId.value, route.recordVendorId())
            assertTrue(isAsrEntryRouteConfigured(context, prefs, route))

            val replay = AsrRecordedAudioRouteResolver.resolve(context, prefs)
            assertSame(AsrRecordedAudioRouteKind.ReplayStream, replay.kind)
            assertTrue(replay.canContinue)
            assertEquals(providerId, replay.providerId)
        }

        prefs.primaryProviderId = ProviderId("wetype")
        prefs.backupAsrEnabled = true
        prefs.backupProviderId = ProviderId("doubao_ime")
        val plan = AsrParallelEngineFactory().resolvePlan(
            context = context,
            prefs = prefs,
            primaryProviderId = ProviderId("wetype"),
            backupProviderId = ProviderId("doubao_ime")
        )
        assertNotNull(plan)
        assertEquals(AsrParallelEngineDecision.UseParallel, plan?.decision)
        assertEquals("wetype", plan?.primaryLeg?.recordId)
        assertEquals("doubao_ime", plan?.backupLeg?.recordId)
    }
}
