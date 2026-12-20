package app.jarvis.brain

/**
 * Audited download sources for the six offline specialists.
 *
 * SHA-256 is checked before a file is made visible to LocalBrain. URLs are
 * HTTPS Hugging Face resolve endpoints; a changed upstream file is rejected.
 */
object OfflineModelCatalog {
    data class Asset(
        val relativePath: String,
        val downloadUrl: String,
        val sha256: String,
        val expectedBytes: Long? = null
    )

    data class SpecialistAssets(
        val model: Asset,
        val projector: Asset? = null
    )

    private val assets = mapOf(
        "jarvis" to SpecialistAssets(
            model = Asset(
                "Qwen3-0.6B-Q4_K_M.gguf",
                "https://huggingface.co/QuantFactory/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B.Q4_K_M.gguf",
                "7af3fdf842f87b24672f8a7f1dd50404043f0bfb71093ff91c31d2b49df4631d"
            )
        ),
        "ultron" to SpecialistAssets(
            model = Asset(
                "ultron/Qwen3-1.7B-Q4_K_M.gguf",
                "https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
                "d2387ca2dbfee2ffabce7120d3770dadca0b293052bc2f0e138fdc940d9bc7b5"
            )
        ),
        "friday" to SpecialistAssets(
            model = Asset(
                "friday/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf",
                "https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/qwen2.5-coder-1.5b-instruct-q4_k_m.gguf",
                "cc324af070c2ecbfd324a30884d2f951a7ff756aba85cb811a6ec436933bb046",
                1_117_320_768L
            )
        ),
        "ava" to SpecialistAssets(
            model = Asset(
                "ava/SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
                "https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF/resolve/main/smollm2-1.7b-instruct-q4_k_m.gguf",
                "decd2598bc2c8ed08c19adc3c8fdd461ee19ed5708679d1c54ef54a5a30d4f33"
            )
        ),
        "edith" to SpecialistAssets(
            model = Asset(
                "edith/gemma-3-1b-it-Q4_K_M.gguf",
                "https://huggingface.co/ggml-org/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf",
                "8ccc5cd1f1b3602548715ae25a66ed73fd5dc68a210412eea643eb20eb75a135",
                806_058_240L
            )
        ),
        "vision" to SpecialistAssets(
            model = Asset(
                "vision/SmolVLM-500M-Instruct-Q8_0.gguf",
                "https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF/resolve/main/SmolVLM-500M-Instruct-Q8_0.gguf",
                "9d4612de6a42214499e301494a3ecc2be0abdd9de44e663bda63f1152fad1bf4",
                436_806_912L
            ),
            projector = Asset(
                "vision/mmproj-SmolVLM-500M-Instruct-Q8_0.gguf",
                "https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF/resolve/main/mmproj-SmolVLM-500M-Instruct-Q8_0.gguf",
                "d1eb8b6b23979205fdf63703ed10f788131a3f812c7b1f72e0119d5d81295150"
            )
        )
    )

    fun forProfile(profileId: String): SpecialistAssets =
        assets[profileId.trim().lowercase(java.util.Locale.ROOT)]
            ?: throw IllegalArgumentException("Unknown VELOCITY AI profile: $profileId")

    fun all(): Map<String, SpecialistAssets> = assets.toMap()
}
