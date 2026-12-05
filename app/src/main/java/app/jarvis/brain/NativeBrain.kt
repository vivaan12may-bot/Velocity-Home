package app.jarvis.brain

class NativeBrain {

    companion object {
        init {
            System.loadLibrary("jarvis_native")
        }
    }

    private external fun nativeStatus(): String

    private external fun nativeLoadModel(
        modelPath: String,
        contextSize: Int,
        threads: Int
    ): String

    private external fun nativeGenerate(
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float
    ): String

    private external fun nativeUnloadModel(): String

    fun status(): String = nativeStatus()

    fun loadModel(
        modelPath: String,
        contextSize: Int = 2048,
        threads: Int = 2
    ): String = nativeLoadModel(
        modelPath,
        contextSize,
        threads
    )

    fun generate(
        prompt: String,
        maxTokens: Int = 256,
        temperature: Float = 0.7f,
        topP: Float = 0.9f
    ): String = nativeGenerate(
        prompt,
        maxTokens,
        temperature,
        topP
    )

    fun unload(): String = nativeUnloadModel()
}
