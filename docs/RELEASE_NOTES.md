# Prismind 8.9.0
- Sem contornos; estrelinhas em azul bebê; prisma ao lado do nome.

# Prismind 8.8.0
- Novo ícone oficial (cristal azul).

# Prismind 8.7.0
- Paleta carvão, areia, azul elétrico e azul bebê.
- Novo layout: barra inferior, caixa de texto em pílula e menu lateral limpo.

# Prismind 8.6.0: novo visual
- Paleta marrom, creme e azul bebê (claro e escuro).
- Fonte Lora (SIL OFL) em títulos e respostas.
- Interface mais limpa, sem divisórias, com texto um pouco maior.

# Prismind 8.4.0: assistente mais seguro
- Argumentos das ferramentas validados, com erro controlado.
- Bloqueio de chaves e cartões; consentimento antes de enviar dados sensíveis à web.
- Fontes citadas e aviso quando falta evidência.
- Respostas no idioma do dispositivo.

# Prismind 8.3.1: preparação para publicação
- Android 16 (targetSdk 36) e pacote AAB.
- Correção de possível travamento ao salvar chaves e de possível duplicação de mensagens.
- Versão exibida corrigida; melhorias de acessibilidade e nos campos de chave.

# Prismind 8.3.0 — console do app
- Nova opção "Console" no menu: erros, travamentos, rede, rotas, ferramentas e avisos, com filtros, copiar, compartilhar e limpar.
- Aba "Sistema" com o logcat do próprio app.
- Registro persistente e local; chaves de API são mascaradas.

# Prismind 8.2.0 — desempenho adaptativo e streaming resiliente
- Tempo limite de primeiro token separado do tempo de geração: provedores sem início de resposta são substituídos mais cedo, enquanto respostas que já começaram podem continuar sem o antigo limite total de 45 s.
- Janela de primeiro token adaptada ao modo de raciocínio (rápido/padrão/pensamento), evitando penalizar modelos configurados para raciocinar mais.
- Conexões HTTP compartilhadas e persistentes; timeout de conexão menor, limite de inatividade de leitura, teto de segurança de 4 minutos por chamada e catálogo com timeout próprio.
- Alternativas de failover ordenadas pelo histórico de latência do primeiro token (média móvel), sem reordenar a rota primária saudável escolhida pelo usuário.
- Avisos de troca de rota reduzidos a um status discreto e temporário; detalhe técnico continua no trace de diagnóstico.
- Ícone vetorial leve usado no status de troca de provedor; nenhum pacote de imagens raster foi adicionado.
- Failover continua sequencial, evitando chamadas duplicadas que consumiriam quota/custo e poderiam duplicar chamadas de ferramentas.

# Prismind 8.0.1 — correções internas
- Provedores personalizados agora aparecem no seletor de modelos e podem atender conversas de texto; remoção do provedor selecionado restaura uma seleção válida.
- Anexos incompatíveis com endpoints personalizados são encaminhados apenas a provedores com suporte, com OpenRouter como alternativa quando configurado.
- Restauração de backup limitada a 32 MiB, com leitura em fluxo, tratamento explícito de arquivos inacessíveis e mensagens de erro específicas.
- Catálogo OpenRouter trata respostas vazias ou JSON inválido sem acesso forçado a valores nulos.
- Streaming entrega o snapshot final antes de concluir a operação, evitando perder o último trecho da resposta.
- Compatibilidade de rede para provedores HTTP de rede local (Ollama/LM Studio), mantendo a validação de URL restrita a hosts privados/locais.
- Teste de regressão adicionado para o limite e a leitura integral de backups.

# Prismind 8.0.0 (Fases 0 e 1)
- **Build Release:** ativados R8 (`isMinifyEnabled = true`), `isShrinkResources = true` e `app/proguard-rules.pro`.
- **SQLite v4:** migração não destrutiva adicionando `title_custom` (preserva títulos renomeados), `category` em `memories`, ordenação por `pinned DESC, updated_at DESC`, `setPinned()`/`renameConversation()`, cache em memória em `saveConversation()` e busca **FTS5** com fallback `LIKE`.
- **Backup v2 (`BackupManager`):** checksum SHA-256, validação de contagem, compatibilidade com backups v1 e criptografia opcional AES-GCM/PBKDF2 (sem chaves de API).
- **Testes:** `AgentLogicTest.kt` ampliado para cobrir `ProviderCompat`, `isFallbackEligible`, `retryAfterMs`, `sanitizeFtsQuery` e `BackupManager`.
- **Documentação:** `README.md`, `UPGRADE_ROADMAP.md` e `RELEASE_NOTES.md` alinhados à base `8.0.0`.

# Prismind 7.6.0
- Corrigida a rolagem que voltava sozinha durante a resposta.
- "Tentar de novo" após erro; regenerar /search e /extract refaz a busca.
- Ajustes: provedor exibido corretamente e listas de modelos atualizadas.
- Removidas as ações rápidas e o menu de fixar/renomear; backup movido para Ajustes.

# Prismind 7.5.0
- Fixar e renomear conversas.
- Ações rápidas: resumir, traduzir, corrigir, explicar e responder.
- Prismind no menu de seleção de texto de outros apps.

# Prismind 7.4.0
- Modelos atualizados (Gemini 3.x; automático ignora modelos Gemini pagos).
- Compartilhar texto de outros apps para o Prismind.
- Backup e restauração de conversas e memórias (sem chaves de API).


## Prismind 8.1.0 — resposta rápida
- Failover em modo rápido: sem repetição automática da mesma solicitação em falhas transitórias; avança diretamente para a próxima rota elegível.
- Uma tentativa por provedor na mesma mensagem, evitando cascatas de tentativas de modelos equivalentes.
- Removida a consulta síncrona a `/models` do caminho crítico da conversa; usa o último modelo bem-sucedido ou um padrão conhecido.
- Reduzidos os timeouts de conexão/leitura/duração das chamadas auxiliares e do fluxo de chat.
- O OpenRouter mantém `allow_fallbacks` para sua própria seleção interna de upstream.
- Provedor que falhar por timeout/5xx entra em cooldown curto de 20 s (ou respeita Retry-After), evitando insistência na próxima mensagem.
