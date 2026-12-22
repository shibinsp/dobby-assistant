# Third-party components

The Apache 2.0 licence in this repository covers Dobby's own code. These parts keep their own terms.

## Included in this repository
| Files | Source | Licence |
|---|---|---|
| `assets/wake/{encoder,decoder,joiner}.onnx`, `tokens.txt` | [sherpa-onnx keyword model, GigaSpeech 3.3M](https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models) | Apache 2.0, as stated in the model's README |
| `assets/wake/silero.onnx` | [Silero VAD](https://github.com/snakers4/silero-vad) | MIT |
| `assets/test0.pcm`, `assets/test1.pcm` | Tamil test phrases made with the Geode voice by Sulabh Katiyar, trained on AI4Bharat Rasa | CC BY 4.0, see `licenses/TAMIL_VOICE.md` |

## Downloaded by `prepare.sh` and `install.sh`
These are not in the repository. Check each one's current terms before you distribute an app that contains it.

- Android platform and build tools, R8, LiteRT-LM (Google)
- sherpa-onnx (Apache 2.0). **Its Android library includes eSpeak NG, which is GPL 3.0. Get advice on GPL obligations before distributing a built APK.**
- Eclipse compiler (EPL 2.0), Gson, Kotlin and coroutines (Apache 2.0)
- Whisper, Qwen3 0.6B and Gemma speech and language models
- Piper voices (Lessac and Ryan), whose training data may carry limits on commercial use
- Geode Tamil voice and Vocos

## Online services
Open-Meteo, Wikipedia, BBC News RSS and Frankfurter are used only after the user turns on internet access. Each has its own terms. Open-Meteo's free service is for non-commercial use.

## Names
Dobby Assistant is an independent project. It is not affiliated with or endorsed by J.K. Rowling, Warner Bros., Meta, Manus or any app it can open. Names belong to their owners.
