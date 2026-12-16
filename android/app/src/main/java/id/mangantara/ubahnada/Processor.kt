package id.mangantara.ubahnada

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ProsesGagal(pesan: String) : Exception(pesan)

/**
 * Mengubah nada audio video tanpa mengubah tempo.
 * Video disalin apa adanya (tanpa encode ulang). Audio: decode -> Signalsmith -> AAC 192 kbps.
 */
class Processor(private val ctx: Context) {
    @Volatile var batal = false

    private class Sampel(val data: ByteArray, val ptsUs: Long, val flags: Int)

    fun proses(uri: Uri, semitone: Float, keluar: File, kemajuan: (Float, String) -> Unit) {
        val probe = MediaExtractor()
        probe.setDataSource(ctx, uri, null)
        var vIdx = -1; var aIdx = -1
        var vFmt: MediaFormat? = null; var aFmt: MediaFormat? = null
        for (i in 0 until probe.trackCount) {
            val f = probe.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (vIdx < 0 && mime.startsWith("video/")) { vIdx = i; vFmt = f }
            if (aIdx < 0 && mime.startsWith("audio/")) { aIdx = i; aFmt = f }
        }
        probe.release()
        if (vIdx < 0 || vFmt == null) throw ProsesGagal("File ini tidak berisi video yang bisa dibaca.")
        if (aIdx < 0 || aFmt == null) throw ProsesGagal("Video ini tidak punya suara.")
        val durUs = maxOf(
            if (vFmt.containsKey(MediaFormat.KEY_DURATION)) vFmt.getLong(MediaFormat.KEY_DURATION) else 0L,
            if (aFmt.containsKey(MediaFormat.KEY_DURATION)) aFmt.getLong(MediaFormat.KEY_DURATION) else 0L
        ).coerceAtLeast(1L)

        kemajuan(0f, "Mengubah nada…")
        val (audioFmtKeluar, audioSampel) = prosesAudio(uri, aIdx, aFmt, semitone) { pts ->
            kemajuan((pts.toFloat() / durUs).coerceIn(0f, 1f) * 0.7f, "Mengubah nada…")
        }
        if (batal) throw ProsesGagal("Dibatalkan.")

        kemajuan(0.7f, "Menggabungkan audio dan video…")
        gabung(uri, vIdx, vFmt, audioFmtKeluar, audioSampel, keluar) { pts ->
            kemajuan(0.7f + (pts.toFloat() / durUs).coerceIn(0f, 1f) * 0.3f, "Menggabungkan audio dan video…")
        }
        kemajuan(1f, "Selesai")
    }

