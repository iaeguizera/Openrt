<div align="center">

<img src="docs/images/prismind-logo.png" alt="Logotipo do Prismind" width="150">

# Prismind

### Seu assistente de IA nativo para Android.

[![Build](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/actions/workflows/build.yml/badge.svg)](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/actions/workflows/build.yml)
[![Última release](https://img.shields.io/github/v/release/SEU_USUARIO/SEU_REPOSITORIO?display_name=tag&label=release)](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/SEU_USUARIO/SEU_REPOSITORIO/total?label=downloads)](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/releases)
[![Licença](https://img.shields.io/badge/licen%C3%A7a-n%C3%A3o%20informada-lightgrey)](#licen%C3%A7a)

**Kotlin · Jetpack Compose · Android · SQLite · Function Calling**

[Baixar APK](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/releases/latest) ·
[Ver versões](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/releases) ·
[Reportar problema](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/issues)

</div>

---

## Índice

- [Sobre o projeto](#sobre-o-projeto)
- [Estado do projeto](#estado-do-projeto)
- [Destaques](#destaques)
- [Recursos em detalhes](#recursos-em-detalhes)
- [Arquitetura](#arquitetura)
- [Provedores e modelos](#provedores-e-modelos)
- [Privacidade e segurança](#privacidade-e-segurança)
- [Requisitos](#requisitos)
- [Instalação](#instalação)
- [Compilação](#compilação)
- [Automação e atualização em tempo real](#automação-e-atualização-em-tempo-real)
- [Testes e qualidade](#testes-e-qualidade)
- [Estrutura do projeto](#estrutura-do-projeto)
- [Limitações conhecidas e transparência](#limitações-conhecidas-e-transparência)
- [Histórico de versões](#histórico-de-versões)
- [Como contribuir](#como-contribuir)
- [Privacidade](#privacidade)
- [Licença](#licença)

## Sobre o projeto

**Prismind** é um aplicativo de assistente de inteligência artificial desenvolvido para Android. A interface é implementada nativamente com **Kotlin e Jetpack Compose**, sem depender de WebView para renderizar a aplicação.

O aplicativo reúne conversa com modelos de IA, ferramentas acionáveis pelo agente, pesquisa e extração de conteúdo da web, memória local, histórico pesquisável, provedores configuráveis e recursos de voz. A comunicação com os serviços de IA é feita usando as chaves configuradas pelo próprio usuário.

O projeto prioriza:

- **Experiência nativa:** interface Android construída com Jetpack Compose.
- **Flexibilidade:** suporte a diferentes provedores e endpoints compatíveis.
- **Automação:** o agente pode selecionar e executar ferramentas disponíveis dentro de limites definidos.
- **Continuidade:** conversas e memórias persistem localmente.
- **Transparência:** informações de provedor, modelo, rotas e diagnósticos podem ser consultadas no aplicativo.
- **Controle:** o usuário administra suas chaves, memórias, conversas e provedores.

> Prismind é um cliente de IA. A disponibilidade, qualidade, velocidade, limites e eventuais custos das respostas dependem do provedor, do modelo, da conexão e das condições da conta utilizada.

## Estado do projeto

| Informação | Estado encontrado no código |
|---|---|
| Nome | Prismind |
| Versão declarada | **8.9.0** |
| `versionCode` | `35` |
| Plataforma | Android |
| Linguagem principal | Kotlin |
| Interface | Jetpack Compose / Material 3 |
| Persistência | SQLite local |
| `minSdk` | 26 (Android 8.0) |
| `targetSdk` | 36 |
| `compileSdk` | 36 |
| Java/Kotlin target | 17 |
| Aplicativo | `app.openrt.nativeapp` |

A versão acima é a declarada em `app/build.gradle.kts`. Os indicadores de build, release e downloads no topo são consultados pelo GitHub e podem mudar conforme novas execuções e publicações.

## Destaques

### Interface Android nativa

A aplicação usa componentes Compose e recursos Android. O projeto não utiliza uma página HTML dentro de WebView como interface principal.

### Agente com ferramentas

O agente pode executar ferramentas suportadas pelo aplicativo, respeitando validações de argumentos, limites de execução e políticas de segurança. O ciclo autônomo está limitado a até cinco passos.

### Vários provedores

Além dos provedores integrados, há suporte a endpoints personalizados compatíveis com a API de chat da OpenAI, incluindo cenários locais como Ollama e LM Studio.

### Histórico e memória

Conversas, mensagens e memórias são armazenadas no dispositivo. O histórico oferece pesquisa e recursos de organização implementados no banco local.

### Streaming e resiliência

As respostas podem ser exibidas progressivamente. O mecanismo de rotas alternativas considera elegibilidade, falhas e histórico de latência para selecionar uma alternativa quando aplicável.

### Diagnóstico no aplicativo

O Console reúne registros locais de eventos e diagnósticos. Segredos de API são mascarados nos registros.

## Recursos em detalhes

### 1. Conversas e interface

- Conversas persistentes.
- Respostas em streaming.
- Exibição de informações de provedor/modelo quando disponíveis.
- Modos de esforço de pensamento: Automático, Rápido e Pensamento.
- Ações para tentar novamente após falhas.
- Interface adaptativa para diferentes larguras de tela.
- Tema visual com suporte a variantes clara e escura.
- Compartilhamento de texto de outros aplicativos para o Prismind.
- Integração com a ação Android de processamento de texto (`ACTION_PROCESS_TEXT`).

### 2. Ferramentas do agente

O código documenta as seguintes ferramentas:

| Ferramenta | Finalidade | Onde acontece |
|---|---|---|
| `web_search` | Pesquisar informações na web | Serviço externo de pesquisa |
| `web_extract` | Extrair conteúdo de uma página HTTPS | Requisição externa |
| `calculator` | Executar cálculos | Localmente |
| `memory_save` | Salvar uma memória | Localmente |
| `memory_list` | Listar memórias | Localmente |
| `memory_forget` | Solicitar remoção de memórias | Localmente, com confirmação |
| `history_search` | Pesquisar conversas anteriores | Banco local |

O agente valida os argumentos recebidos. Chamadas inválidas ou desconhecidas recebem erros controlados em vez de serem executadas silenciosamente.

### 3. Provedores e modelos

O código do projeto inclui compatibilidade com:

- OpenRouter
- Google Gemini
- Groq
- Cerebras
- Provedores personalizados compatíveis com endpoints OpenAI
- Endpoints locais compatíveis, como Ollama e LM Studio

A compatibilidade efetiva depende do formato de API, modelo, ferramentas, modalidade de anexo e recursos oferecidos pelo endpoint configurado. Nem todo modelo implementa Function Calling ou aceita todos os tipos de anexo.

**Provedores personalizados:** o projeto inclui armazenamento de configurações e validação de URL. Endpoints HTTPS são aceitos; HTTP é restrito a endereços locais/rede privada conforme as validações do aplicativo.

### 4. Failover e responsividade

O mecanismo de fallback pode avançar para outra rota elegível quando uma rota falha. Entre os comportamentos documentados estão:

- Separação entre o limite de espera pelo primeiro token e o tempo de geração.
- Histórico de latência do primeiro token para ordenar alternativas.
- Cooldown para provedores que apresentaram falhas.
- Evitar repetir automaticamente a mesma solicitação em cascata.
- Evitar chamadas duplicadas que poderiam consumir quota ou repetir chamadas de ferramentas.
- Status visual discreto durante a troca de rota.

O fallback não garante uma resposta mais rápida em todas as situações. A latência final também depende da rede e do serviço remoto.

### 5. Histórico, pesquisa e memórias

O armazenamento local usa SQLite. O código documenta:

- Conversas e mensagens persistentes.
- Conversas fixadas e títulos personalizados.
- Busca de mensagens com FTS5 e fallback para `LIKE` quando necessário.
- Memórias com categorias.
- Busca no histórico por meio de `history_search`.
- Migrações de banco não destrutivas documentadas até a versão 4.

### 6. Backup e restauração

O projeto inclui um gerenciador de backup com envelope versionado, verificação SHA-256 e compatibilidade retroativa com o formato anterior. O código também contém suporte criptográfico opcional por senha (PBKDF2-HMAC-SHA256 e AES-GCM).

**Atenção:** a documentação de auditoria e privacidade incluída no repositório registra limitações da interface de backup. Antes de confiar em backups importantes, valide o fluxo na versão instalada e mantenha uma cópia segura. As chaves de API não são incluídas nos backups.

### 7. Voz e anexos

O aplicativo inclui:

- Ditado por voz (STT), usando serviços disponíveis no dispositivo.
- Leitura em voz alta (TTS).
- Anexos de imagem, PDF e texto/código, com limite documentado de até 4 MB.
- Resolução de compatibilidade de anexos conforme o provedor selecionado.

O suporte a anexos varia de acordo com o provedor e o modelo. Um endpoint exclusivamente textual pode não aceitar imagens ou documentos.

### 8. Console e registros

A tela Console apresenta categorias de diagnóstico, incluindo eventos de rede, rotas, ferramentas, avisos e erros. O código prevê filtros e ações para copiar, compartilhar e limpar registros. O conteúdo de chaves é mascarado nos logs.

## Arquitetura

Visão simplificada dos principais fluxos do aplicativo:

```mermaid
flowchart TD
    A[Interface Android<br/>Jetpack Compose] --> B[ChatViewModel e estado da UI]
    B --> C[Orquestração do agente]
    C --> D{Ferramenta necessária?}
    D -->|Não| E[Resposta do provedor]
    D -->|Sim| F[Validação de chamada]
    F --> G[Execução da ferramenta]
    G --> C
    C --> H[Streaming e apresentação]
    H --> A
    B <--> I[(SQLite local)]
    B --> J[Gerenciador de provedores]
    J --> K[OpenRouter / Gemini / Groq / Cerebras]
    J --> L[Endpoints personalizados]
    M[Android Keystore] --> N[Proteção das chaves]
    N --> J
```

### Componentes relevantes

| Arquivo/componente | Responsabilidade |
|---|---|
| `MainActivity.kt` | Activity principal e integração com intents Android |
| `ui/ChatViewModel.kt` | Estado e operações da conversa |
| `ui/ChatScreen.kt` | Interface da conversa |
| `AgentTools.kt` | Integração e execução de ferramentas do agente |
| `AssistantPolicy.java` | Regras, validações e políticas do assistente |
| `ProviderFallback.kt` | Elegibilidade e lógica de rotas alternativas |
| `Streaming.kt` | Tratamento de respostas em streaming |
| `ConversationStore.kt` | Persistência local de conversas e memórias |
| `ApiKeyVault.kt` | Proteção de chaves com Android Keystore |
| `CustomProviderStore.kt` | Provedores personalizados |
| `BackupManager.kt` | Serialização, integridade e operações de backup |
| `AppLog.kt` | Registros de diagnóstico |
| `OpenWebTools.kt` | Pesquisa e extração de conteúdo da web |

## Provedores e modelos

O Prismind não fornece automaticamente acesso gratuito ou ilimitado aos modelos. Para usar provedores que exigem autenticação, configure sua própria chave de API nas opções do aplicativo.

| Provedor | Integração no projeto | Observações |
|---|---|---|
| OpenRouter | Integrada | Catálogo e roteamento dependem do serviço |
| Gemini | Integrada | Modelos e recursos dependem da API Google |
| Groq | Integrada | Capacidades variam por modelo |
| Cerebras | Integrada | Capacidades variam por modelo |
| OpenAI-compatible | Personalizada | Requer endpoint e, quando aplicável, chave |
| Ollama / LM Studio | Endpoint personalizado | Uso local/rede local, conforme configuração |

Consulte os termos, limites, preços e políticas de dados de cada provedor antes de enviar conteúdo.

## Privacidade e segurança

O projeto inclui controles locais, mas a privacidade depende também dos serviços externos configurados.

### Armazenamento local documentado

- Conversas e memórias.
- Preferências e configurações.
- Provedores personalizados.
- Registros do Console, com mascaramento de chaves.
- Chaves de API protegidas pelo Android Keystore.

### Dados enviados aos provedores

Para gerar respostas, o aplicativo pode transmitir ao provedor configurado mensagens, contexto recente, anexos, instruções, memórias e resultados de ferramentas. O fallback pode encaminhar uma solicitação a outro provedor configurado quando a lógica de rota permitir.

As ferramentas de pesquisa e extração também enviam termos de busca ou solicitam páginas externas.

### Medidas presentes no código

- Proteção de chaves com Android Keystore.
- Mascaramento de segredos nos registros.
- Validação de argumentos das ferramentas.
- Bloqueios para determinados padrões de segredo e dados sensíveis.
- Confirmação em operações de remoção de memória.
- Verificações de conteúdo externo e avisos de grounding.
- Backup sem inclusão das chaves de API.

**Importante:** `PRIVACY.md` está identificado no próprio repositório como rascunho. Não o considere uma política legal final. Antes de distribuir publicamente, preencha responsável, contato e data, revise os fluxos reais e publique uma URL acessível da política.

Leia: [`PRIVACY.md`](PRIVACY.md) e [`docs/ASSISTANT.md`](docs/ASSISTANT.md).

## Requisitos

### Para instalar

- Dispositivo Android 8.0 (API 26) ou superior.
- Conexão com a internet para provedores e ferramentas externas.
- Chave de API válida para os provedores que exigirem autenticação.

### Para desenvolver/compilar

- Android Studio compatível com o Android Gradle Plugin do projeto.
- JDK 17.
- Android SDK Platform 36 e ferramentas de build compatíveis.
- Gradle 8.11.1 (a versão usada pelo workflow atual).
- Acesso aos repositórios de dependências Google e Maven Central.

## Instalação

1. Abra a página de [Releases](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/releases).
2. Entre na versão mais recente.
3. Baixe o APK publicado como artefato da release.
4. No Android, autorize a instalação da origem usada para baixar o arquivo, se o sistema solicitar.
5. Instale e abra o Prismind.
6. Configure o provedor e a chave de API nas opções do aplicativo.

> O Android pode exibir um aviso ao instalar APK obtido fora da Play Store. Instale somente arquivos de uma origem em que confie e confira a release correspondente.

## Compilação

### Abrir no Android Studio

1. Baixe ou clone o repositório.
2. Extraia o arquivo-fonte `prismind.zip` caso ele seja mantido como arquivo de origem no repositório.
3. Abra no Android Studio a pasta que contém `settings.gradle.kts`.
4. Configure o JDK 17 e o Android SDK 36.
5. Aguarde a sincronização do Gradle.
6. Selecione a configuração `app` e execute a compilação.

### Compilar pelo terminal

Na pasta raiz do projeto Android (aquela que contém `settings.gradle.kts`):

```bash
gradle --no-daemon :app:assembleDebug
```

Para executar os testes unitários:

```bash
gradle --no-daemon :app:testDebugUnitTest
```

Para executar o Android Lint:

```bash
gradle --no-daemon :app:lintDebug
```

O APK Debug, quando a compilação termina com sucesso, é gerado em:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Assinatura de release

O `app/build.gradle.kts` aceita configuração de assinatura por variáveis de ambiente. O arquivo de keystore e a senha devem ser mantidos fora do Git. Nunca publique keystores, senhas ou chaves de API no repositório.

## Automação e atualização em tempo real

O repositório inclui o workflow:

```text
.github/workflows/build.yml
```

O workflow está configurado para iniciar em:

- `push` para `main` ou `master`;
- `pull_request` direcionado a `main` ou `master`;
- execução manual por `workflow_dispatch`.

### O que o workflow faz atualmente

1. Faz checkout do repositório.
2. Configura JDK 17.
3. Configura Gradle 8.11.1.
4. Instala pacotes do Android SDK.
5. Localiza `prismind.zip` no repositório e extrai o projeto.
6. Executa `:app:assembleDebug`.
7. Publica o APK Debug como artefato por 14 dias.
8. Executa testes unitários e Android Lint com `continue-on-error: true`.
9. Em push para `main` ou `master`, cria ou atualiza a GitHub Release da tag `v<versionName>` e envia o APK.

### Indicadores dinâmicos

Os badges do topo são servidos pelo GitHub e Shields.io. Eles refletem dados atuais do repositório, como estado da última execução, release mais recente e total de downloads.

Para ativá-los, substitua em todo o README:

```text
SEU_USUARIO/SEU_REPOSITORIO
```

pelo caminho real do repositório, por exemplo `organizacao/prismind`.

### Atualizações automáticas

Quando o workflow publica uma nova release, o link de instalação acima aponta para a release mais recente. O conteúdo do README em si é atualizado quando um commit que altera o arquivo é enviado ao GitHub.

**Transparência da automação:** no workflow atual, testes e Lint não bloqueiam a publicação porque usam `continue-on-error: true`. Portanto, um APK publicado não significa, por si só, que toda a suíte de testes e o Lint passaram. Consulte sempre a execução específica em Actions.

> **Verificação importante antes de ativar a CI:** o workflow incluído instala `platforms;android-35` e `build-tools;35.0.0`, enquanto o módulo declara `compileSdk = 36`. Ajuste a etapa de instalação do SDK para instalar também `platforms;android-36` e ferramentas compatíveis antes de considerar a automação validada.

## Testes e qualidade

O projeto contém testes JVM em `app/src/test`. Há também avaliações determinísticas em `evals/`.

Para executar as avaliações locais documentadas:

```bash
sh evals/run.sh
```

A documentação de `docs/ASSISTANT.md` registra uma execução de 40 casos determinísticos com resultado 40/40 PASS para a camada de política. Esse resultado não representa teste de rede, latência real de provedores, qualidade geral de modelos ou validação completa do aplicativo Android.

Consulte também:

- [`AUDITORIA_RELEASE.md`](AUDITORIA_RELEASE.md)
- [`UPGRADE_ROADMAP.md`](UPGRADE_ROADMAP.md)
- [`RELEASE_NOTES.md`](RELEASE_NOTES.md)
- [`QUALITY_AND_RESPONSIVENESS.md`](QUALITY_AND_RESPONSIVENESS.md)

## Estrutura do projeto

```text
Prismind/
├── .github/
│   └── workflows/
│       └── build.yml
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/app/openrt/nativeapp/
│   │   │   ├── assets/
│   │   │   └── res/
│   │   └── test/
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── docs/
│   ├── ASSISTANT.md
│   └── images/
│       └── prismind-logo.png
├── evals/
├── AUDITORIA_RELEASE.md
├── PRIVACY.md
├── RELEASE_NOTES.md
├── UPGRADE_ROADMAP.md
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## Limitações conhecidas e transparência

Este README descreve o conteúdo encontrado no arquivo-fonte recebido; não afirma que uma compilação ou publicação foi executada durante sua preparação.

Pontos importantes:

- O projeto recebido não inclui Gradle Wrapper.
- A CI atual instala Android SDK 35 embora o módulo declare `compileSdk = 36`; a configuração precisa ser alinhada.
- Testes e Lint no workflow estão configurados para não interromper o job quando falham.
- A publicação automatizada descrita é do APK Debug, não de um APK Release assinado nem de um AAB.
- A auditoria de release lista tarefas pendentes antes de uma publicação na Play Store.
- `PRIVACY.md` é um rascunho e precisa de revisão antes de ser publicado como política oficial.
- Não há capturas reais de telas no arquivo recebido. Para evitar apresentar imagens fictícias como se fossem telas do aplicativo, este README usa o logotipo original e um diagrama de arquitetura. Adicione screenshots reais em `docs/images/` quando estiverem disponíveis.

## Histórico de versões

A versão atual declarada no Gradle é **8.9.0**. O histórico detalhado está em [`RELEASE_NOTES.md`](RELEASE_NOTES.md).

Destaques documentados nas versões recentes:

| Versão | Destaques |
|---|---|
| 8.9.0 | Ajustes visuais: estrelas em azul bebê e prisma junto ao nome |
| 8.8.0 | Novo ícone oficial em formato de cristal azul |
| 8.7.0 | Paleta carvão, areia, azul elétrico e azul bebê; navegação inferior e campo de mensagem em pílula |
| 8.6.0 | Nova identidade visual e fonte Lora |
| 8.4.0 | Validação de ferramentas, guardrails e melhorias de grounding |
| 8.3.1 | Preparação de compatibilidade Android 16 e pacote AAB no plano de release |
| 8.2.0 | Streaming resiliente e failover adaptativo |
| 8.1.0 | Redução de tentativas repetidas e cooldown de provedores |
| 8.0.1 | Correções em provedores personalizados, anexos, backup e streaming |
| 8.0.0 | SQLite v4, busca FTS5 e backup versionado |

## Como contribuir

Contribuições são bem-vindas.

1. Faça um fork do repositório.
2. Crie uma branch para sua alteração:

   ```bash
   git checkout -b feature/minha-melhoria
   ```

3. Faça alterações pequenas e focadas.
4. Execute os testes e verificações disponíveis.
5. Revise se não incluiu chaves, tokens, arquivos de keystore ou dados pessoais.
6. Envie um Pull Request com:
   - descrição objetiva;
   - motivo da mudança;
   - passos para reproduzir/testar;
   - capturas reais de tela, quando a interface for alterada.

Para relatar bugs, abra uma [Issue](https://github.com/SEU_USUARIO/SEU_REPOSITORIO/issues) e inclua a versão, a versão do Android, o provedor/modelo (sem revelar chaves) e os passos para reproduzir.

## Privacidade

Consulte [`PRIVACY.md`](PRIVACY.md). O documento atual está marcado como rascunho; revise-o antes de usar como declaração oficial.

## Licença

Nenhum arquivo de licença foi identificado no pacote recebido. Até que uma licença seja adicionada ao repositório, não presuma que o código esteja liberado para redistribuição, modificação ou uso comercial.

---

<div align="center">

**Prismind — inteligência, ferramentas e controle em um único aplicativo Android.**

[Voltar ao topo](#prismind)

</div>

