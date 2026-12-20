package app.jarvis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.res.AssetManager
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** The compact classifier trained by bridge/wake/train.py. */
class WakeNet(raw: FloatArray) {
    private val w1 = raw.copyOfRange(0, INPUT * HIDDEN)
    private val b1 = raw.copyOfRange(INPUT * HIDDEN, INPUT * HIDDEN + HIDDEN)
    private val w2Start = INPUT * HIDDEN + HIDDEN
    private val w2 = raw.copyOfRange(w2Start, w2Start + HIDDEN * HIDDEN)
    private val b2 = raw.copyOfRange(w2Start + HIDDEN * HIDDEN, w2Start + HIDDEN * HIDDEN + HIDDEN)
    private val outStart = w2Start + HIDDEN * HIDDEN + HIDDEN
    private val w3 = raw.copyOfRange(outStart, outStart + HIDDEN)
    private val b3 = raw[outStart + HIDDEN]

    init { require(raw.size == outStart + HIDDEN + 1) { "wake model has ${raw.size} weights" } }

    private fun layer(x: FloatArray, w: FloatArray, b: FloatArray): FloatArray {
        val out = b.copyOf()
        for (i in x.indices) {
            val v = x[i]
            if (v == 0f) continue
            val row = i * HIDDEN
            for (j in 0 until HIDDEN) out[j] += v * w[row + j]
        }
        for (j in 0 until HIDDEN) if (out[j] < 0f) out[j] = 0f
        return out
    }

    fun score(x: FloatArray): Float {
        val h = layer(layer(x, w1, b1), w2, b2)
        var z = b3
        for (j in 0 until HIDDEN) z += h[j] * w3[j]
        return (1.0 / (1.0 + Math.exp(-z.toDouble().coerceIn(-30.0, 30.0)))).toFloat()
    }

    companion object {
        const val WINDOW = 16
        const val FEATURES = 96
        const val INPUT = WINDOW * FEATURES
        const val HIDDEN = 64
        const val MODEL_BYTES = (INPUT * HIDDEN + HIDDEN + HIDDEN * HIDDEN + HIDDEN + HIDDEN + 1) * 4
    }
}

/**
 * One local feature extractor shared by independently trained wake-name classifiers.
 * Only model files actually present in assets are enabled; no model is copied or relabelled.
 */
class WakeWord(
    melModelFile: ByteArray,
    embedModelFile: ByteArray,
    modelFiles: Map<String, ByteArray>
) {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }
    private val melModel = env.createSession(melModelFile, options)
    private val embedModel = env.createSession(embedModelFile, options)
    private val nets = modelFiles.mapValues { (_, bytes) ->
        require(bytes.size == WakeNet.MODEL_BYTES) { "Invalid wake model size: ${bytes.size}" }
        WakeNet(FloatArray(bytes.size / 4).also {
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it)
        })
    }
    private val melInput = melModel.inputNames.first()
    private val embedInput = embedModel.inputNames.first()
    private val samples = FloatArray(CHUNK + OVERLAP)
    private val mels = ArrayDeque<FloatArray>()
    private val features = ArrayDeque<FloatArray>()
    private val strong = mutableMapOf<String, Int>()

    /** Backwards-compatible constructor for the existing Jarvis model and tests. */
    constructor(melModelFile: ByteArray, embedModelFile: ByteArray, netFile: ByteArray) :
        this(melModelFile, embedModelFile, mapOf("jarvis" to netFile))

    val availableNames: Set<String> get() = nets.keys

    fun reset() {
        samples.fill(0f)
        mels.clear()
        features.clear()
        strong.clear()
    }

    /** Returns the profile ID whose independently trained detector fired, or null. */
    fun heardProfile(chunk: ShortArray): String? {
        if (nets.isEmpty()) return null
        System.arraycopy(samples, CHUNK, samples, 0, OVERLAP)
        for (i in 0 until CHUNK) samples[OVERLAP + i] = chunk[i].toFloat()
        spectrogram()
        if (mels.size < MEL_WINDOW) return null
        while (mels.size > MEL_WINDOW) mels.removeFirst()
        features.addLast(embedding())
        if (features.size < WakeNet.WINDOW) return null
        while (features.size > WakeNet.WINDOW) features.removeFirst()
        val x = FloatArray(WakeNet.INPUT)
        features.forEachIndexed { i, f -> System.arraycopy(f, 0, x, i * WakeNet.FEATURES, WakeNet.FEATURES) }

        // Require a unique winner. If two names score over threshold together, fail closed.
        val fired = nets.mapNotNull { (name, net) ->
            val count = if (net.score(x) >= THRESHOLD) (strong[name] ?: 0) + 1 else 0
            strong[name] = count
            name.takeIf { count >= CONSECUTIVE }
        }
        if (fired.size != 1) {
            if (fired.isNotEmpty()) reset()
            return null
        }
        val result = fired.single()
        reset()
        return result
    }

    /** Existing call sites can continue treating wake detection as a Boolean. */
    fun heard(chunk: ShortArray): Boolean = heardProfile(chunk) != null

    private fun spectrogram() {
        OnnxTensor.createTensor(env, FloatBuffer.wrap(samples), longArrayOf(1, samples.size.toLong())).use { input ->
            melModel.run(mapOf(melInput to input)).use { out ->
                val t = out[0] as OnnxTensor
                val flat = FloatArray(t.floatBuffer.remaining()).also { t.floatBuffer.get(it) }
                var i = 0
                while (i + MEL_BINS <= flat.size) {
                    mels.addLast(FloatArray(MEL_BINS) { j -> flat[i + j] / 10f + 2f })
                    i += MEL_BINS
                }
            }
        }
    }

    private fun embedding(): FloatArray {
        val flat = FloatArray(MEL_WINDOW * MEL_BINS)
        mels.forEachIndexed { i, m -> System.arraycopy(m, 0, flat, i * MEL_BINS, MEL_BINS) }
        val shape = longArrayOf(1, MEL_WINDOW.toLong(), MEL_BINS.toLong(), 1)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), shape).use { input ->
            embedModel.run(mapOf(embedInput to input)).use { out ->
                val t = out[0] as OnnxTensor
                return FloatArray(WakeNet.FEATURES).also { t.floatBuffer.get(it) }
            }
        }
    }

    companion object {
        private val PROFILE_IDS = listOf("jarvis", "ultron", "friday", "edith", "ava", "vision")

        fun from(assets: AssetManager): WakeWord {
            fun file(name: String) = assets.open("wake/$name").use { it.readBytes() }
            val models = PROFILE_IDS.mapNotNull { id ->
                runCatching { id to file("$id.bin") }.getOrNull()
            }.toMap()
            return WakeWord(file("melspectrogram.onnx"), file("embedding_model.onnx"), models)
        }

        const val CHUNK = 1_280
        private const val OVERLAP = 480
        private const val MEL_BINS = 32
        private const val MEL_WINDOW = 76
        private const val THRESHOLD = 0.9f
        private const val CONSECUTIVE = 3
    }
}