    private fun prosesAudio(
        uri: Uri, aIdx: Int, aFmt: MediaFormat, semitone: Float, kemajuan: (Long) -> Unit
    ): Pair<MediaFormat, List<Sampel>> {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        ex.selectTrack(aIdx)
        val dec = MediaCodec.createDecoderByType(aFmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(aFmt, null, null, 0)
        dec.start()

        var sr = aFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = aFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var pcmFloat = false
        var pitch: Pitch? = null
        var enc: MediaCodec? = null
        var encFmt: MediaFormat? = null
        val hasil = ArrayList<Sampel>()
        val info = MediaCodec.BufferInfo()

        // antrean PCM (interleaved float) yang menunggu masuk encoder
        var antre = FloatArray(1 shl 16); var antreLen = 0; var antrePos = 0
        fun tambah(x: FloatArray) {
            if (x.isEmpty()) return
            if (antrePos > 0 && antrePos == antreLen) { antrePos = 0; antreLen = 0 }
            if (antreLen + x.size > antre.size) {
                val sisa = antreLen - antrePos
                val baru = FloatArray(maxOf(antre.size, (sisa + x.size) * 2))
                System.arraycopy(antre, antrePos, baru, 0, sisa)
                antre = baru; antreLen = sisa; antrePos = 0
            }
            System.arraycopy(x, 0, antre, antreLen, x.size); antreLen += x.size
        }

        var basePts = -1L
        var frameMasuk = 0L
        var exSelesai = false; var decSelesai = false; var encEosDikirim = false; var encSelesai = false
        val bataswaktu = 10_000L

        fun siapkan(sampleRate: Int, channels: Int) {
            if (pitch != null) return
            pitch = Pitch(channels, sampleRate, semitone)
            val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels)
            f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            f.setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
            val e = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            e.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            e.start()
            enc = e
        }

        try {
            while (!encSelesai) {
                if (batal) throw ProsesGagal("Dibatalkan.")
                // 1. isi decoder
                if (!exSelesai) {
                    val i = dec.dequeueInputBuffer(bataswaktu)
                    if (i >= 0) {
                        val buf = dec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); exSelesai = true
                        } else {
                            dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance()
                        }
                    }
                }
                // 2. ambil PCM dari decoder -> ubah nada
                if (!decSelesai) {
                    val o = dec.dequeueOutputBuffer(info, bataswaktu)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = dec.outputFormat
                        sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    } else if (o >= 0) {
                        siapkan(sr, ch)
                        if (info.size > 0) {
                            if (basePts < 0) basePts = info.presentationTimeUs
                            val bb = dec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                            bb.position(info.offset); bb.limit(info.offset + info.size)
                            val pcm: FloatArray
                            if (pcmFloat) {
                                val fb = bb.asFloatBuffer(); pcm = FloatArray(fb.remaining()); fb.get(pcm)
                            } else {
                                val sb = bb.asShortBuffer(); pcm = FloatArray(sb.remaining())
                                for (k in pcm.indices) pcm[k] = sb.get(k) / 32768f
                            }
                            tambah(pitch!!.process(pcm, pcm.size / ch))
                            kemajuan(info.presentationTimeUs)
                        }
                        dec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            siapkan(sr, ch)
                            tambah(pitch!!.finish())
                            decSelesai = true
                        }
                    }
                }
                // 3. isi encoder
                val e = enc
                if (e != null && !encEosDikirim && (antreLen > antrePos || decSelesai)) {
                    val i = e.dequeueInputBuffer(if (decSelesai) bataswaktu else 0)
                    if (i >= 0) {
                        val buf = e.getInputBuffer(i)!!.order(ByteOrder.nativeOrder())
                        buf.clear()
                        val maxSampel = (buf.capacity() / 2 / ch) * ch
                        val ada = antreLen - antrePos
                        if (ada == 0 && decSelesai) {
                            e.queueInputBuffer(i, 0, 0, ptsDari(basePts, frameMasuk, sr), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            encEosDikirim = true
                        } else {
                            val n = minOf(ada, maxSampel)
                            val sb = buf.asShortBuffer()
                            for (k in 0 until n) {
                                val v = antre[antrePos + k]
                                sb.put((if (v > 1f) 1f else if (v < -1f) -1f else v).times(32767f).toInt().toShort())
                            }
                            val pts = ptsDari(basePts, frameMasuk, sr)
                            e.queueInputBuffer(i, 0, n * 2, pts, 0)
                            antrePos += n; frameMasuk += n / ch
                        }
                    }
                }
                // 4. ambil AAC dari encoder
                if (e != null) {
                    val o = e.dequeueOutputBuffer(info, if (encEosDikirim) bataswaktu else 0)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        encFmt = e.outputFormat
                    } else if (o >= 0) {
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                            val bb = e.getOutputBuffer(o)!!
                            bb.position(info.offset); bb.limit(info.offset + info.size)
                            val d = ByteArray(info.size); bb.get(d)
                            hasil.add(Sampel(d, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
                        }
                        e.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) encSelesai = true
                    }
                }
            }
        } finally {
            try { dec.stop() } catch (_: Exception) {}
            dec.release()
            enc?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
            pitch?.close()
            ex.release()
        }
        return Pair(encFmt ?: throw ProsesGagal("Gagal membuat audio baru."), hasil)
    }

    private fun ptsDari(base: Long, frame: Long, sr: Int) = maxOf(base, 0L) + frame * 1_000_000L / sr

    private fun gabung(
        uri: Uri, vIdx: Int, vFmt: MediaFormat, aFmt: MediaFormat, audio: List<Sampel>,
        keluar: File, kemajuan: (Long) -> Unit
    ) {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        ex.selectTrack(vIdx)
        val mux = MediaMuxer(keluar.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val rot = if (vFmt.containsKey("rotation-degrees")) vFmt.getInteger("rotation-degrees") else 0
        if (rot != 0) mux.setOrientationHint(rot)
        val vT: Int
        try {
            vT = mux.addTrack(vFmt)
        } catch (e: Exception) {
            mux.release(); ex.release()
            throw ProsesGagal("Format video ini belum didukung (${vFmt.getString(MediaFormat.KEY_MIME)}).")
        }
        val aT = mux.addTrack(aFmt)
        mux.start()
        val maks = if (vFmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) vFmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
        var buf = ByteBuffer.allocateDirect(maxOf(maks, 4 shl 20))
        val info = MediaCodec.BufferInfo()
        val aBuf = ByteBuffer.allocateDirect(64 * 1024)
        var ai = 0
        fun tulisAudioSampai(pts: Long) {
            while (ai < audio.size && audio[ai].ptsUs <= pts) {
                val s = audio[ai++]
                aBuf.clear(); aBuf.put(s.data); aBuf.flip()
                info.set(0, s.data.size, s.ptsUs, s.flags)
                mux.writeSampleData(aT, aBuf, info)
            }
        }
        var n = 0
        try {
            while (true) {
                if (batal) throw ProsesGagal("Dibatalkan.")
                val ukuran = try { ex.readSampleData(buf, 0) } catch (e: IllegalArgumentException) {
                    buf = ByteBuffer.allocateDirect(buf.capacity() * 4); continue
                }
                if (ukuran < 0) break
                val pts = ex.sampleTime
                tulisAudioSampai(pts)
                var flags = 0
                if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                info.set(0, ukuran, pts, flags)
                mux.writeSampleData(vT, buf, info)
                ex.advance()
                if (++n % 30 == 0) kemajuan(pts)
            }
            tulisAudioSampai(Long.MAX_VALUE)
            mux.stop()
        } finally {
            mux.release(); ex.release()
        }
    }
}
