# Contribuir

O projeto está no começo e muda rápido. Antes de um trabalho grande, abra uma issue para combinar a direção.

## Relatar um problema

Abra uma [issue](https://github.com/Frerol/harmonica/issues) com:

- o que você fez, o que esperava e o que aconteceu;
- o aparelho e a versão do Android;
- o serviço envolvido e, no caso do Subsonic, qual servidor e versão;
- o trecho relevante dos [registros](docs/uso.md#ler-os-registros).

**Remova endereços, usuários, senhas e tokens antes de publicar.** Não leve problemas do Harmonica aos canais do Sonora, a menos que eles também aconteçam nos apps do Sonora.

## Propor uma mudança

1. [Compile](docs/compilar.md) o projeto e leia a [arquitetura](docs/arquitetura.md).
2. Trabalhe em `android/` e `docs/`. Mudanças em `crates/` dificultam [acompanhar o Sonora](docs/upstream.md) e, em geral, devem ir para lá.
3. Teste no aparelho e conte no pull request o que testou.
4. Atualize a documentação que a mudança afetar.

## Convenções

- Código, comentários e commits em inglês, como no núcleo. Interface e documentação em português.
- Commits no formato `tipo(escopo): descrição`, por exemplo `fix(android): keep the queue after a restart`.
- Um comentário explica o porquê ou o que não é óbvio, não o que a linha já diz.
- Telas não chamam o núcleo diretamente. Tudo passa por `Core.kt`.
- Botões só com ícone precisam de uma descrição para leitores de tela.

Ao contribuir, você concorda em distribuir sua contribuição sob a GPL-3.0 ou posterior.
