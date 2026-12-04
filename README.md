<div align="center">

<h1><img src="docs/images/icon.png" width="44" height="44" align="absmiddle" alt="Pou" />&nbsp; Pou PC — Native Desktop Port</h1>

**Unofficial Native Desktop Port & Console Enhancement Layer (Windows • Linux)**  
*Built on Java 21 + Dynamic DEX-to-JVM Recompilation + Hardware-Accelerated 2D Pipeline — Zero Android Emulator Required*

[![Windows](https://img.shields.io/badge/Windows-10%2F11%20(x64%20%26%20ARM64)-0078D6?style=for-the-badge&logo=windows&logoColor=white)](#)
[![Linux](https://img.shields.io/badge/Linux-x64%20%26%20ARM64%20(Steam%20Deck)-FCC624?style=for-the-badge&logo=linux&logoColor=black)](#)
[![Engine](https://img.shields.io/badge/Runtime-Java%2021%20%2B%20DEX%20Recompiler-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](#)
[![Display](https://img.shields.io/badge/Display-Widescreen%2016%3A9%20%2F%2021%3A9-6366F1?style=for-the-badge)](#)
[![FPS](https://img.shields.io/badge/Frame%20Rate-Native%20Hz%20%2F%20240%2B%20FPS-16A34A?style=for-the-badge)](#)
[![Achievements](https://img.shields.io/badge/RecompAchievements-270%20Trophies%20%2B%2010%20Boards-F59E0B?style=for-the-badge)](#)
[![By](https://img.shields.io/badge/GitHub-Oficina--do--Berg-181717?style=for-the-badge&logo=github)](https://github.com/Oficina-do-Berg)

<p>
  <a href="https://recomplauncher.com/game/pou-port"><picture><source media="(prefers-color-scheme: dark)" srcset="https://recomplauncher.com/assets/press/launcher/badge-light.svg"><img alt="Get it on RecompLauncher" src="https://recomplauncher.com/assets/press/launcher/badge-dark.svg" height="48"></picture></a>
</p>

### Select Your Language / Escolha seu Idioma / Elige tu Idioma

[**English**](#english) &nbsp;•&nbsp; [**Português (Brasil)**](#português-brasil) &nbsp;•&nbsp; [**Español**](#español)

</div>

---

## Screenshots / Capturas de Tela / Capturas de Pantalla

<div align="center">
  <img src="docs/images/gameplay-widescreen.png" alt="Pou PC Port — Native Widescreen Gameplay with Console Snap-Focus" width="96%"/>
  <p><em>True Widescreen (16:9 / 21:9), Console Snap-Focus UI &amp; Contextual Gamepad Action Badges</em></p>
</div>

<div align="center">
  <img src="docs/images/shop-gamepad.png" alt="Smart Shop Buy Button Focus on Gamepad" width="48%"/>
  <img src="docs/images/minigame-colormatch.png" alt="All 28 Minigames Remapped for Joystick — Color Match Live Slide" width="48%"/>
  <p><em>Left: Smart <code>BUY</code> button focus inside scrollable Shop lists • Right: Native joystick row/column sliding in Color Match</em></p>
</div>

<div align="center">
  <img src="docs/images/outside-garden.png" alt="Outside Garden Cloud Control with Gamepad" width="48%"/>
  <img src="docs/images/outside-goal.png" alt="Outside Playground Aim Reticle &amp; Flick Kick" width="48%"/>
  <p><em>Full Outside (Quintal) Controller Support: Garden Cloud flight &amp; watering (left) and Playground Goal / Pool Aim Reticle (right)</em></p>
</div>

<div align="center">
  <img src="docs/images/starpopper-widescreen.png" alt="Star Popper Widescreen Centering Fix &amp; Live Aim Ray" width="72%"/>
  <p><em>Bytecode-patched Star Popper widescreen centering &amp; live 360° analog bounce aim</em></p>
</div>

---

# English

## About the Project
This repository hosts an unofficial **Native Desktop Port & Console Enhancement Layer (Windows & Linux)** for **Pou** (Android `v1.4.141`, `me.pou.app`), created by [Oficina do Berg](https://github.com/Oficina-do-Berg).

Instead of running inside a heavy Android emulator, this port uses a **clean-room Java 21 Android Micro-Runtime + Dynamic DEX-to-JVM Bytecode Recompiler (`dex-translator` + ASM 9.11)** that strips ~27,000 third-party ad/tracker classes, translates the original game logic once on first boot, caches it locally, and executes Pou natively on **Windows (`x64`/`ARM64`)** and **Linux (`x64`/`ARM64` & Steam Deck)** with hardware-accelerated rendering, unlocked high frame rates, full console controller support, real-time offline progression, cheats menu, and **270 RecompLauncher Achievements**.

> [!IMPORTANT]
> **Clean-Room BYO-APK (*Bring Your Own APK*) & Recommended APK Version:**  
> This repository contains **zero copyrighted game assets, sprites, audio, or Zakeh/Pou APK binaries**. To build and play, you supply your own legally obtained **`Pou.apk`**.
>
> **Tested Version:** **`Pou v1.4.141`** (`me.pou.app`) — **recommended** for guaranteed compatibility with all enhancements (Widescreen patches, High-FPS clock, Console Gamepad controls, Cheats, and all 270 Achievements). Other APK versions **may work**, as the importer dynamically translates bytecode and generates stubs, **but they have not been tested**.

---

## Exclusive PC Features & Enhancements

* **Native Console Controller Mode (Zero Floating Cursor Needed):**
  * **Windows (`XInput` + `WinMM`):** Plug & Play for Xbox Series/One/360, PlayStation DualShock 4 / DualSense (with automatic `× ○ □ △` vs `A B X Y` badges), Switch Pro, 8BitDo, and generic USB/Bluetooth gamepads.
  * **Linux (`/dev/input/js*` + `sysfs`):** Zero-dependency pure-Java Linux kernel joystick driver with automatic Xbox (`xpad`) & Sony DualShock/DualSense (`hid-playstation`) layout detection.
  * **Snap-Focus UI & Smart Shop Navigation:** Auto-focuses room actions (feed, soap, shower, clean poops, pet, toss ball), Game Over *Play Again*, Swing message popups, real vertical Shop/Games scrolling, and snaps directly onto `BUY` / `UNLOCK` buttons inside Shop rows.
  * **All 28 Minigames + Outside Zones Tailored for Gamepad:** Custom per-game controls for *Sad Tap*, *Color Tap*, *Match Tap*, *Memory*, *Find Pou*, *Pou Sounds*, *Sudoku*, *Color Match* (live row/col slide), *Food Swap*, *Connect / Connect 2 / Word Find* (hold-to-draw path), *Food Drop* (direct drag), *Beach Volley* (2-pointer multi-touch), *Hill Drive* (analog trigger pedals), *Sky Jump / Free Fall / Tumble* (analog tilt), *Pou Popper / Star Popper* (live bounce aim), *Hoops* (slingshot), *Garden Cloud* watering/showering, and *Goal / Pool* Aim Reticle.
  * **Smart Mouse Auto-Hide:** Cursor automatically hides after `2.5s` idle or instantaneously whenever you touch the controller (and wakes cleanly on mouse movement).
* **True Widescreen (`16:9` / `21:9` Ultrawide) & Bytecode Centering Fixes (`F10` / `F11`):**
  * Expands Pou's rooms, minigames, and Star Popper wheel cleanly to desktop widescreen without stretching, with instant toggle back to Classic `3:5` mobile portrait.
* **Unlocked High Refresh Rate (`Auto Monitor Hz` / `60–240 FPS` / `Unlimited` + `F3` OSD):**
  * Replaces fixed mobile throttling with a nanosecond-accurate `62.5 TPS` physics clock decoupled from the GPU-accelerated `VolatileImage` render loop.
* **Real-Time Offline Clock & Progression:**
  * Tracks real wall-clock time across closes, minimizes, and OS sleep/hibernate — Pou naturally gets hungry, dirty, sleepy (lights off), or grows flowers while you are away!
* **Live Seamless Language Switcher (`14 Languages`):**
  * Hot-reloads Pou's language without closing the desktop window, syncing the top menu bar, focus badges, and minigame hints instantly.
* **Optional Top-Bar `Cheats` Menu & Portable `./saves/`:**
  * Built-in Coins, `+99` Foods & Potions, Max Stats, Clean/Water, Level Up (up to `270`), Baby/Adult toggle, Unlock All Shop Items & Achievements — with all saves cleanly isolated in `./PouPC/saves/`.
* **270 RecompAchievements + 10 Leaderboards (`Recomp Launcher SDK v1`):**
  * Full `RL_SESSION` IPC support (**Named Pipe** on Windows + **Unix Domain Socket** on Linux), rich presence, ranked vs casual cheat detection, standalone golden trophy banners, and an in-game **Achievements (270)** browser (`Game -> Achievements`).

---

## Easy 1-Click Setup Guide (Windows & Linux)

### Requirements
1. **Windows 10/11** or **Linux** *(Ubuntu, Mint, Fedora, Debian, Arch, SteamOS / Steam Deck)*.
2. **Java 21 (JDK 21)** — needed only to compile from source; packaged builds embed a minimal `jlink` JRE.
3. Your own original **`Pou.apk`** file (`me.pou.app`) — **`v1.4.141` recommended** *(other versions may work, but are untested)*.

### Step-by-Step
1. **Download this repository:** click **`Code` -> `Download ZIP`** and extract it (or `git clone https://github.com/Oficina-do-Berg/POU-PORT.git`).
2. **Build & Run for your OS:**
   * **Windows:** Double-click **`build.bat`** (auto-detects JDK 21+ & Maven, compiles `PouPC/PouPC.exe` with embedded Pou icon, and preserves `PouPC/saves/`) — or run **`play.bat`**.
   * **Linux / Steam Deck:** Run **`chmod +x play.sh build-linux.sh && ./build-linux.sh`** to generate `PouPC-Linux/bin/PouPC` (or launch directly with **`./play.sh`** if Java 21 is installed).
3. **First launch only:** Drag-and-drop or select your **`Pou.apk`** in the launcher window. The port strips ads, translates bytecode once (< 2s, cached in `saves/importer/`), and starts immediately. **Every future launch opens straight into Pou!**

---

## PC Controls & Hotkeys

| Input | Action |
| :--- | :--- |
| **Mouse Left / Drag / Wheel** | Interact with Pou, feed, wash, play minigames, scroll lists |
| **Right-Click / `ESC` / `Backspace`** | Android Back / Close overlay / Pause |
| **`W` `A` `S` `D` / Arrows / `Space`** | Smart per-minigame keyboard controls: **Beach Volley** (`A`/`D` move + `W`/`Space` jump simultaneously), **Cliff Jump / Cloud Pass** (`W`/`Space` jump & double-jump), **Cliff Dash** (`W`/`S` switch lanes), **Hill Drive** (`A`/`S` brake, `D`/`W`/`Space` gas), **Jet Pou** (`W`/`Space` thrust), **Sky/Water Hop** (`A`/`D` hop), **Pet Walk** (`W`/`D`/`S`), **Food Drop** (`A`/`D` drag), **Sky Jump / Free Fall / Tumble** (tilt) |
| **`Z` / `X`** | Dual left/right pedals (*Hill Drive*, *Cliff Jump*) |
| **`F1` / `F3` / `F10` / `F11`** | Controls Help / Toggle FPS OSD / Cycle Display Mode / Fullscreen |
| **Gamepad D-Pad / Left Stick** | Snap-focus UI, Grid/Board move, Tilt, Aim, Drive |
| **Gamepad `×` / `A`** | Activate / Feed / Soap / Clean Poop / Throw Ball / Water / Shoot |
| **Gamepad `○` / `B`** | Back / Close popup or menu |
| **Gamepad `L1`/`R1` (`LB`/`RB`)** | Switch rooms or Outside zones instantly |
| **Gamepad `□`/`△` (`X`/`Y`)** | Cycle Fridge Food / Lab Potion / Playground mode (*Goal ↔ Pool*) |
| **Gamepad Right Stick** | Smooth list scrolling (*Shop*, *Games*, *Achievements*) & slide gestures |
| **Gamepad `Start` / `Options`** | Open Pou Info or Pause Minigame |

---
---

# Português (Brasil)

## Sobre o Projeto
Este repositório traz um **Port Nativo não-oficial para Desktop (Windows e Linux)** do clássico **Pou** (Android `v1.4.141`, `me.pou.app`), desenvolvido pela [Oficina do Berg](https://github.com/Oficina-do-Berg).

Em vez de rodar em um emulador pesado de Android, este port utiliza um **Micro-Runtime Android em Java 21 + Recompilador Dinâmico DEX-para-JVM (`dex-translator` + ASM 9.11)** que remove ~27.000 classes de anúncios/rastreadores, converte e faz cache do bytecode do jogo localmente na primeira abertura, e executa o Pou nativamente no **Windows (`x64`/`ARM64`)** e **Linux (`x64`/`ARM64` e Steam Deck)** com renderização acelerada por GPU, FPS desbloqueado, suporte completo a controles de console, relógio em tempo real offline, menu de cheats e **270 Conquistas para o Recomp Launcher**.

> [!IMPORTANT]
> **Modelo Limpo (*Bring Your Own APK*) & Versão de APK Recomendada:**  
> Este repositório **não hospeda nem distribui nenhum arquivo protegido por direitos autorais** (sem `.apk`, sprites, sons ou binários originais). Você fornece a sua própria cópia do **`Pou.apk`**.
>
> **Versão Testada:** **`Pou v1.4.141`** (`me.pou.app`) — **aconselhamos usar esta versão**, pois todos os patches de Widescreen, FPS alto, controles no Joystick, Cheats e as 270 Conquistas foram testados e validados nela. **Outras versões do APK podem funcionar** (pois o importador traduz o bytecode e gera stubs dinamicamente), **porém não foram testadas**.

---

## Funcionalidades Exclusivas de PC

* **Modo Console Nativo Plug & Play (Zero Cursor Flutuante):**
  * **Windows (`XInput` + `WinMM`):** Compatível com Xbox Series/One/360, PlayStation DualShock 4 / DualSense (com ícones automáticos `× ○ □ △` ou `A B X Y`), Switch Pro, 8BitDo e controles USB/Bluetooth genéricos.
  * **Linux (`/dev/input/js*` + `sysfs`):** Driver nativo em Java puro para controles no Linux com detecção automática de Xbox (`xpad`) e DualShock/DualSense (`hid-playstation`).
  * **Foco Inteligente e Compras na Loja:** Pula direto entre sabonete, chuveiro, **cocôs no banheiro** (desviando da Loja), comida, bola, Game Over (*Jogar novamente*), popups de aviso, scroll real das listas e trava **direto no botão `COMPRAR`** dentro das lojas.
  * **Todos os 28 Minigames + Quintal (`Outside`) adaptados ao Controle e Teclado (`WASD` / Setas / `Espaço`):** Inclui *Beach Volley* (multi-touch 2 dedos: mover + pular juntos), *Cliff Jump* e *Cliff Dash* (Skate — pulo/pulo duplo em `W`/`Espaço` e troca de pistas em `W`/`S`), *Hill Drive* (`A`/`D`/`W`/`S`/gatilhos), *Pet Walk*, *Jet Pou*, *Cloud Pass*, *Sky/Water Hop*, *Food Drop*, *Color Match*, *Food Swap*, *Connect / Word Find*, *Star Popper / Pou Popper*, *Hoops*, *Nuvem do Jardim* e *Mira de Gol/Piscina*.
  * **Ocultação Automática do Mouse:** O ponteiro do mouse some após `2,5s` parado ou instantaneamente ao mexer no controle, voltando ao mover o mouse.
* **Widescreen Nativo (`16:9` / `21:9`) e FPS Alto Desbloqueado (`F10` / `F11` / `F3`):**
  * Tela cheia/janela widescreen sem esticar o Pou (com correção de centralização no *Star Popper*), e taxa de quadros desbloqueada até o refresh do monitor (`60Hz–240Hz+`) com física desacoplada a `62,5 TPS` constantes.
* **Relógio em Tempo Real Offline:**
  * Calcula o tempo real passado enquanto o jogo esteve fechado, minimizado ou com o PC suspenso — o Pou sente fome, fica sujo, descansa com a luz apagada e as flores secam naturalmente igual ao celular.
* **Troca de Idioma Sem Fechar o App + Menu de `Cheats` + Pasta Portátil `saves/`:**
  * Troque de idioma pelas Configurações do Pou ou pelo menu **Idioma** sem reiniciar o app.
  * Menu **Cheats** integrado (Moedas, Moedas Infinitas `999.999`, Pou `100%`, Nível `+1 / +10 / 270`, Bebê/Adulto, `+99` Comidas & Poções e Desbloquear Loja/Conquistas).
  * Tudo salvo de forma portátil em `./PouPC/saves/` (preservado automaticamente entre compilações).
* **270 Conquistas + 10 Leaderboards (`RecompAchievements SDK v1`):**
  * Integração nativa com o **Recomp Launcher** (`Named Pipe` no Windows + `Unix Domain Socket` no Linux), banner dourado animado in-game, tela **Jogo -> Conquistas (270)...** e detecção automática de modo Casual ao usar cheats.

---

## Como Compilar e Jogar (Windows e Linux)

### Pré-requisitos
1. **Windows 10/11** ou **Linux** *(Ubuntu, Mint, Fedora, Debian, Arch, SteamOS / Steam Deck)*.
2. **Java 21 (JDK 21)** para compilar *(o Maven é detectado ou baixado automaticamente na primeira compilação; a build final já embute uma JRE mínima própria)*.
3. Sua cópia original do **`Pou.apk`** (`me.pou.app`) — **recomendado `v1.4.141`** *(outras versões podem funcionar, mas não foram testadas)*.

### Passo a Passo
1. **Baixe este repositório:** clique em **`Code` -> `Download ZIP`** e extraia em uma pasta (ou clone com `git clone https://github.com/Oficina-do-Berg/POU-PORT.git`).
2. **Compile e Execute:**
   * **Windows:** Dê dois cliques em **`build.bat`** para gerar o portátil **`PouPC\PouPC.exe`** com o ícone do Pou embutido (ou abra direto pelo **`play.bat`**).
   * **Linux / Steam Deck:** Execute **`chmod +x play.sh build-linux.sh && ./build-linux.sh`** para gerar o pacote portátil `PouPC-Linux/bin/PouPC` (ou rode **`./play.sh`** diretamente se já tiver Java 21).
3. **Na 1ª abertura:** Selecione ou arraste seu **`Pou.apk`** na janela inicial. O importador remove anúncios, compila o cache uma única vez e salva em `saves/`. **Das próximas vezes, abre direto no Pou!**

---
---

# Español

## Sobre el Proyecto
Este repositorio ofrece un **Port Nativo no oficial para Escritorio (Windows y Linux)** de **Pou** (Android `v1.4.141`, `me.pou.app`), desarrollado por [Oficina do Berg](https://github.com/Oficina-do-Berg).

En lugar de usar un emulador de Android, implementa un **Micro-Runtime Android en Java 21 + Recompilador Dinámico DEX-a-JVM (`dex-translator` + ASM 9.11)** que elimina ~27.000 clases de anuncios/rastreadores, traduce el juego localmente al iniciar por primera vez y lo ejecuta de forma nativa en **Windows (`x64`/`ARM64`)** y **Linux (`x64`/`ARM64` y Steam Deck)** con pantalla ancha real, alto FPS, soporte completo de mando, reloj en tiempo real offline, menú de trucos y **270 Logros para Recomp Launcher**.

> [!IMPORTANT]
> **Arquitectura Limpia (*Bring Your Own APK*) y Versión de APK Recomendada:**  
> Este repositorio **no contiene archivos protegidos por derechos de autor** (sin `.apk`, sprites, audio ni binarios originales). Tú aportas tu propia copia de **`Pou.apk`**.
>
> **Versión Probada:** **`Pou v1.4.141`** (`me.pou.app`) — **se recomienda usar esta versión** para compatibilidad total garantizada con pantalla ancha, alto FPS, controles de mando, trucos y los 270 logros. **Otras versiones del APK pueden funcionar** gracias al traductor dinámico, **pero no han sido probadas**.

### Instalación Rápida (Windows y Linux)
* **APK recomendado:** **`Pou v1.4.141`** (`me.pou.app`) — versión probada *(otras versiones pueden funcionar, sin garantía)*.
* **Windows:** Haz doble clic en **`build.bat`** para compilar **`PouPC\PouPC.exe`** portátil (o inicia con **`play.bat`**).
* **Linux / Steam Deck:** Ejecuta **`chmod +x play.sh build-linux.sh && ./build-linux.sh`** (o ejecuta **`./play.sh`** directamente con Java 21).
* En el primer inicio, arrastra o selecciona tu **`Pou.apk`** original.

---

## Architecture / Arquitetura Técnica

```mermaid
flowchart LR
    APK["User's Pou.apk<br/>(Local only • Git-ignored)"] -->|ApkImporter| RES["ARSC + Binary XML<br/>Sprites, Sounds &amp; Locales"]
    APK -->|DEX2JAR + ASM 9.11| CORE["pou-game.jar &amp; pou-stubs.jar<br/>(Ads stripped • Widescreen &amp; 62.5 TPS patched)"]
    SHIM["Java 21 Micro-Runtime<br/>(Android Shim, VolatileImage GPU, SoundPool,<br/>XInput/WinMM/Linux js*, Cheats, Offline Clock)"] --> APP["Portable Native Build<br/>Windows (PouPC.exe) • Linux (PouPC / play.sh)"]
    CORE --> APP
    RES --> APP
    APP <-->|RL_SESSION Pipe / Unix Socket| RL["Recomp Launcher<br/>(270 Achievements &amp; 10 Leaderboards)"]
```

---

## Legal Notice / Aviso Legal

* **EN:** Non-commercial, fan-made preservation and interoperability port, not affiliated with or endorsed by Zakeh / Pou. *Pou* and all related trademarks are property of their respective owners. Zero proprietary binaries or game assets are hosted or distributed in this repository.
* **PT:** Projeto de preservação e portabilidade feito por fãs, sem fins lucrativos e sem afiliação com Zakeh / Pou. *Pou* e suas marcas pertencem aos seus respectivos proprietários. Nenhum `.apk`, sprite, música ou binário proprietário está incluído neste repositório.
* **ES:** Proyecto no comercial hecho por fans con fines de preservación e interoperabilidad, sin afiliación con Zakeh / Pou. *Pou* y sus marcas pertenecen a sus respectivos propietarios. Este repositorio no aloja ni distribuye archivos originales protegidos.

<div align="center">
  <br/>
  Developed by <a href="https://github.com/Oficina-do-Berg"><strong>Oficina do Berg</strong></a>
</div>
