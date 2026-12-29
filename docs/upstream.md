# Acompanhar o Sonora

O Harmonica parte do [sonora-core](https://github.com/sonorahq/sonora-core) e guarda todo o histórico dele. Os serviços mudam com frequência, e as correções costumam aparecer lá primeiro.

## Trazer as atualizações

Uma vez, em um clone novo:

```sh
git remote add upstream https://github.com/sonorahq/sonora-core
```

A cada atualização, a partir da branch `harmonica`:

```sh
git fetch upstream
git log --oneline harmonica..upstream/main
git merge upstream/main
```

Depois do merge, [compile](compilar.md) o núcleo e o app de novo, nessa ordem. Se a API do núcleo mudou, o Kotlin deixa de compilar e os erros mostram onde ajustar, quase sempre em `Core.kt`.

Antes de enviar, teste no aparelho o login, a busca e uma faixa de cada serviço.

## Conflitos

O único arquivo do Sonora que o Harmonica altera é o `README.md`. Se ele entrar em conflito, fique com a versão daqui:

```sh
git checkout --ours README.md
git add README.md
```

Para continuar assim, mantenha as mudanças em `android/` e `docs/`. Uma correção que sirva também ao Sonora deve ser proposta ao projeto original.

## O que observar em cada atualização

- `rust-toolchain.toml`: um Rust novo exige instalar o alvo Android outra vez.
- `crates/mobile/src/android.rs`: o nome da função `attach` precisa bater com o `NativeHost.kt`.
- `.github/actions/ndk/action.yml`: mostra o NDK com que o Sonora compila.
- Os workflows em `.github/workflows` são os do Sonora e só rodam sozinhos na branch `main` ou em pull requests.
