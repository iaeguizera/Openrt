# Como contribuir com o Prismind

## Pré-requisitos

- JDK 17
- Android SDK Platform 36 e build-tools compatíveis
- Gradle 8.11.1 (a CI usa `gradle/actions/setup-gradle@v4`)
- Android Studio compatível com o Android Gradle Plugin do projeto (opcional)

> O projeto ainda não inclui o Gradle Wrapper. Para gerá-lo localmente:
>
> ```bash
> gradle wrapper --gradle-version 8.11.1
> ```
>
> e versione `gradlew`, `gradlew.bat` e `gradle/wrapper/`.

## Clonar e compilar

```bash
git clone https://github.com/iaeguizera/prismindAgent.git
cd prismindAgent
gradle --no-daemon :app:assembleDebug
```

O APK Debug é gerado em `app/build/outputs/apk/debug/app-debug.apk`.

## Testes e qualidade

```bash
# Testes unitários (JVM)
gradle --no-daemon :app:testDebugUnitTest

# Android Lint
gradle --no-daemon :app:lintDebug

# Evals determinísticos do assistente (offline, só precisa de JDK 17+)
sh evals/run.sh
```

## Assinatura de release

O `app/build.gradle.kts` assina o build `release` quando as variáveis de
ambiente `KEYSTORE_FILE` e `KEYSTORE_PASSWORD` estão definidas. O keystore e
as senhas ficam **fora do Git** — nunca publique keystores, senhas ou chaves
de API no repositório (veja o `.gitignore`).

## Convenções

- Código-fonte em texto puro no repositório (nunca commite ZIPs de código,
  APKs ou AABs — eles são gerados pela CI e publicados como Release).
- Documentação em `docs/` (índice em [docs/README.md](docs/README.md)).
  Notas de versão em [docs/RELEASE_NOTES.md](docs/RELEASE_NOTES.md) — a CI
  usa esse arquivo como texto da GitHub Release.
- Formatação: [.editorconfig](.editorconfig) (UTF-8, LF, 4 espaços no código).
- Ao abrir um Pull Request, descreva a mudança e, se houver, o resultado de
  `testDebugUnitTest`, `lintDebug` e `sh evals/run.sh`.
