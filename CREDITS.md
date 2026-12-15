# Credits and licenses

Accessible Studio is free and built on other people's work. This file names every AI model the app
can use and every component it ships, with the developer, the license and the page each one comes
from. The full license texts are in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).

The same list is inside the app, at Settings > About > Credits and licenses. The app builds that
screen from the model list it can actually download, so a model cannot ship without a credit line.

## What the app ships, and what it downloads

The APK contains no AI model weights. Each model below is downloaded by the app, on the phone, from
the page named for it, and only when the user asks for it.

The one exception is the large model, Mel-Band RoFormer Duality Kara2 Student. Its two ONNX files
are hosted in this repository's own release,
[model-kara2-fp32norms](https://github.com/pv920840-cell/Accessible-studio/releases/tag/model-kara2-fp32norms),
because they are an ONNX re-export made for this app from musetric's PyTorch weights. That
re-export is a change to the original files, and Apache License 2.0 section 4(b) asks for the
change to be stated: see [Change notice](#change-notice-for-the-re-exported-model).

## AI models

Every row except the first two comes from the 2022 UVR collection at
https://github.com/TRvlvr/model_repo/releases/tag/all_public_uvr_models; the first two name their
own source below the table. "None stated" means the publisher states no license for that file, and
[Where the developer names come from](#where-the-developer-names-come-from) says how each name was
established.

| Model, as the app names it | File | Developer | License |
|---|---|---|---|
| AI model, the large one (Mel-Band RoFormer Duality Kara2 Student) | duality_kara2_student_core_t1100_fp32norms.onnx and .onnx.data | musetric, distilled from Aname's Mel-Band Roformer Duality | Apache 2.0 |
| Karaoke model (UVR-MDX-NET KARA 2) | kara2.onnx | musetric, an ONNX copy of UVR's KARA 2 model | MIT |
| Vocals model, large (UVR-MDX-NET Voc FT) | UVR-MDX-NET-Voc_FT.onnx | Anjok07 and aufr33 | none stated |
| Vocals model, small (UVR MDX-Net 9482) | UVR_MDXNET_9482.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model (UVR-MDX-NET Inst Main) | UVR-MDX-NET-Inst_Main.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model, high quality 4 | UVR-MDX-NET-Inst_HQ_4.onnx | Anjok07 and aufr33 | none stated |
| Kuielab A vocals | kuielab_a_vocals.onnx | KUIELab and Woosung Choi | none stated |
| Kuielab B vocals | kuielab_b_vocals.onnx | KUIELab and Woosung Choi | none stated |
| UVR MDX-Net 1 vocals | UVR_MDXNET_1_9703.onnx | Anjok07 and aufr33 | none stated |
| UVR MDX-Net 2 vocals | UVR_MDXNET_2_9682.onnx | Anjok07 and aufr33 | none stated |
| UVR MDX-Net 3 vocals | UVR_MDXNET_3_9662.onnx | Anjok07 and aufr33 | none stated |
| UVR MDX-Net karaoke | UVR_MDXNET_KARA.onnx | Anjok07 and aufr33 | none stated |
| Kim vocal 1 | Kim_Vocal_1.onnx | Kimberley Jensen | none stated |
| Kim vocal 2 | Kim_Vocal_2.onnx | Kimberley Jensen | none stated |
| UVR MDX-Net main vocals | UVR_MDXNET_Main.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model, high quality 5 | UVR-MDX-NET-Inst_HQ_5.onnx | Anjok07 and aufr33 | none stated |
| Kim instrumental | Kim_Inst.onnx | Kimberley Jensen | none stated |
| Instrumental model 1 | UVR-MDX-NET-Inst_1.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model 2 | UVR-MDX-NET-Inst_2.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model 3 | UVR-MDX-NET-Inst_3.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model, high quality 1 | UVR-MDX-NET-Inst_HQ_1.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model, high quality 2 | UVR-MDX-NET-Inst_HQ_2.onnx | Anjok07 and aufr33 | none stated |
| Instrumental model, high quality 3 | UVR-MDX-NET-Inst_HQ_3.onnx | Anjok07 and aufr33 | none stated |
| Reverb model | Reverb_HQ_By_FoxJoy.onnx | FoxJoy | none stated |

The two sources outside that collection:

- The large model, from musetric:
  https://huggingface.co/musetric/mel-band-roformer-duality-kara2-student (Apache 2.0).
- The karaoke model, musetric's ONNX copy:
  https://huggingface.co/musetric/uvr-mdxnet-kara2-onnx (MIT).

### About the models that state no license

Twenty-two of the twenty-three MDX models come from the 2022 collection at
[TRvlvr/model_repo](https://github.com/TRvlvr/model_repo). That repository has no license file, and
Ultimate Vocal Remover's own notices say the same thing the collection does: the UVR code is MIT,
the models belong to their authors, and each model's license is shown where it is published. For
these files, no license is stated anywhere upstream.

What this app does about it: it does not bundle them and does not re-host them. The app downloads
each file from that publisher's own page, and the Credits screen says "the publisher states no
license" instead of guessing one. If you hold rights in one of these models and want its listing
changed or the model removed from the picker, open an issue in this repository and it will be done.

## Where the developer names come from

Every name in the table is one the source records. None is inferred from a file name.

- Kimberley Jensen, for Kim Vocal 1, Kim Vocal 2 and Kim Inst. UVR's README lists them by name:
  "Kimberley Jensen: Kim Vocal 1 and 2, Kim Inst and MelBand Roformer Kim."
  (https://github.com/Anjok07/ultimatevocalremovergui#credits)
- FoxJoy, for the reverb model. The same list: "FoxJoy: de-echo, de-reverb and denoise models."
- KUIELab and Woosung Choi, for kuielab_a and kuielab_b. UVR credits them with the original
  MDX-Net code, and its model catalog records kuielab/mdx-net-submission as the source of those
  files.
- Anjok07 and aufr33, UVR's core developers, for the sixteen UVR-MDX-NET files. UVR5's README says
  "UVR's core developers trained all of the models provided in this package"
  (https://github.com/Anjok07/ultimatevocalremovergui/blob/v5.6/README.md); UVR6 names Anjok07 as
  its core developer and credits aufr33 as the co-developer who "trained many of the models UVR is
  known for".

What is not recorded, and so is not claimed: which of those two trained which file. The ONNX files
carry no author field (their producer is "pytorch 1.9"), the model repository has no license file
and an empty release note, and UVR's catalog has no per-file author for its own family. So those
sixteen rows name the pair UVR names, rather than putting one name on a file nobody documented.

## Change notice for the re-exported model

The Mel-Band RoFormer Duality Kara2 Student is published by musetric under Apache License 2.0 as
PyTorch weights (`model.safetensors`). The files this app downloads,
`duality_kara2_student_core_t1100_fp32norms.onnx` and its `.onnx.data` shard, are not those files:

- the model was exported from PyTorch to ONNX so it can run on a phone through ONNX Runtime;
- the normalisation tensors were re-exported in fp32, which is where `fp32norms` in the name comes
  from;
- the graph was named and split as ONNX Runtime expects for external weights.

No weights were retrained or fine-tuned. The change is a format conversion only. The original
weights, the license and musetric's own notes are at
https://huggingface.co/musetric/mel-band-roformer-duality-kara2-student. The model is itself
distilled from Aname's Mel-Band Roformer Duality
(https://huggingface.co/Aname-Tommy/Mel-Band-Roformer_Duality, Apache 2.0), which uses the
Mel-Band RoFormer architecture by Phil Wang (lucidrains, MIT).

## Components

| Component | Developer | License | Source |
|---|---|---|---|
| ONNX Runtime for Android | Microsoft | MIT | https://github.com/microsoft/onnxruntime |
| Ultimate Vocal Remover's MDX-Net engine | Anjok07 and the UVR contributors | MIT | https://github.com/Anjok07/ultimatevocalremovergui |
| Jetpack Compose, AndroidX and Material 3 | Google and the Android Open Source Project | Apache 2.0 | https://developer.android.com/jetpack/androidx |
| Kotlin and kotlinx.coroutines | JetBrains | Apache 2.0 | https://github.com/JetBrains/kotlin |

The two-stem MDX engine in `app/src/main/java/com/example/audio/MdxOnnxSeparator.kt` follows
Ultimate Vocal Remover's own code for the spectrogram, the chunk loop and the per-model settings.
It is a port, not a copy of the whole program, and UVR's MIT license and copyright line are
reproduced in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).

## Special thanks

- Anjok07, aufr33 and TRvlvr, and the model makers of the Ultimate Vocal Remover community: Kim,
  FoxJoy, KUIELab and Woosung Choi.
- musetric, for the Mel-Band RoFormer student model and the ONNX karaoke export.
- Aname, for the Mel-Band Roformer Duality model the student is distilled from.
- Phil Wang, known as lucidrains, and the ByteDance researchers, for the Mel-Band RoFormer
  architecture.
- Roman Solovyev, known as ZFTurbo, for the training and reference code these networks are built
  on.
- Microsoft, for ONNX Runtime.
- Everyone who reported a bug or asked for a tool through the community group.

## License of this app

The app's own code is not covered by the licenses above; they cover the models and components named
in this file.
