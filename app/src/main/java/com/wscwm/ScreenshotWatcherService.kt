package com.wscwm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

class ScreenshotWatcherService : Service() {

    companion object {
        const val ACTION_START_AUTO_EDIT = "com.wscwm.ACTION_START_AUTO_EDIT"
        const val ACTION_STOP_AUTO_EDIT = "com.wscwm.ACTION_STOP_AUTO_EDIT"
        const val ACTION_EXIT_APP = "com.wscwm.ACTION_EXIT_APP"
        const val BROADCAST_EXIT_APP = "com.wscwm.BROADCAST_EXIT_APP"
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val scanSignals = Channel<Unit>(Channel.CONFLATED)
    private var observerWorkerStarted = false
    private var handlerThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var observer: ContentObserver? = null

    private data class MediaCandidate(val id: Long, val displayName: String)

    private var watcherStartedAtSec: Long = 0L
    private val processedIds = Collections.synchronizedSet(mutableSetOf<Long>())
    private val inFlightIds = Collections.synchronizedSet(mutableSetOf<Long>())

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("processed_ids", emptySet()) ?: emptySet()
        processedIds.addAll(saved.mapNotNull { it.toLongOrNull() })

        handlerThread = HandlerThread("ScreenshotWatcherThread").apply { start() }
        backgroundHandler = Handler(handlerThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EXIT_APP) {
            _isRunning.value = false
            unregisterObserver()
            sendBroadcast(Intent(BROADCAST_EXIT_APP).setPackage(packageName))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        if (intent?.action == ACTION_STOP_AUTO_EDIT) {
            _isRunning.value = false
            unregisterObserver()
            startForeground(1001, createNotification(watching = false))
            return START_STICKY
        }
        startForeground(1001, createNotification(watching = true))
        if (!_isRunning.value) {
            watcherStartedAtSec = System.currentTimeMillis() / 1000L
        }
        _isRunning.value = true
        registerObserver()
        return START_STICKY
    }

    private fun registerObserver() {
        if (!observerWorkerStarted) {
            observerWorkerStarted = true
            serviceScope.launch {
                for (signal in scanSignals) {
                    try {
                        handleMediaStoreChange()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
        if (observer != null) return

        observer = object : ContentObserver(backgroundHandler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                scanSignals.trySend(Unit)
            }
        }

        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer!!
        )
    }

    private fun unregisterObserver() {
        observer?.let {
            contentResolver.unregisterContentObserver(it)
            observer = null
        }
    }

    private suspend fun handleMediaStoreChange() {
        if (!_isRunning.value) return
        val prefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val treeUriStr = prefs.getString("tree_uri", null) ?: return
        val (detectedW, detectedH) = ImageProcessor.getDeviceScreenSize(this)

        val refW = prefs.getInt("ref_screen_w", detectedW).coerceAtLeast(1)
        val refH = prefs.getInt("ref_screen_h", detectedH).coerceAtLeast(1)
        val portraitTrim = prefs.readTrim("p")
        val landscapeTrim = prefs.readTrim("l")

        val wmPosition = prefs.getString("wm_position", "bottom-right") ?: "bottom-right"
        val wmX = prefs.getInt("wm_x", 24).coerceAtLeast(0)
        val wmY = prefs.getInt("wm_y", 24).coerceAtLeast(0)
        val removeWmMargin = prefs.getBoolean("remove_wm_margin", false)
        val addTimestamp = prefs.getBoolean("add_timestamp", false)
        val timestampPosition = prefs.getString("timestamp_position", "bottom-center") ?: "bottom-center"
        val playDingOnCopy = prefs.getBoolean("play_ding_on_copy", true)
        val watermarkFile = File(filesDir, "watermark.png").takeIf { it.exists() }
        val wmMode = prefs.readWatermarkMode(hasImageFile = watermarkFile != null)
        val textWm = prefs.readTextWatermark()

        val rootTreeUri = Uri.parse(treeUriStr)
        val nowSec = System.currentTimeMillis() / 1000L
        val thirtySecondsAgo = nowSec - 30L
        val minModifiedSec = if (watcherStartedAtSec > 0L) {
            maxOf(thirtySecondsAgo, watcherStartedAtSec - 1L)
        } else {
            thirtySecondsAgo
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED
        )

        val selectionClause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.DATE_MODIFIED} >= ? AND ${MediaStore.Images.Media.MIME_TYPE} LIKE 'image/%' AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            "${MediaStore.Images.Media.DATE_MODIFIED} >= ? AND ${MediaStore.Images.Media.MIME_TYPE} LIKE 'image/%'"
        }

        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val queryArgs = Bundle().apply {
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selectionClause)
                putStringArray(
                    android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                    arrayOf(minModifiedSec.toString())
                )
                putStringArray(
                    android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS,
                    arrayOf(
                        MediaStore.Images.Media.DATE_MODIFIED,
                        MediaStore.Images.Media._ID
                    )
                )
                putInt(
                    android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION,
                    android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                )
            }
            contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, queryArgs, null)
        } else {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selectionClause,
                arrayOf(minModifiedSec.toString()),
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
            )
        }

        val candidates = mutableListOf<MediaCandidate>()

        cursor?.use {
            val idCol = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = it.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (it.moveToNext()) {
                val id = it.getLong(idCol)
                if (!processedIds.contains(id) && !inFlightIds.contains(id)) {
                    val name = it.getString(nameCol)
                    if (!name.isNullOrBlank()) {
                        candidates.add(MediaCandidate(id, name))
                    }
                }
            }
        }

        if (candidates.isEmpty()) return

        var chosenCandidate: MediaCandidate? = null
        var targetDocUri: Uri? = null
        val staleBurstIds = mutableListOf<Long>()

        for (attempt in 1..4) {
            val treeFiles = listTreeDocumentsByName(rootTreeUri)
            for (candidate in candidates) {
                val matchedUri = treeFiles[candidate.displayName]
                if (matchedUri != null) {
                    if (chosenCandidate == null) {
                        chosenCandidate = candidate
                        targetDocUri = matchedUri
                    } else {
                        staleBurstIds.add(candidate.id)
                    }
                }
            }
            if (chosenCandidate != null) break
            if (attempt < 4) delay(250)
        }

        val chosen = chosenCandidate ?: return
        val chosenDocUri = targetDocUri ?: return
        if (!inFlightIds.add(chosen.id)) return

        try {
            val outcome = ImageProcessor.processAndOverwrite(
                context = this@ScreenshotWatcherService,
                targetFileUri = chosenDocUri,
                refScreenWidth = refW,
                refScreenHeight = refH,
                portraitTrim = portraitTrim,
                landscapeTrim = landscapeTrim,
                watermarkMode = wmMode,
                watermarkFile = watermarkFile,
                watermarkPosition = wmPosition,
                watermarkX = wmX,
                watermarkY = wmY,
                textWatermark = textWm,
                removeWatermarkMargin = removeWmMargin,
                addTimestamp = addTimestamp,
                timestampPosition = timestampPosition
            )

            if (outcome.success) {
                val idsToMark = mutableListOf(chosen.id)
                idsToMark.addAll(staleBurstIds)
                processedIds.addAll(idsToMark)
                persistProcessedIds(idsToMark)

                val mediaUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    chosen.id
                )
                withContext(Dispatchers.Main) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(
                        ClipData.newUri(contentResolver, "Screenshot", mediaUri)
                    )
                    if (playDingOnCopy) {
                        playCopyDing()
                    }
                    Toast.makeText(
                        applicationContext,
                        "Screenshot Copied!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } finally {
            inFlightIds.remove(chosen.id)
        }
    }

    private fun playCopyDing() {
        var player: MediaPlayer? = null
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return
            }
            val afd = resources.openRawResourceFd(R.raw.beep) ?: return
            player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            try {
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                afd.close()
            }
            player.setOnCompletionListener { it.releaseSafely() }
            player.setOnErrorListener { mp, _, _ ->
                mp.releaseSafely()
                true
            }
            player.prepare()
            player.start()
        } catch (_: Exception) {
            player?.releaseSafely()
        }
    }

    private fun MediaPlayer.releaseSafely() {
        try {
            release()
        } catch (_: Exception) {
        }
    }

    private fun listTreeDocumentsByName(treeUri: Uri): Map<String, Uri> {
        val result = HashMap<String, Uri>()
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )

        contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val childDocId = cursor.getString(idCol) ?: continue
                val childName = cursor.getString(nameCol) ?: continue
                result[childName] = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
            }
        }
        return result
    }

    private fun persistProcessedIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val prefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val currentSet = prefs.getStringSet("processed_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (currentSet.size > 150) currentSet.clear()
        ids.forEach { currentSet.add(it.toString()) }
        prefs.edit().putStringSet("processed_ids", currentSet).apply()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "watcher_channel",
                "Screenshot Auto-Edit",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun createNotification(watching: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = Intent(this, ScreenshotWatcherService::class.java).apply {
            action = if (watching) ACTION_STOP_AUTO_EDIT else ACTION_START_AUTO_EDIT
        }
        val togglePendingIntent = if (watching) {
            PendingIntent.getService(
                this,
                1,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getForegroundService(
                this,
                3,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val exitIntent = Intent(this, ScreenshotWatcherService::class.java).apply {
            action = ACTION_EXIT_APP
        }
        val exitPendingIntent = PendingIntent.getService(
            this,
            2,
            exitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, "watcher_channel")
            .setContentTitle("Screenshot CWM")
            .setContentText(if (watching) "Ready for a new screenshot." else "Auto-Edit stopped.")
            .setSmallIcon(R.drawable.ic_stat_cwm)
            .setColor(0xFF348658.toInt())
            .setContentIntent(openPendingIntent)
            .addAction(0, if (watching) "Stop" else "Start", togglePendingIntent)
            .addAction(0, "Exit", exitPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        scanSignals.close()
        unregisterObserver()
        handlerThread?.quitSafely()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
