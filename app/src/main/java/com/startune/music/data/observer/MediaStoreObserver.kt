package com.startune.music.data.observer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.startune.music.utils.audioVolumeNames
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreObserver @Inject constructor(
    @ApplicationContext private val context: Context
) : ContentObserver(Handler(Looper.getMainLooper())), DefaultLifecycleObserver {

    private val _mediaStoreChanges = MutableSharedFlow<Unit>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val mediaStoreChanges: SharedFlow<Unit> = _mediaStoreChanges.asSharedFlow()

    private val _externalMediaStoreChanges = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val externalMediaStoreChanges: SharedFlow<Unit> = _externalMediaStoreChanges.asSharedFlow()

    private val _storageVolumeChanges = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val storageVolumeChanges: SharedFlow<Unit> = _storageVolumeChanges.asSharedFlow()

    private val registrationLock = Any()

    @Volatile
    private var isRegistered: Boolean = false

    @Volatile
    private var isVolumeReceiverRegistered: Boolean = false

    @Volatile
    private var registeredVolumes: Set<String> = emptySet()

    private val storageVolumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            Timber.tag(TAG).i("Storage volume broadcast received: %s", action)
            refreshVolumeObservers(force = true)
            _mediaStoreChanges.tryEmit(Unit)
            _externalMediaStoreChanges.tryEmit(Unit)
            _storageVolumeChanges.tryEmit(Unit)
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun register() {
        synchronized(registrationLock) {
            registerVolumeReceiverLocked()
            val volumes = audioVolumeNames(context)
            val volumeSet = volumes.toSet()
            if (isRegistered && volumeSet == registeredVolumes) return
            if (isRegistered) {
                runCatching { context.contentResolver.unregisterContentObserver(this) }
            }
            // Observe every volume, not just the primary one, or a song added to
            // the SD card never triggers a rescan.
            for (volumeName in volumes) {
                runCatching {
                    context.contentResolver.registerContentObserver(
                        MediaStore.Audio.Media.getContentUri(volumeName),
                        true,
                        this
                    )
                    context.contentResolver.registerContentObserver(
                        MediaStore.Files.getContentUri(volumeName),
                        true,
                        this
                    )
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to observe MediaStore volume %s", volumeName)
                }
            }
            registeredVolumes = volumeSet
            isRegistered = true
        }
    }

    fun refreshVolumeObservers(force: Boolean = false) {
        synchronized(registrationLock) {
            if (!isRegistered && !force) return
            val volumes = audioVolumeNames(context)
            val volumeSet = volumes.toSet()
            if (!force && isRegistered && volumeSet == registeredVolumes) return
            if (isRegistered) {
                runCatching { context.contentResolver.unregisterContentObserver(this) }
                isRegistered = false
            }
            for (volumeName in volumes) {
                runCatching {
                    context.contentResolver.registerContentObserver(
                        MediaStore.Audio.Media.getContentUri(volumeName),
                        true,
                        this
                    )
                    context.contentResolver.registerContentObserver(
                        MediaStore.Files.getContentUri(volumeName),
                        true,
                        this
                    )
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to observe MediaStore volume %s", volumeName)
                }
            }
            registeredVolumes = volumeSet
            isRegistered = true
        }
    }

    fun unregister() {
        synchronized(registrationLock) {
            if (isRegistered) {
                runCatching { context.contentResolver.unregisterContentObserver(this) }
                isRegistered = false
                registeredVolumes = emptySet()
            }
            unregisterVolumeReceiverLocked()
        }
    }

    private fun registerVolumeReceiverLocked() {
        if (isVolumeReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addAction(Intent.ACTION_MEDIA_SCANNER_FINISHED)
            addDataScheme("file")
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                storageVolumeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            isVolumeReceiverRegistered = true
        }.onFailure { error ->
            Timber.tag(TAG).w(error, "Failed to register storage volume receiver")
        }
    }

    private fun unregisterVolumeReceiverLocked() {
        if (!isVolumeReceiverRegistered) return
        runCatching { context.unregisterReceiver(storageVolumeReceiver) }
        isVolumeReceiverRegistered = false
    }

    override fun onStart(owner: LifecycleOwner) {
        register()
    }

    override fun onStop(owner: LifecycleOwner) {
        unregister()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        unregister()
        owner.lifecycle.removeObserver(this)
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        super.onChange(selfChange, uri)
        _mediaStoreChanges.tryEmit(Unit)
        _externalMediaStoreChanges.tryEmit(Unit)
    }

    fun forceRescan() {
        _mediaStoreChanges.tryEmit(Unit)
    }

    companion object {
        private const val TAG = "MediaStoreObserver"
    }
}
