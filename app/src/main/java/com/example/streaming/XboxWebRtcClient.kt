package com.example.streaming

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.data.model.GamepadState
import com.example.data.model.StreamTargetMode
import com.example.data.model.StreamTelemetry
import com.example.data.model.StreamingSessionState
import com.example.data.model.XboxAuthTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "XboxWebRtcClient"

class XboxWebRtcClient(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var inputChannel: DataChannel? = null
    private var controlChannel: DataChannel? = null
    private var messageChannel: DataChannel? = null

    private var remoteVideoTrack: VideoTrack? = null
    private var attachedRenderer: SurfaceViewRenderer? = null

    private val inputEncoder = XboxInputEncoder()
    private val currentGamepadState = AtomicReference(GamepadState())
    private var inputLoopJob: Job? = null
    private var statsJob: Job? = null
    private var sessionJob: Job? = null

    private var activeSessionUrlBase: String = ""
    private var activeGsToken: String = ""

    private var lastBytesReceived: Long = 0L
    private var lastStatsTimestampMs: Double = 0.0

    private val _sessionState = MutableStateFlow<StreamingSessionState>(StreamingSessionState.Idle)
    val sessionState: StateFlow<StreamingSessionState> = _sessionState.asStateFlow()

    private val _telemetry = MutableStateFlow(StreamTelemetry())
    val telemetry: StateFlow<StreamTelemetry> = _telemetry.asStateFlow()

    fun initRenderer(renderer: SurfaceViewRenderer) {
        ensureFactoryInitialized()
        val egl = eglBase ?: return
        if (attachedRenderer !== renderer) {
            runCatching {
                renderer.init(egl.eglBaseContext, null)
                renderer.setEnableHardwareScaler(true)
                renderer.setMirror(false)
            }
            attachedRenderer = renderer
            remoteVideoTrack?.addSink(renderer)
        }
    }

    fun detachRenderer(renderer: SurfaceViewRenderer) {
        if (attachedRenderer === renderer) {
            remoteVideoTrack?.removeSink(renderer)
            runCatching { renderer.release() }
            attachedRenderer = null
        }
    }

    fun updateGamepadState(newState: GamepadState) {
        val prev = currentGamepadState.getAndSet(newState)
        if (prev != newState) {
            // Zero-delay flush immediately on state transition without waiting for 8ms tick
            sendGamepadFrame(newState)
        }
    }

    fun startSession(
        tokens: XboxAuthTokens,
        mode: StreamTargetMode,
        targetId: String,
        targetName: String
    ) {
        stopSession()

        sessionJob = scope.launch {
            try {
                val baseUrl: String
                val gsToken: String
                val sessionPathPrefix: String
                val playPayload = JSONObject().apply {
                    put("titleId", if (mode == StreamTargetMode.CLOUD_GAMING) targetId else "")
                    put("systemUpdateGroup", "")
                    put("clientSessionId", UUID.randomUUID().toString())
                    put("settings", JSONObject().apply {
                        put("nanoVersion", "V3;WebrtcTransport.dll")
                        put("enableTextToSpeech", false)
                        put("highContrast", 0)
                        put("locale", "en-US")
                        put("useIceConnection", false)
                        put("timezoneOffsetMinutes", 0)
                        put("sdkType", "web")
                        put("osName", "android")
                    })
                    if (mode == StreamTargetMode.REMOTE_PLAY_CONSOLE) {
                        put("serverId", targetId)
                    }
                    put("fallbackRegionNames", JSONArray())
                }

                if (mode == StreamTargetMode.REMOTE_PLAY_CONSOLE) {
                    if (tokens.xhomeGsToken.isBlank()) {
                        _sessionState.value = StreamingSessionState.Error(
                            "Xbox Home Streaming token unavailable. Verify Remote Play is enabled on your console and sign in again."
                        )
                        return@launch
                    }
                    baseUrl = tokens.xhomeBaseUrl.trimEnd('/')
                    gsToken = tokens.xhomeGsToken
                    sessionPathPrefix = "v5/sessions/home"
                } else {
                    if (tokens.xcloudGsToken.isBlank()) {
                        _sessionState.value = StreamingSessionState.Error(
                            "Xbox Cloud Gaming requires an active Game Pass Ultimate subscription in a supported region."
                        )
                        return@launch
                    }
                    baseUrl = tokens.xcloudBaseUrl.trimEnd('/')
                    gsToken = tokens.xcloudGsToken
                    sessionPathPrefix = "v5/sessions/cloud"
                }

                activeGsToken = gsToken
                _sessionState.value = StreamingSessionState.Provisioning(
                    "Contacting Xbox Streaming (${if (mode == StreamTargetMode.REMOTE_PLAY_CONSOLE) "xHome" else "xCloud"})..."
                )

                val playRes = postJson(
                    url = "$baseUrl/$sessionPathPrefix/play",
                    token = gsToken,
                    body = playPayload
                )
                val sessionPath = playRes.optString("sessionPath", "")
                val sessionId = sessionPath.substringAfterLast('/').ifBlank {
                    playRes.optString("sessionId", "")
                }
                if (sessionId.isBlank()) {
                    throw IllegalStateException("Xbox streaming did not return a session ID.")
                }

                val sessionUrl = if (sessionPath.isNotBlank()) {
                    "$baseUrl/${sessionPath.trimStart('/')}"
                } else {
                    "$baseUrl/$sessionPathPrefix/$sessionId"
                }
                activeSessionUrlBase = sessionUrl

                // Poll until Provisioned
                _sessionState.value = StreamingSessionState.Provisioning(
                    "Waking target & allocating 60 FPS stream..."
                )
                waitForProvisioned(sessionUrl, gsToken)

                // Fetch session configuration (ICE servers & transport settings)
                _sessionState.value = StreamingSessionState.NegotiatingWebRtc(
                    "Negotiating WebRTC ICE & 60 FPS hardware pipeline..."
                )
                val configJson = getJson("$sessionUrl/configuration", gsToken)
                val iceServers = parseIceServers(configJson)

                // Build WebRTC PeerConnection & DataChannels on Android hardware decoder
                withContext(Dispatchers.Main) {
                    ensureFactoryInitialized()
                    createPeerConnection(iceServers, sessionUrl, gsToken)
                }

                val pc = peerConnection ?: throw IllegalStateException("Failed to create WebRTC PeerConnection.")
                val offerSdp = pc.awaitCreateOffer()
                pc.awaitSetLocalDescription(offerSdp)

                // Send SDP Offer to Xbox GSSV
                val sdpReqBody = JSONObject().apply {
                    put("messageType", "offer")
                    put("sdp", offerSdp.description)
                    put("configuration", JSONObject().apply {
                        put("chatConfiguration", JSONObject().apply {
                            put("bytesPerSample", 2)
                            put("expectedClipDurationMs", 20)
                            put("format", JSONObject().apply {
                                put("bitsPerSample", 16)
                                put("channels", 1)
                                put("codec", "opus")
                                put("sampleRate", 24000)
                            })
                            put("numChannels", 1)
                            put("sampleRate", 24000)
                        })
                        put("chat", JSONObject().apply { put("minVersion", 1); put("maxVersion", 1) })
                        put("control", JSONObject().apply { put("minVersion", 1); put("maxVersion", 3) })
                        put("input", JSONObject().apply { put("minVersion", 1); put("maxVersion", 8) })
                        put("message", JSONObject().apply { put("minVersion", 1); put("maxVersion", 1) })
                    })
                }
                postJson("$sessionUrl/sdp", gsToken, sdpReqBody)

                // Poll for Remote SDP Answer
                val remoteAnswerSdp = pollRemoteSdpAnswer(sessionUrl, gsToken)
                pc.awaitSetRemoteDescription(
                    SessionDescription(SessionDescription.Type.ANSWER, remoteAnswerSdp)
                )

                // Fetch & apply server ICE candidates
                pollAndAddRemoteIceCandidates(sessionUrl, gsToken, pc)

                _sessionState.value = StreamingSessionState.Connected(
                    sessionId = sessionId,
                    targetName = targetName,
                    mode = mode
                )

                startInputLoop()
                startStatsLoop()
            } catch (e: Exception) {
                Log.e(TAG, "Xbox streaming session failed", e)
                _sessionState.value = StreamingSessionState.Error(
                    e.localizedMessage ?: "Failed to establish Xbox Remote Play stream."
                )
            }
        }
    }

    fun stopSession() {
        sessionJob?.cancel()
        sessionJob = null
        inputLoopJob?.cancel()
        inputLoopJob = null
        statsJob?.cancel()
        statsJob = null

        val deleteUrl = activeSessionUrlBase
        val token = activeGsToken
        activeSessionUrlBase = ""
        activeGsToken = ""

        if (deleteUrl.isNotBlank() && token.isNotBlank()) {
            scope.launch {
                runCatching {
                    val req = Request.Builder()
                        .url(deleteUrl)
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build()
                    httpClient.newCall(req).execute().close()
                }
            }
        }

        runCatching { inputChannel?.close() }
        runCatching { controlChannel?.close() }
        runCatching { messageChannel?.close() }
        inputChannel = null
        controlChannel = null
        messageChannel = null

        remoteVideoTrack?.let { track ->
            attachedRenderer?.let { renderer -> track.removeSink(renderer) }
        }
        remoteVideoTrack = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        _sessionState.value = StreamingSessionState.Idle
        _telemetry.value = StreamTelemetry()
    }

    fun release() {
        stopSession()
        runCatching { attachedRenderer?.release() }
        attachedRenderer = null
        runCatching { peerConnectionFactory?.dispose() }
        peerConnectionFactory = null
        runCatching { eglBase?.release() }
        eglBase = null
        scope.cancel()
    }

    private fun ensureFactoryInitialized() {
        if (peerConnectionFactory != null) return
        val egl = EglBase.create()
        eglBase = egl
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
            .setAudioAttributes(audioAttributes)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .setUseStereoInput(false)
            .setUseStereoOutput(true)
            .createAudioDeviceModule()
        val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
        val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoDecoderFactory(decoderFactory)
            .setVideoEncoderFactory(encoderFactory)
            .createPeerConnectionFactory()
        audioDeviceModule.release()
    }

    private fun createPeerConnection(
        iceServers: List<PeerConnection.IceServer>,
        sessionUrl: String,
        gsToken: String
    ) {
        val factory = peerConnectionFactory ?: return
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE connection state: $state")
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                scope.launch {
                    runCatching {
                        val icePayload = JSONObject().apply {
                            put("candidate", candidate.sdp)
                            put("sdpMid", candidate.sdpMid)
                            put("sdpMLineIndex", candidate.sdpMLineIndex)
                        }
                        postJson("$sessionUrl/ice", gsToken, icePayload)
                    }
                }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    remoteVideoTrack = track
                    attachedRenderer?.let { renderer -> track.addSink(renderer) }
                } else if (track is AudioTrack) {
                    track.setEnabled(true)
                    track.setVolume(1.0)
                }
            }
        }) ?: throw IllegalStateException("Unable to instantiate PeerConnection")

        // Force receive-only video + audio transceivers for 60 FPS console stream
        pc.addTransceiver(org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO)
        pc.addTransceiver(org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO)

        // Create low-latency unordered/unreliable input channel
        val inputInit = DataChannel.Init().apply {
            ordered = false
            maxRetransmits = 0
        }
        inputChannel = pc.createDataChannel("input", inputInit)?.apply {
            registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {
                    val isOpen = state() == DataChannel.State.OPEN
                    _telemetry.value = _telemetry.value.copy(dataChannelOpen = isOpen)
                    if (isOpen) {
                        val meta = inputEncoder.buildClientMetadataPacket(1920, 1080, 60)
                        send(DataChannel.Buffer(ByteBuffer.wrap(meta), true))
                    }
                }
                override fun onMessage(buffer: DataChannel.Buffer?) {
                    buffer?.data?.let { buf ->
                        inputEncoder.parseRumblePacket(buf)?.let { (low, high) ->
                            triggerHapticRumble(low, high)
                        }
                    }
                }
            })
        }

        // Control DataChannel (reliable) for 60 FPS video keyframe & bitrate hints
        val reliableInit = DataChannel.Init().apply { ordered = true }
        controlChannel = pc.createDataChannel("control", reliableInit)?.apply {
            registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {
                    if (state() == DataChannel.State.OPEN) {
                        val authMsg = JSONObject().apply {
                            put("message", "authorizationRequest")
                            put("accessKey", "4BDB3609-C1F1-4195-9B37-FEFF45DA8B8E")
                        }.toString()
                        send(
                            DataChannel.Buffer(
                                ByteBuffer.wrap(authMsg.toByteArray(StandardCharsets.UTF_8)),
                                false
                            )
                        )
                        val keyframeMsg = JSONObject().apply {
                            put("message", "videoChannelConfig")
                            put("maxVideoSdpSize", 16384)
                            put("targetFps", 60)
                        }.toString()
                        send(
                            DataChannel.Buffer(
                                ByteBuffer.wrap(keyframeMsg.toByteArray(StandardCharsets.UTF_8)),
                                false
                            )
                        )
                    }
                }
                override fun onMessage(buffer: DataChannel.Buffer?) {}
            })
        }

        messageChannel = pc.createDataChannel("message", reliableInit)?.apply {
            registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}
                override fun onStateChange() {
                    if (state() == DataChannel.State.OPEN) {
                        val handshake = JSONObject().apply {
                            put("type", "Handshake")
                            put("version", "messageV1")
                            put("id", UUID.randomUUID().toString())
                        }.toString()
                        send(
                            DataChannel.Buffer(
                                ByteBuffer.wrap(handshake.toByteArray(StandardCharsets.UTF_8)),
                                false
                            )
                        )
                    }
                }
                override fun onMessage(buffer: DataChannel.Buffer?) {}
            })
        }

        peerConnection = pc
    }

    private fun startInputLoop() {
        inputLoopJob?.cancel()
        inputLoopJob = scope.launch {
            while (isActive) {
                sendGamepadFrame(currentGamepadState.get())
                delay(8L) // 125 Hz polling cadence
            }
        }
    }

    private fun sendGamepadFrame(state: GamepadState) {
        val ch = inputChannel ?: return
        if (ch.state() != DataChannel.State.OPEN) return
        val packet = inputEncoder.buildGamepadPacket(state)
        ch.send(DataChannel.Buffer(ByteBuffer.wrap(packet), true))
    }

    private fun startStatsLoop() {
        statsJob?.cancel()
        lastBytesReceived = 0L
        lastStatsTimestampMs = 0.0
        statsJob = scope.launch {
            while (isActive) {
                delay(1000L)
                val pc = peerConnection ?: continue
                pc.getStats { report ->
                    var fps = _telemetry.value.fps
                    var rttMs = _telemetry.value.rttMs
                    var jitterMs = _telemetry.value.jitterMs
                    var packetsLost = _telemetry.value.packetsLost
                    var bitrateMbps = _telemetry.value.bitrateMbps
                    var resolution = _telemetry.value.resolution

                    for (stat in report.statsMap.values) {
                        when (stat.type) {
                            "inbound-rtp" -> {
                                val kind = stat.members["kind"]?.toString()
                                    ?: stat.members["mediaType"]?.toString()
                                if (kind == "video") {
                                    (stat.members["framesPerSecond"] as? Number)?.let {
                                        fps = it.toInt()
                                    }
                                    (stat.members["packetsLost"] as? Number)?.let {
                                        packetsLost = it.toInt()
                                    }
                                    (stat.members["jitter"] as? Number)?.let {
                                        jitterMs = it.toDouble() * 1000.0
                                    }
                                    val w = (stat.members["frameWidth"] as? Number)?.toInt() ?: 0
                                    val h = (stat.members["frameHeight"] as? Number)?.toInt() ?: 0
                                    if (w > 0 && h > 0) {
                                        resolution = "${w}x${h}"
                                    }
                                    val bytes = (stat.members["bytesReceived"] as? Number)?.toLong() ?: 0L
                                    val ts = stat.timestampUs / 1000.0
                                    if (lastStatsTimestampMs > 0 && ts > lastStatsTimestampMs) {
                                        val deltaBytes = (bytes - lastBytesReceived).coerceAtLeast(0L)
                                        val deltaSec = (ts - lastStatsTimestampMs) / 1000.0
                                        bitrateMbps = (deltaBytes * 8.0) / (deltaSec * 1_000_000.0)
                                    }
                                    lastBytesReceived = bytes
                                    lastStatsTimestampMs = ts
                                }
                            }
                            "candidate-pair" -> {
                                val state = stat.members["state"]?.toString()
                                if (state == "succeeded") {
                                    (stat.members["currentRoundTripTime"] as? Number)?.let {
                                        rttMs = (it.toDouble() * 1000.0).toInt()
                                    }
                                }
                            }
                        }
                    }

                    _telemetry.value = _telemetry.value.copy(
                        fps = fps,
                        rttMs = rttMs,
                        jitterMs = jitterMs,
                        bitrateMbps = bitrateMbps,
                        packetsLost = packetsLost,
                        resolution = resolution
                    )
                }
            }
        }
    }

    private fun triggerHapticRumble(lowFreq: Int, highFreq: Int) {
        val amplitude = ((lowFreq + highFreq) / 2).coerceIn(0, 255)
        if (amplitude < 12) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                mgr.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(35L, amplitude))
            }
        }
    }

    private suspend fun waitForProvisioned(sessionUrl: String, gsToken: String) {
        repeat(45) {
            val stateJson = getJson("$sessionUrl/state", gsToken)
            val state = stateJson.optString("state", "")
            when (state.lowercase()) {
                "provisioned" -> return
                "failed" -> {
                    val details = stateJson.optJSONObject("errorDetails")
                    val msg = details?.optString("message")
                        ?: "Xbox streaming session failed to provision."
                    throw IllegalStateException(msg)
                }
            }
            delay(1000L)
        }
        throw IllegalStateException("Timed out waiting for Xbox console/cloud provisioning.")
    }

    private suspend fun pollRemoteSdpAnswer(sessionUrl: String, gsToken: String): String {
        repeat(25) {
            val res = getJson("$sessionUrl/sdp", gsToken)
            val exchange = res.optString("exchangeResponse", "")
            if (exchange.isNotBlank()) {
                val parsed = JSONObject(exchange)
                val sdp = parsed.optString("sdp", "")
                if (sdp.isNotBlank()) return sdp
            }
            delay(400L)
        }
        throw IllegalStateException("Timed out waiting for WebRTC SDP answer from Xbox server.")
    }

    private suspend fun pollAndAddRemoteIceCandidates(
        sessionUrl: String,
        gsToken: String,
        pc: PeerConnection
    ) {
        repeat(6) {
            runCatching {
                val res = getJson("$sessionUrl/ice", gsToken)
                val exchange = res.optString("exchangeResponse", "")
                if (exchange.isNotBlank()) {
                    val arr = JSONArray(exchange)
                    for (i in 0 until arr.length()) {
                        val c = arr.getJSONObject(i)
                        val candidate = c.optString("candidate", "")
                        val sdpMid = c.optString("sdpMid", "0")
                        val sdpMLineIndex = c.optInt("sdpMLineIndex", 0)
                        if (candidate.isNotBlank()) {
                            pc.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
                        }
                    }
                    if (arr.length() > 0) return
                }
            }
            delay(500L)
        }
    }

    private fun parseIceServers(configJson: JSONObject): List<PeerConnection.IceServer> {
        val list = mutableListOf<PeerConnection.IceServer>()
        val serverDetails = configJson.optJSONObject("serverDetails")
        val stun = serverDetails?.optString("stunServerAddress", "").orEmpty()
        if (stun.isNotBlank()) {
            list.add(PeerConnection.IceServer.builder("stun:$stun:3478").createIceServer())
        }
        if (list.isEmpty()) {
            list.add(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
            )
        }
        return list
    }

    private fun postJson(url: String, token: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return httpClient.newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Xbox streaming API error (HTTP ${response.code}): $raw")
            }
            if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private fun getJson(url: String, token: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .get()
            .build()

        return httpClient.newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful && response.code != 202) {
                throw IllegalStateException("Xbox streaming poll error (HTTP ${response.code})")
            }
            if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private suspend fun PeerConnection.awaitCreateOffer(): SessionDescription =
        suspendCancellableCoroutine { cont ->
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            }
            createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp != null) cont.resume(sdp)
                    else cont.resumeWithException(IllegalStateException("Null SDP offer"))
                }
                override fun onSetSuccess() {}
                override fun onCreateFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Create SDP offer failed"))
                }
                override fun onSetFailure(err: String?) {}
            }, constraints)
        }

    private suspend fun PeerConnection.awaitSetLocalDescription(sdp: SessionDescription) =
        suspendCancellableCoroutine<Unit> { cont ->
            setLocalDescription(object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onSetSuccess() { cont.resume(Unit) }
                override fun onCreateFailure(err: String?) {}
                override fun onSetFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Set local SDP failed"))
                }
            }, sdp)
        }

    private suspend fun PeerConnection.awaitSetRemoteDescription(sdp: SessionDescription) =
        suspendCancellableCoroutine<Unit> { cont ->
            setRemoteDescription(object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onSetSuccess() { cont.resume(Unit) }
                override fun onCreateFailure(err: String?) {}
                override fun onSetFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Set remote SDP failed"))
                }
            }, sdp)
        }
}
