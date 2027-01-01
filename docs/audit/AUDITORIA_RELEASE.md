# Auditoria de release: Prismind 8.3.1 (versionCode 29), 29/12/2026

> **Documento de época:** auditoria da versão 8.3.1 (29/12/2026). Para a versão atual, consulte o [`README.md`](../../README.md) e as [`RELEASE_NOTES.md`](../RELEASE_NOTES.md).


## Resumo
**Ainda não pronto para a loja.** Correções aplicadas, mas nada foi compilado nem testado (o ambiente não tinha Android SDK, Gradle nem rede para build), e há bloqueadores que dependem do dono.

## Suposições
- Loja: Google Play, além do APK no GitHub. Android, minSdk 26, Kotlin/Compose.
- Público adulto, pt-BR. Sem prazo informado. Sem servidor próprio; o usuário usa as próprias chaves.

## Bloqueadores
| # | Item | Estado |
|---|---|---|
| B1 | targetSdk 35; o Play exige 36 desde 31/08/2026 ([fonte](https://support.google.com/googleplay/android-developer/answer/11926878)) | Corrigido (SDK 36, AGP 8.9.1, Gradle 8.11.1); falta compilar |
| B2 | CI não gerava AAB | Corrigido; falta rodar |
| B3 | Sem denúncia de conteúdo de IA dentro do app ([política](https://support.google.com/googleplay/android-developer/answer/13985936)) | **Aberto**: falta um endpoint para receber as denúncias |
| B4 | Política de privacidade publicada, link no app e formulário Segurança de dados | **Aberto**: rascunho em `PRIVACY.md` |
| B5 | Chave de assinatura (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`) e Play App Signing | **Aberto**, se ainda não configurado |
| B6 | Build, testes, lint e uso em aparelho | **Não executados** |

## Corrigido (identificado por revisão de código)
- Possível crash ao salvar Ajustes se o Android Keystore falhar.
- Gravações simultâneas no SQLite podiam duplicar mensagens (não reproduzido).
- Versões divergentes (menu "v8.0", User-Agent, X-Title, prompt padrão). Prompts já salvos não são alterados.
- Log perdia trechos com CRLF ao recarregar.
- Campos de chave de API agora usam teclado de senha.
- Acessibilidade: seletor de modelo com papel e rótulo; chips de modo rolam com fonte grande.

## Riscos abertos
| Prio. | Risco | Recomendação |
|---|---|---|
| Alta | Se o provedor local (Ollama/LM Studio) falha, a conversa e as memórias vão para o OpenRouter, se houver chave | Não usar nuvem como reserva de provedor local (precisa de aprovação) |
| Alta | `web_extract` não pede confirmação: uma página maliciosa pode induzir o envio de memórias em uma URL | Confirmar URLs que não vieram do usuário nem da pesquisa (precisa de aprovação) |
| Média | O menu lateral tem "Fixar", embora a 7.6.0 tenha removido fixar/renomear | Decidir: manter ou remover |
| Média | Backup salvo sem senha; a criptografia existe no código, mas não na tela (restaurar backup cifrado falha) | Adicionar campo de senha |
| Média | A geração pertence à tela: recriar a Activity (fonte, idioma) interrompe a resposta | Mover para o ViewModel |
| Média | Banco e Keystore lidos na thread principal na abertura (risco de ANR) | Carregar em segundo plano |
| Média | Tema claro: azul no branco 3,3:1 e borda #CCCCCC 1,6:1 (WCAG pede 4,5:1 e 3:1) | Ajustar só com sua aprovação da paleta |
| Baixa | Botões visuais de 28 a 34 dp | Ampliar para 48 dp |
| Baixa | Com uma só chave, modelo padrão descontinuado trava o modo automático | Consultar `/models` após um 404 |
| Baixa | Sem Gradle Wrapper; CI com `contents: write` também em PR; `Ui.kt` grande; ViewModel pouco usado; HTTP liberado na configuração de rede (validado no app para LAN) | Tratar após o lançamento |

## Arquivos alterados
`build.gradle.kts`, `app/build.gradle.kts`, `.github/workflows/build.yml`, `AppLog.kt`, `ConversationStore.kt`, `OpenWebTools.kt`, `ProviderFallback.kt`, `Ui.kt`, `BrandAndBadges.kt`, `SettingsSheet.kt`, `ConversationDrawer.kt`, `ReleaseRegressionTest.kt` (novo), `README.md`, `RELEASE_NOTES.md`, `UPGRADE_ROADMAP.md`, `PRIVACY.md` (novo), este arquivo.

## Testes
2 testes novos (delimitador de conteúdo externo; entradas inválidas na calculadora), somados aos existentes. **Nenhum foi executado.**

## Checklist
- [x] targetSdk 36, versão 8.3.1 (29), AAB no workflow
- [ ] CI verde: testes, lint, debug, APK e AAB release
- [ ] APK release (R8) testado em Android 8 e 16: chat, streaming, parar, anexos, voz, backup, console
- [ ] Atualização sobre a 8.3.0 preserva conversas, memórias e chaves
- [ ] Gesto de voltar e tela grande no Android 16
- [ ] Denúncia de conteúdo de IA
- [ ] Privacidade publicada, link no app, Segurança de dados
- [ ] Classificação etária, ícone 512, imagem 1024×500, capturas
- [ ] Conta pessoal nova no Play: cumprir o teste fechado exigido antes da produção
