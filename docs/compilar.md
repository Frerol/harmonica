# Compilar

O build tem duas etapas: o núcleo em Rust, que gera uma biblioteca e os bindings Kotlin, e depois o app Android, que usa os dois. Os passos abaixo foram feitos no Linux.

## O que é preciso

| Ferramenta | Versão usada | Observação |
| --- | --- | --- |
| Rust | a de `rust-toolchain.toml` | o `rustup` instala sozinho |
| cargo-ndk | atual | `cargo install cargo-ndk --locked` |
| JDK | 17 | |
| Android SDK | plataforma 37.2 | |
| Android NDK | 28.2.13676358 | a CI do Sonora usa a 27.2.12479018 |
| CMake | 4.4.5, do Android SDK | compila o codec Opus e já inclui o Ninja |
| libclang | a da distribuição | usada pelo bindgen |

O NDK 30 é incompatível: ele recusa um alvo que o bindgen usa, segundo a CI do Sonora.

## Preparar

Os exemplos supõem o SDK em `~/Android/Sdk`.

```sh
git clone https://github.com/Frerol/harmonica
cd harmonica

rustup target add aarch64-linux-android
cargo install cargo-ndk --locked

~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager \
  "platforms;android-37.2" "ndk;28.2.13676358" "cmake;4.4.5"

echo "sdk.dir=$HOME/Android/Sdk" > android/local.properties
```

Rode o `rustup target add` dentro do repositório, para que o alvo entre no toolchain fixado pelo projeto.

## 1. Compilar o núcleo

Na raiz do repositório:

```sh
export ANDROID_NDK_HOME=~/Android/Sdk/ndk/28.2.13676358
export PATH=~/Android/Sdk/cmake/4.4.5/bin:$PATH
scripts/mobile android target/mobile-android
```

O destino precisa ser `target/mobile-android`, que é onde o Gradle procura. A primeira compilação demora alguns minutos. Só é preciso repetir esta etapa quando algo em `crates/` mudar.

## 2. Compilar e instalar o app

```sh
cd android
export JAVA_HOME=/caminho/do/jdk-17
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O `adb install -r` atualiza o app e mantém os logins. APKs de depuração feitos em computadores diferentes têm assinaturas diferentes, então trocar entre eles exige desinstalar, o que apaga os dados.

## Erros comuns

| Mensagem | Causa |
| --- | --- |
| ``is `cmake` not installed?`` | O CMake do SDK não está no `PATH` |
| `set ANDROID_NDK_HOME to the NDK folder` | Falta exportar `ANDROID_NDK_HOME` |
| `can't find crate for core` | O alvo Android não foi instalado no toolchain do projeto |
| `Unresolved reference 'sonora'` | O núcleo não foi compilado, ou foi para outra pasta |
| `requires … to compile against version 37.1 or later` | Falta a plataforma 37.2 do SDK |

## Verificações

O app ainda não tem testes automatizados. Os do núcleo rodam na raiz, no Linux, e precisam dos cabeçalhos do ALSA:

```sh
cargo test --workspace
```
