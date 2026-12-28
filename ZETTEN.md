# ZETTEN (versão modificada não oficial do Zalith Launcher 2)

Este é o app de celular do ZETTEN, uma **versão modificada não oficial** do
[Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2) (Copyright (C) 2025-2026 MovTery e
contribuidores), distribuída sob a mesma licença, GNU GPL-3.0 (veja `LICENSE`). Não é afiliado ao Zalith
Launcher nem endossado por ele. Minecraft e OptiFine não vêm no app.

Base: Zalith Launcher 2 versão 2.9.1 (commit e83af67).

Código-fonte público: https://github.com/AstaBW/zetten-mobile-source

## O que não está no código-fonte público

- `ZalithLauncher/zetten_debug.keystore`: a chave de assinatura do ZETTEN. Para compilar, use a sua própria chave
  (as atualizações do app oficial só instalam se assinadas com a chave do ZETTEN).
- `ZalithLauncher/src/main/assets/zetten/zetten-client-1.8.9-pojav.jar`: o mod do ZETTEN para Minecraft. É um programa
  separado, que o app só copia para a pasta do jogo; não faz parte do launcher.
- Imagens dos cosméticos (`res/drawable-nodpi/zetten_cos_*.png`): no lugar delas há imagens vazias do mesmo nome,
  para o projeto compilar.

## O que o ZETTEN mudou (desde 2026-12-05)

Arquivos novos (do ZETTEN), em `ZalithLauncher/src/main/java/com/movtery/zalithlauncher/zetten/`:
- `ZettenSetup.kt`, `ZettenSetupViewModel.kt`: instala e mantém a versão "ZETTEN 1.8.9" (Minecraft 1.8.9 +
  Forge 11.15.1.2318, pasta isolada, mod do ZETTEN embutido em `assets/zetten/`), traz as escolhas do app
  antigo e pede o OptiFine.
- `OptiFineDownloader.kt`: baixa o OptiFine pela página oficial (optifine.net) num WebView.
- `ZettenCosmeticsScreen.kt`: tela "Cosméticos".
- `ZettenUpdater.kt`: atualização do app pelas releases do ZETTEN.
- `ZettenMsLogin.kt`: login da Microsoft sem Client ID próprio (página oficial no WebView do app).
- `ZettenHome.kt`: tela inicial e topo no visual do launcher do ZETTEN para PC.
- `ZettenStyle.kt` e `ZettenShop.kt`: o desenho (cores, títulos cortados, quadros) e a vitrine da loja com as novidades.
- `ZettenPojavControls.kt`: converte layouts de controle do PojavLauncher para o formato do Zalith (cria o
  controle padrão do Pojav a partir de `assets/pojav_default.json`, que vem do PojavLauncher, LGPL-3.0, traz os
  layouts do app antigo e aceita .json do Pojav no "importar").
- `ZettenDiscord.kt` + `jni/zetten_discord/zetten_discord.cpp`: status "Jogando ZETTEN CLIENT" no Discord enquanto o
  jogo está aberto (Discord Social SDK, modo sem login; precisa do app do Discord instalado e logado). O SDK do
  Discord é fechado e **não vem neste código-fonte**: para ter o status, baixe o "Discord Social SDK" (C++) no
  Discord Developer Portal e coloque `lib/release/discord_partner_sdk.aar` em `ZalithLauncher/libs/`. Sem ele o app
  compila e funciona igual, só sem o status (`BuildConfig.ZETTEN_DISCORD = false`).
- `ZettenMouse.kt` e `MouseSideButtons.java`: botões 4 e 5 do mouse; o 4 não vira mais clique direito.
- Recursos: `res/values/zetten_strings.xml`, `res/drawable/ic_zetten_cosmetics.xml`, `res/drawable-nodpi/zetten_cos_*`,
  `zetten_logo.png`, `zetten_bg_waves.png`, ícones `zetten_launcher_*`.

Visual: tema preto e branco fixo (`ui/theme/Theme.kt`, `setting/enums/DarkMode.kt`); a tela inicial do Zalith
(`ui/screens/content/LauncherScreen.kt`) deu lugar à do ZETTEN, que só mostra a versão "ZETTEN 1.8.9"; os atalhos de
download e multiplayer saíram da barra de cima.

Arquivos do Zalith Launcher 2 modificados:
- `ZalithLauncher/build.gradle.kts`, `ZalithLauncher/gradle.properties`: nome ZETTEN, pacote `dev.zetten.mobile`,
  versão e assinatura do ZETTEN.
- `AndroidManifest.xml`: permissão para instalar a atualização; tira as partes de voz/login do SDK do Discord.
- `jni/Android.mk`: módulo `zetten_discord` (só quando o SDK do Discord está em `libs/`).
- `ui/activities/VMActivity.kt`: avisa o Discord quando o jogo abre e fecha; botões laterais do mouse.
- `game/input/LWJGLCharSender.kt`, `game/launch/handler/GameHandler.kt`, `ui/screens/game/GameScreen.kt`: botões laterais do mouse.
- `ui/activities/MainActivity.kt`, `ui/screens/main/MainScreen.kt`, `ui/screens/NormalNavKey.kt`,
  `viewmodel/ScreenBackStackViewModel.kt`: aviso "versão modificada não oficial", aba Cosméticos e preparo da
  versão do ZETTEN na abertura.
- `viewmodel/LauncherUpgradeViewModel.kt`: usa o atualizador do ZETTEN.
- `game/control/ControlManager.kt`: controles do Pojav (veja `ZettenPojavControls.kt`).
- `game/download/engine/BatchDownloader.kt`, `game/download/engine/FileDownloader.kt`: desiste e refaz a
  tentativa de um arquivo que fica 45 s sem receber dados (no celular a instalação parava em 762/763);
  `game/version/download/MinecraftDownloader.kt`: 3 tentativas por arquivo na instalação do jogo.
- `game/account/AccountUtils.kt`, `game/account/microsoft/MicrosoftAuthenticator.kt`,
  `ui/screens/content/AccountManageScreen.kt`, `ui/screens/content/WebViewScreen.kt`: login da Microsoft do
  ZETTEN quando o build não tem Client ID.
- Ícone do app (`mipmap-*`, `drawable/splash_launcher.xml`).
- `.github/workflows/`: CI próprio (`zetten.yml`) no lugar do CI do Zalith.
