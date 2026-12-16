# Ciel Intelligence models

Android downloads these optional files through Settings → Ciel Intelligence or when an enabled feature needs them. The downloader checks each model's size and SHA-256.

| Model | Used for | Licence | Source | Status |
|---|---|---|---|---|
| Text understanding | Ranking Studio results by closeness to the prompt | Apache-2.0 | sentence-transformers/all-MiniLM-L6-v2, ONNX int8 (~23 MB) | Available |
| Artwork sharpening | Upscaling low-resolution covers | BSD-3-Clause | Real-ESRGAN realesr-general-x4v3, ONNX (~5 MB) | Model available. Cover rendering integration is pending. |

## Pinned files

The [aimodels release](https://github.com/diimhaze/Ciel/releases/tag/aimodels) contains the files below, the Automix beat and vocal models, the Karaoke stem-separation model, and their license notices.

| Model | File | Bytes | SHA-256 |
|---|---|---|---|
| Text understanding | `Xenova/all-MiniLM-L6-v2@751bff37182d3f1213fa05d7196b954e230abad9` `onnx/model_quantized.onnx` (opset 11) | 22972370 | `afdb6f1a0e45b715d0bb9b11772f032c399babd23bfc31fed1c170afc848bdb1` |
| Text understanding | same revision, `vocab.txt` | 231508 | `07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3` |
| Artwork sharpening | Qualcomm AI Hub v0.69.0 `real_esrgan_general_x4v3-onnx-float.zip` → `real_esrgan_general_x4v3.onnx` (opset 21) | 165681 | `604aa55f73e84ffc2e423289c5e3973478476a67c8bf0b6ac85d8ed1958dd35e` |
| Artwork sharpening | same zip, `real_esrgan_general_x4v3.data` (external weights, load beside the .onnx) | 4836096 | `512d0ec9940c2e9d85d27f2952f12a0b77b7841dc22df4ce9f3ea458bc98f37f` |

MiniLM uses: Add, Cast, Concat, Constant, DequantizeLinear, Div, DynamicQuantizeLinear, Erf, Gather, MatMul, MatMulInteger, Mul, Pow, ReduceMean, Reshape, Shape, Slice, Softmax, Sqrt, Sub, Transpose, Unsqueeze (opset 11), plus whatever fusions `opconfig.py` adds.

Real-ESRGAN uses: Add, Conv, DepthToSpace, PRelu, Resize (opset 21). Input is fixed at 1×3×128×128 RGB in 0–1, output 1×3×512×512, so covers are processed in 128 px tiles. Source zip SHA-256 `b9201fd659b77335fcd746bde63d30a989c86a6f479744127a7678df806682c5` (from `qaihub-public-assets` S3, linked by `qualcomm/Real-ESRGAN-General-x4v3@1258967e`). The zip carries no licence file; the Hugging Face repo points to the upstream BSD-3-Clause licence.

## Before a model can be offered

1. Download the ONNX file and record its size and SHA-256.
2. Host it at a stable URL Ciel controls (the same host as the Automix models).
3. Check the model's operators against `shared/native/onnxruntime/required_operators.config` and rebuild the reduced Android runtime if necessary.
4. Add the file to `ModelCatalog` and a licence entry to THIRD_PARTY.md.
