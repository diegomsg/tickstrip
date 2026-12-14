# Distribuição

O TickStrip é distribuído como APK assinado no GitHub Releases e, futuramente, pelo F-Droid.
Não há dependência de loja proprietária.

## Assinatura

O keystore de release **nunca** entra no repositório. Nesta máquina ele fica em:

```
~/.keystores/tickstrip-release.jks
~/.keystores/tickstrip-keystore.txt   # storeFile, storePassword, keyAlias, keyPassword
```

Faça backup dos dois arquivos (e da senha) em local seguro. Perder o keystore significa não
conseguir mais atualizar o app com a mesma identidade: os usuários teriam que desinstalar e
reinstalar.

Localmente, o build assinado usa `keystore.properties` (ignorado pelo git) na raiz:

```properties
storeFile=/home/SEU_USUARIO/.keystores/tickstrip-release.jks
storePassword=...
keyAlias=tickstrip
keyPassword=...
```

No CI, o `release.yml` lê quatro secrets:

| Secret | Conteúdo |
| --- | --- |
| `TICKSTRIP_KEYSTORE_BASE64` | `base64 -w0 ~/.keystores/tickstrip-release.jks` |
| `TICKSTRIP_KEYSTORE_PASSWORD` | senha do keystore |
| `TICKSTRIP_KEY_ALIAS` | `tickstrip` |
| `TICKSTRIP_KEY_PASSWORD` | senha da chave (a mesma, neste keystore) |

```bash
base64 -w0 ~/.keystores/tickstrip-release.jks | gh secret set TICKSTRIP_KEYSTORE_BASE64
gh secret set TICKSTRIP_KEYSTORE_PASSWORD
gh secret set TICKSTRIP_KEY_ALIAS --body tickstrip
gh secret set TICKSTRIP_KEY_PASSWORD
```

## GitHub Releases

1. Atualize a versão se necessário (`versionName`/`versionCode` são passados pelo CI a partir
   da tag e do número da execução).
2. Crie e envie a tag:

```bash
git tag v1.0.0
git push origin v1.0.0
```

O workflow `Release` roda testes e lint, compila o release com R8, confere a assinatura com
`apksigner`, publica `TickStrip-<versão>.apk` e `SHA256SUMS.txt` no release da tag.

Também é possível disparar manualmente (`workflow_dispatch`) informando a versão.

Atualizações automáticas sem loja: **Obtainium** apontando para este repositório.

## F-Droid

O F-Droid recompila o app a partir do código-fonte e assina com a **chave dele**. O APK do
F-Droid, portanto, tem assinatura diferente do APK do GitHub Releases: trocar de origem exige
desinstalar e reinstalar (não há migração de dados — não há dados).

Passos do mantenedor:

1. Criar conta no GitLab do F-Droid e se apresentar na lista/Matrix de mantenedores.
2. Fazer fork de [`fdroiddata`](https://gitlab.com/fdroid/fdroiddata) e copiar
   [`fdroid/metadata/io.github.diegomsg.tickstrip.yml`](../fdroid/metadata/io.github.diegomsg.tickstrip.yml)
   para `metadata/`.
3. Ajustar `Builds` para a tag lançada (`commit: v1.0.0`), com `subdir: app` e `gradle: [yes]`.
4. Abrir Merge Request. O buildserver do F-Droid usa o SDK/NDK que ele mesmo provisiona;
   dependências são resolvidas do Maven Central/Google — o projeto não usa binários pré-compilados.
5. Depois de aceito, cada tag nova é detectada por `UpdateCheckMode: Tags` + `AutoUpdateMode: Version`.

Requisitos que já estão atendidos: licença OSI (MIT), código-fonte público, build reprodutível
por Gradle, sem *anti-features* (sem rastreamento, sem rede, sem dependências proprietárias).

## Google Play (opcional, fora do escopo atual)

- Taxa única de US$ 25 e verificação de identidade/endereço público.
- Contas pessoais criadas após nov/2023 exigem teste fechado com 12 testadores por 14 dias.
- `targetSdk` precisa acompanhar o calendário anual do Google (API 34/35 hoje); o projeto
  está em 33 de propósito, para *sideload* e repositórios alternativos.
- *Data safety*: declarar zero coleta e zero compartilhamento — é literalmente o que o app faz.

## Versionamento

- `versionName` = tag sem o `v` (`v1.1.0` → `1.1.0`).
- `versionCode` = `major*10000 + minor*100 + patch` (`v1.1.0` → `10100`), calculado pelo Gradle
  a partir do `versionName`; assim o APK do GitHub e o build do F-Droid (que não recebe
  propriedades extras) têm exatamente o mesmo código de versão.
- Builds de debug usam o sufixo de aplicação `.debug` e podem conviver com o release no
  mesmo aparelho.
