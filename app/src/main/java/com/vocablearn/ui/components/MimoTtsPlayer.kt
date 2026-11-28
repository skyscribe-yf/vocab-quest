package com.vocablearn.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.vocablearn.data.tts.MimoTtsCache
import com.vocablearn.data.tts.MimoTtsCacheEntry
import com.vocablearn.data.tts.MimoTtsCacheKey
import com.vocablearn.data.tts.MimoTtsResult
import com.vocablearn.data.tts.MimoTtsService
import com.vocablearn.data.tts.MimoTtsRequest
import com.vocablearn.data.tts.MimoTtsNetworkAvailability
import com.vocablearn.data.tts.MimoVoiceProvider
import com.vocablearn.data.tts.canSynthesizeMimoCacheMiss
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Foreground-only cache-file playback for a successful optional MiMo synthesis request. */
// ponytail: cloud speech has no background playback or media notification; add a MediaSessionService if needed.
internal class MimoTtsPlayer(
    context: Context,
    private val service: MimoTtsService,
    private val cache: MimoTtsCache,
    private val voiceProvider: MimoVoiceProvider,
    private val networkAvailability: MimoTtsNetworkAvailability =
        AndroidMimoNetworkAvailability(context.applicationContext),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val cacheKeyModel: String = MimoTtsRequest.MODEL_ID,
    private val cacheKeyFormat: String = MimoTtsRequest.AUDIO_FORMAT,
) : RemoteWordSpeaker {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val lock = Any()

    private var requestId = 0L
    private var work: Job? = null
    private var closed = false
    private var player: ExoPlayer? = null
    private var cacheEntry: MimoTtsCacheEntry? = null
    private var activePlaybackId: Long? = null
    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private var resumeOnFocusGain = false

    override fun play(text: String, onFallback: () -> Unit) {
        val newWork = synchronized(lock) {
            if (closed) return
            requestId += 1
            work?.cancel()
            val id = requestId
            scope.launch(start = CoroutineStart.LAZY) {
                playRequest(id, text, onFallback)
            }.also { work = it }
        }
        newWork.start()
    }

    private suspend fun playRequest(id: Long, text: String, onFallback: () -> Unit) {
        withContext(mainDispatcher) {
            if (isCurrent(id)) releasePlayback()
        }
        try {
            // Capture before lookup so a clear at any point in this request blocks its later write.
            val writeToken = cache.newWriteToken()
            val voice = voiceProvider.currentVoice()
            val cacheKey = MimoTtsCacheKey.forRequest(
                text = text,
                model = cacheKeyModel,
                voice = voice,
                format = cacheKeyFormat,
            )
            val cachedEntry = withContext(ioDispatcher) { cache.find(cacheKey) }
            if (cachedEntry != null) {
                withContext(mainDispatcher) {
                    if (isCurrent(id)) startPlayback(id, cachedEntry, onFallback)
                }
                return
            }

            if (!canSynthesizeMimoCacheMiss(networkAvailability)) {
                withContext(mainDispatcher) { fallbackIfCurrent(id, onFallback) }
                return
            }
            val result = withContext(ioDispatcher) { service.synthesize(text, voice) }
            currentCoroutineContext().ensureActive()
            val wavBytes = (result as? MimoTtsResult.Success)?.wavBytes ?: run {
                withContext(mainDispatcher) { fallbackIfCurrent(id, onFallback) }
                return
            }
            val cachedEntryAfterSynthesis = withContext(ioDispatcher) { cache.write(writeToken, cacheKey, wavBytes) }
                ?: run {
                    withContext(mainDispatcher) { fallbackIfCurrent(id, onFallback) }
                    return
                }
            currentCoroutineContext().ensureActive()
            withContext(mainDispatcher) {
                if (isCurrent(id)) startPlayback(id, cachedEntryAfterSynthesis, onFallback)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            withContext(mainDispatcher) { fallbackIfCurrent(id, onFallback) }
        }
    }

    override fun stop() {
        synchronized(lock) {
            requestId += 1
            work?.cancel()
            work = null
        }
        releaseOnMain()
    }

    override fun shutdown() {
        synchronized(lock) {
            if (closed) return
            closed = true
            requestId += 1
            work?.cancel()
            work = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            releasePlayback()
            scope.cancel()
        } else {
            scope.launch {
                releasePlayback()
                scope.cancel()
            }
        }
    }

    private fun startPlayback(id: Long, entry: MimoTtsCacheEntry, onFallback: () -> Unit) {
        if (!requestAudioFocus()) {
            fallbackIfCurrent(id, onFallback)
            return
        }

        cacheEntry = entry
        activePlaybackId = id
        registerNoisyReceiver()
        val playbackListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && isActivePlayback(id)) {
                    releasePlayback()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isActivePlayback(id)) {
                    val failedEntry = cacheEntry
                    releasePlayback()
                    failedEntry?.let { failed -> scope.launch(ioDispatcher) { cache.remove(failed) } }
                    fallbackIfCurrent(id, onFallback)
                }
            }
        }
        player = ExoPlayer.Builder(appContext).build().apply {
            setAudioAttributes(SPEECH_AUDIO_ATTRIBUTES, false)
            setHandleAudioBecomingNoisy(false)
            addListener(playbackListener)
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(entry.file)))
            prepare()
            play()
        }
    }

    private fun fallbackIfCurrent(id: Long, onFallback: () -> Unit) {
        if (!isCurrent(id)) return
        releasePlayback()
        onFallback()
    }

    private fun releaseOnMain() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            releasePlayback()
        } else {
            scope.launch { releasePlayback() }
        }
    }

    private fun releasePlayback() {
        activePlaybackId = null
        resumeOnFocusGain = false
        player?.release()
        player = null
        unregisterNoisyReceiver()
        focusRequest?.let(audioManager::abandonAudioFocusRequest)
        focusRequest = null
        cacheEntry = null
    }

    private fun requestAudioFocus(): Boolean {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(PLATFORM_SPEECH_AUDIO_ATTRIBUTES)
            .setOnAudioFocusChangeListener(::onAudioFocusChange)
            .build()
        focusRequest = request
        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun onAudioFocusChange(change: Int) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            handleAudioFocusChange(change)
        } else {
            scope.launch { handleAudioFocusChange(change) }
        }
    }

    private fun handleAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnFocusGain = player?.isPlaying == true
                player?.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> player?.volume = DUCKED_VOLUME
            AudioManager.AUDIOFOCUS_GAIN -> {
                player?.volume = FULL_VOLUME
                if (resumeOnFocusGain) player?.play()
                resumeOnFocusGain = false
            }
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        ContextCompat.registerReceiver(
            appContext,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        appContext.unregisterReceiver(noisyReceiver)
        noisyReceiverRegistered = false
    }

    private fun isCurrent(id: Long): Boolean = synchronized(lock) { !closed && requestId == id }

    private fun isActivePlayback(id: Long): Boolean = activePlaybackId == id

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) stop()
        }
    }

    private companion object {
        const val DUCKED_VOLUME = 0.2f
        const val FULL_VOLUME = 1f
        val SPEECH_AUDIO_ATTRIBUTES = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        val PLATFORM_SPEECH_AUDIO_ATTRIBUTES = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}

private class AndroidMimoNetworkAvailability(
    private val context: Context,
) : MimoTtsNetworkAvailability {
    override fun isValidated(): Boolean = runCatching {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        connectivity.activeNetwork?.let { network ->
            connectivity.getNetworkCapabilities(network)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        } ?: false
    }.getOrDefault(false)
}
