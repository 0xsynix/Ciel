package app.ciel.haze.ai

import app.ciel.haze.BuildConfig

/**
 * What each Ciel Intelligence model is and where it comes from: the GitHub
 * release tagged aimodels, each file pinned by size and SHA-256 and downloaded
 * only when asked for. Details: docs/AI_MODEL_CATALOG.md.
 */
internal object ModelCatalog {
    private val baseUrl = BuildConfig.CIEL_MODEL_BASE_URL.trimEnd('/')

    val models = listOf(
        AiModels.Model(
            id = AiModels.Id.TEXT_EMBEDDING,
            title = "Text understanding",
            purpose = "Compares your playlist description with each search, so the closest matches rank higher.",
            license = "Apache-2.0",
            source = "sentence-transformers/all-MiniLM-L6-v2 (ONNX export, int8)",
            version = 1,
            files = listOf(
                AiModels.ModelFile("minilm-l6-v2-int8.onnx", "$baseUrl/minilm-l6-v2-int8.onnx", 22_972_370, "afdb6f1a0e45b715d0bb9b11772f032c399babd23bfc31fed1c170afc848bdb1"),
                AiModels.ModelFile("minilm-vocab.txt", "$baseUrl/minilm-vocab.txt", 231_508, "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3"),
            ),
        ),
        AiModels.Model(
            id = AiModels.Id.ARTWORK_UPSCALER,
            title = "Artwork sharpening",
            purpose = "Upscales and cleans up low-resolution cover art. The original is always kept.",
            license = "BSD-3-Clause",
            source = "Real-ESRGAN realesr-general-x4v3 (ONNX export)",
            version = 1,
            // The .onnx names its weights file, so the .data keeps its original name.
            files = listOf(
                AiModels.ModelFile("real_esrgan_general_x4v3.onnx", "$baseUrl/real_esrgan_general_x4v3.onnx", 165_681, "604aa55f73e84ffc2e423289c5e3973478476a67c8bf0b6ac85d8ed1958dd35e"),
                AiModels.ModelFile("real_esrgan_general_x4v3.data", "$baseUrl/real_esrgan_general_x4v3.data", 4_836_096, "512d0ec9940c2e9d85d27f2952f12a0b77b7841dc22df4ce9f3ea458bc98f37f"),
            ),
        ),
    )
}
