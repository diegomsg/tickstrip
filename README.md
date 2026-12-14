# TickStrip

Timers de bolso para Android: uma lista enxuta de cronômetros com gestos, alarme nativo e
**zero persistência**. Nenhum banco de dados, nenhuma preferência, nenhuma telemetria — os
timers vivem apenas na memória do serviço em primeiro plano e desaparecem quando o app morre.

`io.github.diegomsg.tickstrip` · minSdk 26 · targetSdk 33 · Kotlin + Jetpack Compose + Material 3

<p align="center">
  <img src="docs/screenshots/light-timer.png" width="230" alt="Timer em andamento no tema claro" />
  <img src="docs/screenshots/dark-timer.png" width="230" alt="Timer pausado no tema escuro" />
  <img src="docs/screenshots/picker.png" width="230" alt="Seletor HH:MM:SS" />
</p>

---

## Comportamento

| Ação | Resultado |
| --- | --- |
| **+** | Abre o seletor `HH:MM:SS`; todo timer nasce **descartável** e já rodando |
| **Arrastar para a direita** | Pausa / retoma (direção física fixa, mesmo em RTL) |
| **Arrastar para a esquerda** | Exclui, com `Snackbar` de **Desfazer** |
| **Segurar 5 s** | Alterna **descartável ↔ fixo**, com feedback tátil e barra de progresso discreta |
| **Botão neon à direita** | Pausa / retoma; quando o alarme toca, vira **silenciar** |
| **Silenciar um descartável** | O timer sai da lista |
| **Silenciar um fixo** | Volta ao tempo cheio, pausado, pronto para o próximo disparo |
| **Excluir manualmente** | Vale para qualquer timer, a qualquer momento |

O alarme usa `NotificationManager` (canal de alta importância, som e vibração do sistema) e
`AlarmManager.setExactAndAllowWhileIdle` no eixo `elapsedRealtime` — mudar o relógio do
aparelho não adianta nem atrasa um timer. Se o usuário negar alarmes exatos, o app degrada
para `setAndAllowWhileIdle` e avisa na tela. A notificação de cada timer tem botões nativos
de **Pausar/Retomar** e **Remover**; a do alarme tem **Silenciar** e **Fixar**.

Com o app na tela, o toque sai do próprio serviço (`MediaPlayer` + `Vibrator`) e a notificação
do alarme vai para o canal silencioso, para o *heads-up* não cobrir a faixa que o usuário está
vendo. Ao sair do app no meio do toque, o serviço troca para o canal de alarme com som,
vibração e *full-screen intent* — e volta ao modo silencioso quando o app reaparece.

### Trazer o app para frente (opcional, desligado por padrão)

Se você conceder `SYSTEM_ALERT_WINDOW` nas configurações, o TickStrip passa a abrir a tela do
timer quando ele dispara (inclusive sobre outros apps). Sem essa permissão, o caminho padrão é
a notificação de alta importância com *full-screen intent*, que já acende a tela e aparece
sobre a tela de bloqueio.

### Privacidade

- Nada é gravado: sem Room, sem DataStore, sem SharedPreferences, sem histórico.
- Nada é coletado ou enviado: sem analytics, sem rede (o app não declara `INTERNET`).
- Backup e transferência entre dispositivos desativados no manifesto.
- A preferência "trazer para frente" também é só de memória e volta ao padrão ao reiniciar.

## Instalação

- **GitHub Releases**: baixe `TickStrip-<versão>.apk` e o `SHA256SUMS.txt` do release mais recente.
- **Obtainium**: aponte para este repositório para receber atualizações automáticas.
- **F-Droid**: metadados em [`fdroid/metadata/io.github.diegomsg.tickstrip.yml`](fdroid/metadata/io.github.diegomsg.tickstrip.yml);
  a publicação depende da conta de mantenedor no F-Droid (veja [docs/distribuicao.md](docs/distribuicao.md)).
- **Play Store**: fora do escopo — o `targetSdk` 33 é aceito para *sideload* e repositórios
  alternativos, mas novas publicações na Play exigem API 34/35 anualmente.

## Desenvolvimento

Requisitos: JDK 17+ e Android SDK com `platforms;android-35` e `build-tools;35.0.0`
(AGP 8.7.3, Gradle 8.11.1 via wrapper, Kotlin 2.0.21, Compose BOM 2024.10.01).

```bash
export ANDROID_HOME="$HOME/Android/sdk"      # ou sdk.dir em local.properties
./gradlew :app:assembleDebug                 # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest             # cenários relevantes do motor de timers
./gradlew :app:lintDebug
./gradlew :app:assembleRelease               # assinado se houver keystore configurado
```

### Assinatura do release

Nada de chave no repositório. O Gradle procura, nesta ordem:

1. variáveis de ambiente `TICKSTRIP_KEYSTORE_FILE`, `TICKSTRIP_KEYSTORE_PASSWORD`,
   `TICKSTRIP_KEY_ALIAS`, `TICKSTRIP_KEY_PASSWORD` (usadas pelo CI);
2. um `keystore.properties` na raiz (ignorado pelo git) com as chaves `storeFile`,
   `storePassword`, `keyAlias`, `keyPassword`.

Sem keystore o `assembleRelease` gera um APK não assinado, o que é suficiente para inspecionar
o R8, mas não para distribuir.

### Testes

Só os cenários que definem o produto, em `app/src/test`:

1. descartável toca e sai da lista ao ser silenciado;
2. fixo permanece, volta ao tempo cheio e toca de novo;
3. pausa congela o restante e retomada recalcula o prazo;
4. exclusão + desfazer restauram id, estado e tempo restante;
5. ids nunca são reaproveitados depois de um desfazer;
6. o ticker anuncia cada disparo exatamente uma vez;
7. o próximo alarme considera apenas timers rodando;
8. arredondamento do texto do contador.

## Estrutura

```
app/src/main/java/io/github/diegomsg/tickstrip/
├── MainActivity.kt              # Compose, edge-to-edge, tela de bloqueio
├── core/                        # motor puro (sem Android): TimerEngine, TimerRecord
├── service/                     # TimerService (FGS), notificações, alarmes, repositório
└── ui/                          # lista, gestos, seletor HH:MM:SS, tema
app/src/main/res/values-*/       # en, pt-BR, es, it, fr, de, ru, ja, zh
.github/workflows/               # build, testes, OSV, release por tag
fdroid/metadata/                 # metadados para o F-Droid
```

## Idiomas

Interface em **en** (padrão), **pt-BR**, **es**, **it**, **fr**, **de**, **ru**, **ja** e
**zh**, com ícones inequívocos e strings curtas.

## Licença

[MIT](LICENSE) © 2026 diegomsg.
