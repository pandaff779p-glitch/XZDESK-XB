# XLink Play — Xbox Remote Play & Game Pass Companion (Android)

**XLink Play** é um aplicativo Android nativo em **Kotlin + Jetpack Compose** que conecta diretamente à sua conta **Microsoft / Xbox Live**, sincroniza seu perfil, biblioteca de jogos, assinatura **Game Pass** e consoles pareados, e permite jogar via **Remote Play / Cloud Gaming a 60 FPS** com controles virtuais sem atraso e análise de clipes de gameplay com **Gemini 4 Neon**.

---

## Principais Recursos

- **Login Oficial Microsoft & Xbox Live (OAuth2 + XSTS):**
  - Autenticação interativa via Microsoft OAuth2 ou código de dispositivo no navegador.
  - Troca segura de tokens (`XBL` -> `XSTS` -> `xHome` & `xCloud`) armazenados com criptografia AES-256 no aparelho (`EncryptedSharedPreferences`).
  - Exibição real do seu **Gamertag**, **Gamerscore**, status da assinatura (**Game Pass Ultimate / Core / Free**) e jogos recentes/instalados.
- **Catálogo Game Pass ao Vivo & Biblioteca:**
  - Busca e hidratação em tempo real diretamente dos serviços oficiais Microsoft (`catalog.gamepass.com`, `displaycatalog.mp.microsoft.com`, `titlehub.xboxlive.com` e `xccs.xboxlive.com`).
  - Descoberta de consoles Xbox registrados e comando remoto **Wake-Up** para ligar o console.
- **Streaming WebRTC a 60 FPS + Controle Sem Delay:**
  - Decodificação de vídeo acelerada por hardware via **WebRTC** com telemetria ao vivo (FPS, latência RTT em ms, bitrate em Mbps, resolução).
  - Áudio de jogo roteado em estéreo (`USAGE_GAME`).
  - Controle virtual multi-touch na tela processado diretamente sem atraso de gesto, com suporte a **vibração háptica / rumble** e ajuste de opacidade em tempo real.
  - Suporte nativo a controles físicos Xbox via **Bluetooth ou USB**.
- **Clip AI Lab (Gemini 4 Neon):**
  - Selecione vídeos de gameplay da galeria usando o Android Photo Picker (sem permissões invasivas de armazenamento).
  - Pré-visualize o clipe com **Media3 ExoPlayer** e receba resumo tático, pontos fortes, dicas de melhoria e linha do tempo com momentos-chave gerados pelo modelo **`gemini-4-neon`** via Firebase AI Logic.

---

## Requisitos para Jogar

1. **Android 7.0 (API 24) ou superior** (recomendado Android 12+ para melhor decodificação WebRTC a 60 FPS).
2. **Para Remote Play:** Um console **Xbox Series X|S** ou **Xbox One** com *Recursos Remotos* ativados em *Configurações > Dispositivos e conexões > Recursos remotos*.
3. **Para Cloud Gaming:** Assinatura ativa do **Xbox Game Pass Ultimate** em uma região compatível.

---

## Instalação do APK

1. Baixe o arquivo [`releases/XLinkPlay-v1.0.apk`](releases/XLinkPlay-v1.0.apk) direto deste repositório (ou na aba **Actions / Releases**).
2. No celular Android, habilite *Instalar apps desconhecidos* para o seu gerenciador de arquivos e toque no APK para instalar.
3. Abra o **XLink Play**, vá até a aba **Xbox ID** e conecte sua conta Microsoft.

---

## Stack Técnica

- **Linguagem & UI:** Kotlin, Jetpack Compose, Material 3, Navigation Compose (`@Serializable`)
- **Streaming & Mídia:** Stream WebRTC Android (`org.webrtc`), Media3 ExoPlayer, Coil
- **Rede & Segurança:** OkHttp, EncryptedSharedPreferences (AES-256-GCM), DataStore Preferences
- **IA Multimodal:** Firebase AI Logic (`gemini-4-neon`) + Firebase App Check
