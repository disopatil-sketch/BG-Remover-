package com.example.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.ai.LiveBgType
import com.example.ai.LiveVideoSegmenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "VideoExporter"

object VideoExporter {

    /**
     * Encodes a list of segmented Bitmap frames into a standard H.264 MP4 file and saves it to MediaStore.
     */
    suspend fun encodeFramesToMp4(
        context: Context,
        frames: List<Bitmap>,
        fps: Int = 12
    ): Result<Pair<File, Uri>> = withContext(Dispatchers.Default) {
        runCatching {
            require(frames.isNotEmpty()) { "No frames captured to export." }
            // Ensure even dimensions required by H.264 encoders
            val first = frames.first()
            val width = (first.width / 2) * 2
            val height = (first.height / 2) * 2
            require(width >= 64 && height >= 64) { "Video dimensions too small." }

            val outDir = File(context.filesDir, "videos").apply { mkdirs() }
            val outFile = File(outDir, "BG_Live_${System.currentTimeMillis()}.mp4")

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_400_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val dstRect = Rect(0, 0, width, height)
            var lastPtsUs = -1L

            try {
                frames.forEachIndexed { index, frame ->
                    val canvas: Canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawBitmap(frame, null, dstRect, paint)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drainEncoder(
                        encoder,
                        muxer,
                        bufferInfo,
                        endOfStream = false,
                        frameDurationUs = frameDurationUs,
                        lastPtsUs = lastPtsUs,
                        trackIndex = trackIndex,
                        muxerStarted = muxerStarted
                    ) { ti, started, pts ->
                        trackIndex = ti
                        muxerStarted = started
                        lastPtsUs = pts
                    }
                    if (index == frames.lastIndex) {
                        encoder.signalEndOfInputStream()
                    }
                }
                drainEncoder(
                    encoder,
                    muxer,
                    bufferInfo,
                    endOfStream = true,
                    frameDurationUs = frameDurationUs,
                    lastPtsUs = lastPtsUs,
                    trackIndex = trackIndex,
                    muxerStarted = muxerStarted
                ) { ti, started, pts ->
                    trackIndex = ti
                    muxerStarted = started
                    lastPtsUs = pts
                }
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
                runCatching { inputSurface.release() }
                if (muxerStarted) {
                    runCatching { muxer.stop() }
                }
                runCatching { muxer.release() }
            }

            val galleryUri = saveMp4ToGallery(context, outFile)
            outFile to galleryUri
        }.onFailure { e ->
            Log.e(TAG, "Failed to encode live video MP4", e)
        }
    }

    /**
     * Processes an imported gallery video URI frame-by-frame with real-time AI background removal/replacement.
     */
    suspend fun processImportedVideo(
        context: Context,
        videoUri: Uri,
        segmenter: LiveVideoSegmenter,
        bgType: LiveBgType,
        solidColor: Int,
        bgImage: Bitmap?,
        bgKey: String,
        blurRadius: Int,
        onProgress: (Float) -> Unit
    ): Result<Pair<File, Uri>> = withContext(Dispatchers.Default) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
            val cappedDurationMs = durationMs.coerceAtMost(8000L)
            val fps = 10
            val stepUs = 1_000_000L / fps
            val totalFrames = ((cappedDurationMs * 1000L) / stepUs).toInt().coerceIn(5, 80)

            val processedFrames = ArrayList<Bitmap>(totalFrames)
            try {
                for (i in 0 until totalFrames) {
                    val timeUs = i * stepUs
                    val rawFrame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: continue
                    val scaled = BitmapEngine.downscaleIfNeeded(rawFrame, 640)
                    val segmented = segmenter.processFrame(
                        frame = scaled,
                        bgType = bgType,
                        solidColor = solidColor,
                        bgImage = bgImage,
                        bgKey = bgKey,
                        blurRadius = blurRadius
                    )
                    processedFrames.add(segmented)
                    onProgress(((i + 1).toFloat() / totalFrames.toFloat()) * 0.85f)
                }
            } finally {
                runCatching { retriever.release() }
            }

            val result = encodeFramesToMp4(context, processedFrames, fps = fps).getOrThrow()
            onProgress(1f)
            result
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        frameDurationUs: Long,
        lastPtsUs: Long,
        trackIndex: Int,
        muxerStarted: Boolean,
        onState: (Int, Boolean, Long) -> Unit
    ) {
        var curTrack = trackIndex
        var started = muxerStarted
        var curLastPts = lastPtsUs
        val timeoutUs = if (endOfStream) 10_000L else 2_000L
        var loops = 0
        while (loops < 60) {
            loops++
            val status = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!started) {
                        curTrack = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        started = true
                        onState(curTrack, started, curLastPts)
                    }
                }
                status >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(status)
                    if (encodedData != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && started) {
                        if (bufferInfo.presentationTimeUs <= curLastPts) {
                            bufferInfo.presentationTimeUs = curLastPts + frameDurationUs
                        }
                        curLastPts = bufferInfo.presentationTimeUs
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(curTrack, encodedData, bufferInfo)
                        onState(curTrack, started, curLastPts)
                    }
                    encoder.releaseOutputBuffer(status, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun saveMp4ToGallery(context: Context, file: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/BG Remover")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return Uri.fromFile(file)
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
