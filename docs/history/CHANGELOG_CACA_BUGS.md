> **Arquivo histórico:** as alterações abaixo pertencem à operação de correção anterior à versão 7.0.0. Para o estado atual e próximas etapas, consulte [`UPGRADE_ROADMAP.md`](../roadmap/UPGRADE_ROADMAP.md).

# Operação Caça-Bugs — alterações aplicadas

Versão-base recebida: Prismind 4.2.0

## Alterações implementadas

### Segurança
- Desativado o backup Android do aplicativo e adicionadas regras explícitas de exclusão de dados locais.
- Criado `ApiKeyVault`, que cifra as chaves OpenRouter, Groq e Cerebras com AES-GCM e uma chave mantida pelo Android Keystore.
- Incluída migração automática das chaves legadas em texto simples para o armazenamento cifrado; as entradas antigas são removidas após a migração.
- O extrator web agora bloqueia destinos locais, privados e reservados, fixa a resolução DNS validada no cliente HTTP, desativa proxy e redirecionamentos e aceita somente HTTPS na porta 443 sem credenciais embutidas.
- A leitura do HTML da pesquisa e da extração passou a ter limite de bytes durante a leitura.

### Comunicação com IA
- Criado `Streaming.kt` para executar SSE com `OkHttp.enqueue` e `suspendCancellableCoroutine`.
- O cancelamento da coroutine agora cancela a chamada HTTP real.
- Adicionados limites de conexão, leitura e duração total.
- Streams encerrados sem `[DONE]` são tratados como incompletos.
- Atualizações de texto são encaminhadas à thread principal.
- O fallback não repete solicitações após início de resposta parcial.
- Erros de autenticação, validação, créditos e modelos não são tratados como falhas transitórias elegíveis para fallback.
- Cancelamento é propagado sem ser convertido em erro comum.
- A opção de privacidade impede fallback para provedores alternativos, pois a configuração `data_collection=deny` é específica da OpenRouter.

### Interface e arquivos
- Adicionado controle para interromper a geração.
- Texto parcial recebido é preservado no histórico quando a geração é cancelada.
- Upload de anexos verifica tamanho declarado e limita a leitura efetiva a 4 MiB, evitando carregar arquivos arbitrariamente grandes antes da rejeição.
- O comando `/forget` agora exige correspondência exata ou espaço após o comando, evitando capturar prefixos como `/forgetalgo`.
- O texto da configuração de privacidade explica seu escopo real.

### Memória local
- Memórias limitadas a 100 entradas de até 2.000 caracteres.
- Arquivamento limitado a 20 conversas, 80 mensagens por conversa, 4.000 caracteres por mensagem e aproximadamente 2,5 MB de JSON.
- Busca no histórico passou a considerar mensagens do usuário e do assistente.

## Validação pendente

- Não foi possível executar `assembleDebug`, testes Android ou lint neste ambiente: não há Gradle/Gradle Wrapper nem Android SDK configurado.
- A compilação e os testes em dispositivo devem ser executados antes de distribuir o APK.
- O histórico da conversa atual ainda não foi migrado para Room; o arquivamento existente continua ocorrendo no fluxo original de nova conversa.
- A chave AES do Android Keystore pode ser invalidada em cenários de limpeza de dados ou restauração de dispositivo; nesse caso, a credencial deverá ser cadastrada novamente.


## Etapa 3 — Prismind 7.3.0
- Adicionada identificação do modelo reportado pelo SSE e do provedor upstream somente quando informado explicitamente.
- Adicionada persistência de detalhes de provedor/modelo/esforço solicitado junto às mensagens.
- Corrigida condição de corrida que permitia callback SSE enfileirado após cancelamento.
- Adicionado painel explicativo do modo Pensamento, sem expor cadeia interna privada.
- Testes de regressão para metadados SSE ausentes, preservados e com campos não textuais.


## Prismind 8.1.0 — otimização de latência
- Failover rápido: zero retries da mesma rota e uma tentativa de modelo por provedor.
- O caminho de envio não bloqueia mais aguardando descoberta remota de modelos (`/models`).
- Usa modelo previamente bem-sucedido em cache ou modelo padrão do provedor; a descoberta permanece fora do caminho crítico.
- Timeouts mais curtos para detectar indisponibilidade e seguir para a próxima rota.
- Provedor com falha transitória é temporariamente rebaixado por 20 s (ou pelo Retry-After), sem esperar três falhas consecutivas.
