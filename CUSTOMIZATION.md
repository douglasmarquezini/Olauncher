# Personalização do Olauncher

Base upstream: `tanujnotes/Olauncher`, commit `480d8973193f3e6d46144fcd57a809b69775aa83`. A implementação está sendo publicada no fork `douglasmarquezini/Olauncher`, branch `main`.

## Pet da tela inicial

A integração está em `app/src/main/java/app/olauncher/ui/HomePetView.kt` e é criada pela `HomeFragment`. Os quatro sprites com fundo transparente e canvas consistente em proporção 3:4 ficam em `app/src/main/res/drawable-nodpi/`:

- `pet_idle.png`
- `pet_walk_1.png`
- `pet_walk_2.png`
- `pet_sit.png`

Na transferência inicial, os PNGs são representados por partes `.png.b64.NN` UTF-8, pois a interface de publicação limita o tamanho de cada arquivo de texto; o workflow concatena as partes em ordem, decodifica antes da compilação, faz commit dos PNGs reais na `main` e remove as partes `.b64.*`. Assim, o primeiro checkout limpo e os builds seguintes contêm/empacotam os assets reais sem depender do workspace local. A vista ocupa 72 × 96 dp, ajusta os sprites proporcionalmente e os alinha à base. As referências são resolvidas em runtime, portanto arquivos ausentes não quebram a compilação; sem sprites, o pet permanece oculto. Caminha horizontalmente, alterna quadros a cada 250 ms, muda direção nas bordas e pausa por 3–6 s. O pet é o único alvo de toque/arraste; toques fora dele continuam para a Home. Os callbacks param ao pausar/destruir a vista, e a margem inferior considera os insets da navegação do sistema.

## Fundo e compatibilidade

`HomeAmbientBackgroundView.kt` usa gradientes sólidos distintos: dia entre 06:00 e 17:59 e noite entre 18:00 e 05:59, pelo horário local do dispositivo. O controle **Fundo em gradiente dia/noite** usa a preferência independente `prefs.ambientBackground` (padrão `false`), sem depender de `prefs.dailyWallpaper` ou do `WallpaperWorker`. Quando ativado, a view opaca é colocada atrás do conteúdo da home; ao desativá-lo, fica `GONE` e a janela transparente volta a revelar o wallpaper de sistema que já estava definido. Nenhuma dessas operações chama APIs de gravação ou substituição de wallpaper. A opção nativa **Daily new wallpaper** e seu worker foram mantidos intactos. O long-press nativo nessa opção ainda pode trocar o wallpaper por uma cor sólida, e mudanças nativas de tema podem afetar o wallpaper; isso é comportamento preexistente, separado do controle de gradiente. O texto da home alterna para preto durante o dia e branco à noite, restaurando as cores originais ao desligar o overlay.

A integração de fundo e pet é feita por views adicionadas à `mainLayout`; os gestos e listeners existentes permanecem. O identificador segue `app.olauncher`; o build `debug` upstream acrescenta `.debug` via `applicationIdSuffix`, sem alterar a identidade da variante release. O pet usa lifecycle observer e ViewCompat (dependência core já existente).

## APK de CI

`.github/workflows/build-apk.yml` roda em push para `main`, `master` e `custom/pet-dynamic-wallpaper`, em pull request para `main`/`master` ou manualmente. Configura Java 17 e Android SDK 36, restaura os sprites se necessário, executa `./gradlew assembleDebug`, verifica e publica `app/build/outputs/apk/debug/app-debug.apk` como artefato `Olauncher-Custom-Pet-APK` por 14 dias. A etapa de persistência só executa em push para `main` quando há partes `.png.b64.NN` ou o patch inicial de `HomeFragment`; ela grava PNGs e o Kotlin final e remove os arquivos de transporte, evitando commits repetidos. O `GITHUB_TOKEN` não dispara recursivamente o workflow. A configuração upstream não define product flavors; se forem adicionados, o caminho de saída precisará ser revisto.
