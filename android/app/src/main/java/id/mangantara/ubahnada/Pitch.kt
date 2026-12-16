package id.mangantara.ubahnada

/** Pembungkus JNI untuk Signalsmith Stretch (lihat cpp/pitch_core.h). */
class Pitch(channels: Int, sampleRate: Int, semitones: Float) : AutoCloseable {
    private var h: Long = nativeCreate(channels, sampleRate, semitones)
    fun process(interleaved: FloatArray, frames: Int): FloatArray = nativeProcess(h, interleaved, frames)
    fun finish(): FloatArray = nativeFinish(h)
    override fun close() { if (h != 0L) { nativeDestroy(h); h = 0L } }

    companion object {
        init { System.loadLibrary("pitch") }
        @JvmStatic external fun nativeCreate(channels: Int, sampleRate: Int, semitones: Float): Long
        @JvmStatic external fun nativeProcess(h: Long, input: FloatArray, frames: Int): FloatArray
        @JvmStatic external fun nativeFinish(h: Long): FloatArray
        @JvmStatic external fun nativeDestroy(h: Long)
    }
}
