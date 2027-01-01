# Documentação do Prismind

Índice da documentação do projeto. A visão geral, instalação e compilação
estão no [README principal](../README.md).

## Documentos vigentes

| Documento | Conteúdo |
|---|---|
| [PRIVACY.md](PRIVACY.md) | Política de privacidade (rascunho — revisar antes de publicar) |
| [RELEASE_NOTES.md](RELEASE_NOTES.md) | Histórico de versões (usado como nota da GitHub Release) |
| [ASSISTANT.md](ASSISTANT.md) | Contratos, guardrails e evals do assistente (`AssistantPolicy`) |

## Roadmap e auditoria

| Documento | Conteúdo |
|---|---|
| [roadmap/UPGRADE_ROADMAP.md](roadmap/UPGRADE_ROADMAP.md) | Roadmap de evolução (documento de época — ver aviso no topo) |
| [audit/AUDITORIA_RELEASE.md](audit/AUDITORIA_RELEASE.md) | Auditoria de release 8.3.1 (documento de época — ver aviso no topo) |

## Histórico

Documentos de etapas anteriores, mantidos apenas como registro. Não
representam o estado atual do projeto.

| Documento | Conteúdo |
|---|---|
| [history/CHANGELOG_CACA_BUGS.md](history/CHANGELOG_CACA_BUGS.md) | Operação Caça-Bugs (anterior à 7.0.0) |
| [history/PORT_STATUS.md](history/PORT_STATUS.md) | Status do port Android 4.3.0 |
| [history/QUALITY_AND_RESPONSIVENESS.md](history/QUALITY_AND_RESPONSIVENESS.md) | Qualidade e responsividade da etapa 3.1 |

## Avaliações (evals)

Os evals determinísticos do assistente ficam em [`../evals/`](../evals/)
e podem ser executados offline apenas com JDK 17+:

```bash
sh evals/run.sh
```
