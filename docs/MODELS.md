# Ваги моделей

## Qwen (емоції) — у GitHub Releases цього репозиторію

Два файли, разом ~731 МіБ. У дерево репозиторію не входять.

| Файл | Розмір, байт | SHA256 |
|---|---:|---|
| `qwen3-tts-uk-0.6b-Q4_K_M.gguf` | 361028768 | `cf8d197d4b12102db0742140e23bab4756be08df52981cf0b3135bed83685ba7` |
| `mmproj-qwen3-tts-uk-0.6b-mixed2-q4.gguf` | 406080736 | `8754a4ede15c839df60ee0db8c28ee28fe82f7e416900336fd81148981a59fe6` |

Прямі посилання (Release v0.5):

- https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/qwen3-tts-uk-0.6b-Q4_K_M.gguf
- https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/mmproj-qwen3-tts-uk-0.6b-mixed2-q4.gguf

Починаючи з APK v0.5, застосунок качає обидва файли сам однією кнопкою
«Скачати модель Qwen з GitHub (~731 МБ)» на вкладці «Моделі», з перевіркою
точного розміру; ручний імпорт теж лишився.

Це GGUF-конвертація `aloudreader/qwen3-tts-0.6b-uk-styles`
(Hugging Face, Apache-2.0; автор забороняє видавання себе за іншу
людину та клонування голосу без дозволу): talker у Q4_K_M, mmproj —
mixed2-q4 (квантизовані code predictor і вокодер, енкодер референсу
лишено в оригінальних типах, інакше кодування голосу ламається).

## Holos (швидкий) — качається застосунком із Hugging Face

П'ять файлів ~323 МБ із `patriotyk/HolosTTS` (папка `onnx-int8`),
або ручний імпорт на вкладці «Моделі».
