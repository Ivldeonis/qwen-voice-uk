# Бінарні файли для збірки

Конектор GitHub, яким публікується цей репозиторій, вміє тільки текстові
файли, тому нативні бібліотеки й асети лежать окремим архівом
`native-assets.zip` у Releases. Розпакуйте його в корінь репозиторію —
шляхи всередині вже правильні.

| Файл | Розмір, байт | SHA256 |
|---|---:|---|
| `app/libs/onnxruntime-android-classes.jar` | 149233 | `06ae139810f5e552f64820d9a0d404620a47e30619f37051adb1017420224540` |
| `app/src/main/assets/holos/stress.bin.gz` | 3686914 | `0ef381facea1445f5993c1a88b6ddb0d004ba8e635981e830c1a2d6aff17f0a8` |
| `app/src/main/assets/presets/empee.wav` | 438854 | `543838fe09b701eb5cabc0c7e88081adf3ca878987e6a8340a66afe1e3af8ee3` |
| `app/src/main/assets/presets/linka.wav` | 540040 | `ab39e0fadc8baf3525fb61d694c44305fbba06324793e4aaa54f917ab1b32a58` |
| `app/src/main/assets/presets/misa.wav` | 449738 | `5f6b22f5cfa9345875eb1ad8ee7604ee56c5dfc13ebe450afd1d308cb5e9ad20` |
| `app/src/main/assets/presets/rent.wav` | 465560 | `132e853d916d839cccabfcf3ea33539bad1c149b20e8783f594af6fce50f254a` |
| `app/src/main/assets/presets/roger.wav` | 450476 | `ea877fd7fc159c2bea0ae55613b8d529f9988115c50b67e2eafc3faaf28de872` |
| `app/src/main/assets/presets/ru-female.wav` | 331278 | `77b58fda9a16431efa759d40be0f5bcce07d8e5604777d5f8129e497847b17a4` |
| `app/src/main/assets/presets/uk-female.wav` | 194478 | `9e6c0315138fd6bbb213f1da587de600257a901dba5b2ee393475fbcd952b1d5` |
| `app/src/main/assets/presets/uk-male.wav` | 297678 | `d37e4165b835f30062354f01c949a6e0db4f80f71563edb8a3dce382d4a78e50` |
| `app/src/main/jniLibs/arm64-v8a/libllama_tts.so` | 11197936 | `46c6dfc623a998b46b1f8dc8a755168588c488f0d03149cb75ef3e2841884831` |
| `app/src/main/jniLibs/arm64-v8a/libonnxruntime.so` | 34208680 | `46e0c16cd515c62a1dd6c5994448b5413705478354bc20a756a5a82634c3ca03` |
| `app/src/main/jniLibs/arm64-v8a/libonnxruntime4j_jni.so` | 122576 | `c80ab74a6ff66f04943e509a7824742ea2dfe8c6aa1d9dfdaf86c31f8cebdcfc` |

Готовий APK і ваги Qwen — теж у Releases, див. `docs/MODELS.md`.
