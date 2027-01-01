# Prismind 8.0 — Roadmap de Evolução

> **Documento de época:** descreve o estado na versão 8.3.1. Para a versão atual, consulte o [`README.md`](../../README.md) e as [`RELEASE_NOTES.md`](../RELEASE_NOTES.md).


## Estado atual
- Versão atual: **8.3.1 (`versionCode 29`)**. Pendências em [`AUDITORIA_RELEASE.md`](../audit/AUDITORIA_RELEASE.md).
- Stack: Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01), AGP 8.9.1, `minSdk 26`, `targetSdk 36`, `compileSdk 36`, JDK 17.
- Banco local: SQLite v4 (`ConversationStore`) com migração não destrutiva `v1 → v2 → v3 → v4`.
- Segurança: `ApiKeyVault` (AES-GCM / Android Keystore) + `BackupManager` (SHA-256 e criptografia opcional AES-GCM/PBKDF2).

## Concluído — Fase 0 (Fundação, Build e Testes)
- Versão incrementada para `8.0.0` (`versionCode 24`) e strings internas sincronizadas.
- R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) ativado no `release` com `app/proguard-rules.pro`.
- `AgentLogicTest.kt` expandido para cobrir `ProviderCompat.buildChatRequest`, `isModelSwitchEligible`, `isFallbackEligible`, `retryAfterMs`, `sanitizeFtsQuery` e `BackupManager`.
- Documentação alinhada (`README.md`, `RELEASE_NOTES.md`, `UPGRADE_ROADMAP.md`).
- *Nota sobre Gradle Wrapper:* `gradle-wrapper.jar` não foi incluído sem acesso à internet/SDK no ambiente de geração; a CI continua compilando via `gradle/actions/setup-gradle@v4` (Gradle 8.9).

## Concluído — Fase 1 (Dados, Desempenho e Backup)
- Migração SQLite `v3 → v4` sem perda de dados (`title_custom` em `conversations`, `category` em `memories`, tabela virtual `messages_fts` com triggers e rebuild).
- `listConversations()` passa a ordenar por `pinned DESC, updated_at DESC`.
- Novos métodos `setPinned()`, `renameConversation()` e `listMemoriesWithCategory()`.
- `saveConversation()` otimizado com cache em memória e preservação de títulos customizados.
- `searchMessages()` usa FTS5 com fallback automático para `LIKE ... ESCAPE '!'`.
- `BackupManager.kt` extraído com envelope v2, checksum SHA-256, compatibilidade v1 e criptografia opcional por senha.

## Próximas fases planejadas
## Concluído — Fase 2 (Modularização de Estado e UI)
- Criados `ui/ChatUiState.kt` e `ui/ChatViewModel.kt` com `StateFlow` (cancelando `generationJob` em `onCleared()`).
- Removida a variável global `sharedText` de `MainActivity.kt` (intents `ACTION_SEND` e `ACTION_PROCESS_TEXT` passam pelo `ChatViewModel`).
- `Ui.kt` dividido em `ui/theme/OpenrtTheme.kt`, `ui/components/BrandAndBadges.kt`, `ui/drawer/ConversationDrawer.kt` (com toggle de fixar conversa), `ui/settings/SettingsSheet.kt` e `ui/chat/ChatScreen.kt`.
## Concluído — Fase 3 (Provedores Customizados, Diagnóstico e Memórias)
- Criado `CustomProviderStore.kt` (endpoints OpenAI-compatíveis e Ollama/LM Studio) com validação `isValidCustomBaseUrl()` (HTTPS ou HTTP local/LAN) e chaves cifradas no `ApiKeyVault` (`getCustomKey`/`putCustomKey`/`removeCustomKey`).
- `Extras.kt` agora expõe `remainingCooldownMs()`, `recordLatency()`, `lastLatencyMs()`, `recordError()`, `lastErrorReason()` e `healthFor()`.
- Criado `ui/settings/MemoriesSheet.kt` (filtro por categoria, barra de orçamento de 2.400 caracteres, adicionar/remover) + `deleteMemory()` e `updateMemory()` em `ConversationStore.kt`.
- Painéis de diagnóstico, provedores customizados e acesso a memórias integrados em `ui/settings/SettingsSheet.kt` e `Ui.kt`.
- Testes unitários adicionados para validação de URL e serialização de provedores customizados.
## Concluído — Fase 4 (Anexos Tipados e Layout Adaptativo)
- `attachmentForTarget()` substituído por `resolveAttachmentForTarget()` retornando `AttachmentResolution` (`None`, `Supported`, `DroppedUnsupported`).
- Avisos de anexo descartado (ex.: imagem enviada para Groq/Cerebras) agora aparecem ao vivo via `onToolLog` e ficam registrados em `logs`.
- `ConversationDrawerContent` suporta `PermanentDrawerSheet` e `Ui.kt` alterna automaticamente entre `PermanentNavigationDrawer` (`>= 840dp`) e `ModalNavigationDrawer` em celulares via `BoxWithConstraints`.
- Testes unitários adicionados para `resolveAttachmentForTarget()`.
