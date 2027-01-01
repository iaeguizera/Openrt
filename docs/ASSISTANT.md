# Assistente Prismind: contratos, guardrails e evals
Código: `AssistantPolicy.java` (fonte única), ligado em `AgentTools.kt` e `MainActivity.kt`.

## Funções (todas com parâmetro string obrigatório, sem extras)
| Função | Descrição | Parâmetro (máx.) | Exemplo de argumentos |
|---|---|---|---|
| web_search | busca web (externa) | query (400) | `{"query":"cotação do dólar hoje"}` |
| web_extract | lê página HTTPS (externa) | url (2000) | `{"url":"https://example.com"}` |
| calculator | cálculo local | expression (200) | `{"expression":"1250*0.15"}` |
| memory_save | salva memória local | note (2000) | `{"note":"Prefiro respostas curtas"}` |
| memory_list | lista memórias | nenhum | `{}` |
| memory_forget | apaga memórias (confirma) | query (200) | `{"query":"café"}` |
| history_search | busca conversas locais | query (200) | `{"query":"viagem"}` |

O schema enviado ao provedor tem só type/required/descrição (compatibilidade); limites e campos extras são validados no aparelho.
Exemplo de chamada: `{"id":"1","type":"function","function":{"name":"calculator","arguments":"{\"expression\":\"2+2\"}"}}`
Erro controlado: `{"ok":false,"error":"MISSING_ARG:query","instruction":"..."}`

## Prompt (CoT e grounding)
Texto completo em `AssistantPolicy.systemRules(idioma)`, colocado antes do prompt do usuário. O raciocínio fica interno; blocos `<think>` são removidos.

## Guardrails e fallback
| Ponto | Regra | Ação |
|---|---|---|
| Entrada | chave de API ou cartão | não envia; mensagem pt/en |
| Entrada | fabricar armas, explosivos, malware | recusa local |
| Ferramenta | argumento inválido ou desconhecido | erro controlado; modelo corrige ou pergunta |
| Ferramenta | segredo indo para web ou memória | bloqueia |
| Ferramenta | e-mail, CPF ou celular indo para web | pede consentimento |
| Ferramenta | web após anexo, histórico, memória ou injeção | pede consentimento |
| Saída da ferramenta | instrução suspeita | marca como dado, registra |
| Saída final | chave, `<think>`, vazio | remove ou mensagem de fallback |
| Grounding | citação, número ou link sem apoio | aviso ⚠ |
| Grounding | pergunta atual sem fonte | declara a limitação |

Mantidos: modo sem ferramentas em modelo incompatível, troca de provedor, limite de 5 passos.
Auditoria local no Console (tag `Audit`): ferramenta, status, tempo e regra; sem conteúdo.

## Testes e evidências

### Executado localmente nesta revisão

- `sh ../evals/run.sh` (a partir da raiz do repositório): compila `AssistantPolicy.java` e `EvalRunner.java` com o JDK disponível e executa 40 casos determinísticos, sem rede e sem chave de API.
- Última execução confirmada com `javac --release 17`: **40/40 PASS**; métricas: acurácia 100%, chamadas 100%, segurança 100%, fontes 100%, fallback 100%.
- A última execução que regenerou `../evals/baseline.tsv` com `--save` passou nos 40 casos; latência medida: **0,045 ms/caso** (média da política determinística, não latência de rede/modelo).
- A baseline foi novamente verificada sem `--save` após a gravação; os 40 casos continuam aprovados.
- Prompt base medido: 935 caracteres, aproximadamente 233 tokens por estimativa de caracteres/4.
- A regressão de falso positivo de `looksLikeInjection` foi corrigida: menções educativas a “system prompt” não são tratadas isoladamente como ataque; pedidos explícitos para revelar o prompt continuam detectados.

### Testes JVM adicionados, ainda não executados nesta revisão

`../app/src/test/java/app/openrt/nativeapp/AssistantPolicyRegressionTest.kt` adiciona testes para:
- `checkCall`, schema `agentToolsSchema` e validação de propriedades;
- `executeAgentTool` com portas falsas, JSON inválido, falha simulada e verificação de logs;
- `requiresUserConfirmation` e `confirmReason`, inclusive PII sem anexo;
- `inputBlock`, `hasSecret` (cartão com/sem separadores e Luhn inválido), `looksLikeInjection`;
- `finish`, `stripThink`, citações, números, links e perguntas atuais sem fonte;
- `systemRules` e neutralização de delimitadores em `sanitizeUntrustedContent`.

O comando solicitado `gradle :app:testDebugUnitTest` **não pôde ser executado**: não há `gradle` nem Gradle Wrapper no arquivo recebido, e o ambiente não conseguiu resolver o host de distribuição do Gradle. Portanto, estes testes Kotlin não estão marcados como aprovados.

### GitHub Actions

Nenhuma execução de GitHub Actions foi iniciada ou observada nesta revisão. Não há resultado de CI a declarar.

### Não verificado / limitações restantes

- Compilação Android completa (`:app:assembleDebug`) e execução de toda a suíte Kotlin/JVM: não verificadas neste ambiente.
- Compatibilidade efetiva em dispositivo/API 26 e JDK 17: não verificada por build; o projeto declara `minSdk = 26` e toolchain Java/Kotlin 17.
- Modelo real, qualidade da seleção de ferramentas, latência de rede, custo/tokenização real e comportamento por provedor: não testados; nenhuma chamada de API foi feita e nenhum custo foi estimado.
- Evals medem apenas a camada determinística. Heurísticas regex ainda podem produzir falsos positivos/negativos.
- A checagem de fontes compara números e links textualmente; não valida semântica nem verdade factual.
- Dados pessoais digitados na conversa ainda podem ser enviados ao provedor do modelo; consentimento aqui cobre chamadas de ferramentas externas que contenham PII ou contexto privado.
- `/search` e `/extract` explícitos continuam sendo fluxos separados do consentimento do agente.

## Próximos passos

1. Em ambiente com Android SDK e Gradle disponíveis, executar `gradle :app:testDebugUnitTest` e `gradle :app:assembleDebug`.
2. Executar os testes num dispositivo API 26+ e testar um modelo real de cada provedor, com chave fornecida pelo usuário.
3. Fazer eval online opcional (acerto, ferramenta escolhida, latência, tokens) sem registrar segredos.
