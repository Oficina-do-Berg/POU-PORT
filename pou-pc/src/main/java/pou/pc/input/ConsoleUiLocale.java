package pou.pc.input;

import pou.pc.core.PouRuntimeConfig;

import java.util.Locale;

/**
 * Provides localized short controller badges and minigame control hints matching Pou's active
 * runtime {@link Locale} (updated automatically when the player changes language in Pou Settings).
 */
public final class ConsoleUiLocale {

    private ConsoleUiLocale() {
    }

    public static String activeLang() {
        Locale loc = null;
        PouRuntimeConfig cfg = PouRuntimeConfig.getDefault();
        if (cfg != null && cfg.getLocale() != null && !cfg.getLocale().getLanguage().isEmpty()) {
            loc = cfg.getLocale();
        }
        if (loc == null) {
            loc = Locale.getDefault();
        }
        String lang = loc != null ? loc.getLanguage() : "en";
        if (lang == null || lang.isEmpty()) {
            return "en";
        }
        return lang.toLowerCase(Locale.ROOT);
    }

    public static String actionHint(FocusTarget.ActionKind kind, boolean playstation) {
        String btn = playstation ? "×" : "A";
        String lang = activeLang();
        return switch (kind) {
            case CLEAN_POOP -> btn + " " + tr(lang,
                    "Limpar", "Clean", "Limpiar", "Nettoyer", "Putzen",
                    "Pulisci", "Uklidit", "Posprzątaj", "Убрать", "Temizle", "Opruimen", "掃除", "치우기", "清理");
            case DRAG_TO_POU -> btn + " " + tr(lang,
                    "Dar ao Pou", "Feed Pou", "Dar a Pou", "Donner à Pou", "Füttern",
                    "Dai a Pou", "Nakrmit", "Nakarm", "Покормить", "Besle", "Voeren", "あげる", "먹이기", "喂食");
            case RUB_POU -> btn + " " + tr(lang,
                    "Limpar", "Wash", "Limpiar", "Laver", "Waschen",
                    "Lava", "Umýt", "Umyj", "Помыть", "Yıka", "Wassen", "洗う", "씻기기", "清洗");
            case TOSS_BALL -> btn + " " + tr(lang,
                    "Jogar Bola", "Throw Ball", "Lanzar", "Lancer", "Werfen",
                    "Lancia", "Hodit míč", "Rzuć", "Бросить", "At", "Gooien", "投げる", "던지기", "扔球");
            case PET_POU -> btn + " " + tr(lang,
                    "Carinho", "Pet", "Acariciar", "Caresser", "Streicheln",
                    "Accarezza", "Pohladit", "Pogłaszcz", "Погладить", "Sev", "Aaien", "なでる", "쓰다듬기", "抚摸");
            case WATER_FLOWERS -> btn + " " + tr(lang,
                    "Regar", "Water", "Regar", "Arroser", "Gießen",
                    "Annaffia", "Zalít", "Podlej", "Полить", "Sula", "Water geven", "水やり", "물주기", "浇花");
            case SLIDE_GRID -> btn + " " + tr(lang,
                    "Segure + Mover", "Hold + Move", "Mantén + Mover", "Maint. + Bouger", "Halten + Bewegen",
                    "Tieni + Muovi", "Držet + Posun", "Przytrzymaj + Ruch", "Зажми + Двигай",
                    "Basılı tut + Kaydır", "Houd + Schuif", "長押し+移動", "누른 채 이동", "按住+滑动");
            case SWAP_GRID -> btn + " " + tr(lang,
                    "Trocar", "Swap", "Cambiar", "Échanger", "Tauschen",
                    "Scambia", "Prohodit", "Zamień", "Поменять", "Değiştir", "Wissel", "入替", "교환", "交换");
            case DRAW_PATH -> btn + " " + tr(lang,
                    "Segure + Ligar", "Hold + Draw", "Mantén + Unir", "Maint. + Relier", "Halten + Ziehen",
                    "Tieni + Collega", "Držet + Spojit", "Przytrzymaj + Połącz", "Зажми + Веди",
                    "Basılı tut + Çiz", "Houd + Teken", "長押し+なぞる", "누른 채 연결", "按住+连线");
            default -> btn;
        };
    }

    public static String minigameHint(PouSceneInspector.SceneKind kind, String gameClass, boolean ps) {
        String a = ps ? "×" : "A";
        String b = ps ? "○" : "B";
        String y = ps ? "△" : "Y";
        String x = ps ? "□" : "X";
        String lb = ps ? "L1" : "LB";
        String rb = ps ? "R1" : "RB";
        String lt = ps ? "L2" : "LT";
        String rt = ps ? "R2" : "RT";
        String lang = activeLang();

        return switch (kind) {
            case MINIGAME_GRID_SLIDE -> tr(lang,
                    "Segure " + a + " + Direcional (ou Analóg. Dir.) p/ deslizar  •  " + y + "/" + lb + " Embaralhar",
                    "Hold " + a + " + Stick/D-Pad (or R-Stick) to slide  •  " + y + "/" + lb + " Shuffle",
                    "Mantén " + a + " + Stick (o Stick Der.) para deslizar  •  " + y + "/" + lb + " Mezclar",
                    "Maint. " + a + " + Stick (ou Stick D.) pour glisser  •  " + y + "/" + lb + " Mélanger",
                    a + " halten + Stick (oder R-Stick) zum Schieben  •  " + y + "/" + lb + " Mischen",
                    "Tieni " + a + " + Stick (o Stick D.) per scorrere  •  " + y + "/" + lb + " Mescola",
                    "Držte " + a + " + páčku (nebo P-páčku) pro posun  •  " + y + "/" + lb + " Zamíchat",
                    "Przytrzymaj " + a + " + drążek aby przesunąć  •  " + y + "/" + lb + " Tasuj",
                    "Зажмите " + a + " + стик для сдвига  •  " + y + "/" + lb + " Перемешать",
                    a + " basılı tut + kaydır  •  " + y + "/" + lb + " Karıştır",
                    "Houd " + a + " + stick om te schuiven  •  " + y + "/" + lb + " Schudden",
                    a + "長押し+スティックでスライド  •  " + y + "/" + lb + " シャッフル",
                    a + " 누른 채 스틱으로 밀기  •  " + y + "/" + lb + " 섞기",
                    "按住" + a + "+摇杆滑动  •  " + y + "/" + lb + " 洗牌");
            case MINIGAME_GRID_SWAP -> tr(lang,
                    a + " Selecionar  •  Segure " + a + " + Direcional (ou Analóg. Dir.) p/ trocar",
                    a + " Select  •  Hold " + a + " + Stick (or R-Stick) to swap",
                    a + " Elegir  •  Mantén " + a + " + Stick (o Stick Der.) para cambiar",
                    a + " Choisir  •  Maint. " + a + " + Stick (ou Stick D.) pour échanger",
                    a + " Wählen  •  " + a + " halten + Stick (oder R-Stick) zum Tauschen",
                    a + " Scegli  •  Tieni " + a + " + Stick (o Stick D.) per scambiare",
                    a + " Vybrat  •  Držte " + a + " + páčku (nebo P-páčku) pro prohození",
                    a + " Wybierz  •  Przytrzymaj " + a + " + drążek aby zamienić",
                    a + " Выбрать  •  Зажмите " + a + " + стик для обмена",
                    a + " Seç  •  " + a + " basılı tut + değiştir",
                    a + " Kies  •  Houd " + a + " + stick om te wisselen",
                    a + "選択  •  " + a + "長押し+スティックで入替",
                    a + " 선택  •  " + a + " 누른 채 스틱으로 교환",
                    a + "选择  •  按住" + a + "+摇杆交换");
            case MINIGAME_GRID_PATH -> tr(lang,
                    "Segure " + a + " + Direcional para desenhar caminho  •  Solte " + a + " p/ confirmar",
                    "Hold " + a + " + Stick/D-Pad to draw path  •  Release " + a + " to confirm",
                    "Mantén " + a + " + Stick para trazar  •  Suelta " + a + " para confirmar",
                    "Maint. " + a + " + Stick pour tracer  •  Relâchez " + a + " pour valider",
                    a + " halten + Stick zum Verbinden  •  " + a + " loslassen zum Bestätigen",
                    "Tieni " + a + " + Stick per collegare  •  Rilascia " + a + " per confermare",
                    "Držte " + a + " + páčku pro kreslení  •  Pusťte " + a + " pro potvrzení",
                    "Przytrzymaj " + a + " + drążek aby połączyć  •  Puść " + a + " aby zatwierdzić",
                    "Зажмите " + a + " + стик для линии  •  Отпустите " + a,
                    a + " basılı tut + çiz  •  Onaylamak için bırak",
                    "Houd " + a + " + stick om te verbinden  •  Laat los",
                    a + "長押し+スティックでなぞる  •  離して確定",
                    a + " 누른 채 이동해 연결  •  떼면 확정",
                    "按住" + a + "+摇杆连线  •  松开确认");
            case MINIGAME_GRID_TAP -> {
                if ("qq3".equals(gameClass)) {
                    yield tr(lang,
                            "Direcional: Grade  •  " + lb + "/" + rb + ": Trocar Número  •  " + a + ": Colocar",
                            "Stick/D-Pad: Grid  •  " + lb + "/" + rb + ": Switch Digit  •  " + a + ": Place",
                            "Stick: Cuadrícula  •  " + lb + "/" + rb + ": Número  •  " + a + ": Poner",
                            "Stick: Grille  •  " + lb + "/" + rb + ": Chiffre  •  " + a + ": Placer",
                            "Stick: Feld  •  " + lb + "/" + rb + ": Zahl  •  " + a + ": Setzen",
                            "Stick: Griglia  •  " + lb + "/" + rb + ": Numero  •  " + a + ": Metti",
                            "Páčka: Mřížka  •  " + lb + "/" + rb + ": Číslo  •  " + a + ": Vložit",
                            "Drążek: Plansza  •  " + lb + "/" + rb + ": Cyfra  •  " + a + ": Wpisz",
                            "Стик: Поле  •  " + lb + "/" + rb + ": Цифра  •  " + a + ": Поставить",
                            "Çubuk: Izgara  •  " + lb + "/" + rb + ": Sayı  •  " + a + ": Yerleştir",
                            "Stick: Raster  •  " + lb + "/" + rb + ": Cijfer  •  " + a + ": Plaats",
                            "スティック:マス  •  " + lb + "/" + rb + ":数字  •  " + a + ":決定",
                            "스틱: 칸  •  " + lb + "/" + rb + ": 숫자  •  " + a + ": 입력",
                            "摇杆: 格子  •  " + lb + "/" + rb + ": 切数字  •  " + a + ": 填入");
                }
                if ("dn2".equals(gameClass)) {
                    yield tr(lang,
                            "Direcional + " + a + "  •  Atalhos: " + x + " / " + y + " / " + lb + " / " + rb,
                            "D-Pad + " + a + "  •  Shortcuts: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Cruceta + " + a + "  •  Atajos: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Croix + " + a + "  •  Raccourcis: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Steuerkreuz + " + a + "  •  Direkt: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Croce + " + a + "  •  Rapidi: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Šipky + " + a + "  •  Zkratky: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Krzyżak + " + a + "  •  Skróty: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Крестовина + " + a + "  •  Кнопки: " + x + " / " + y + " / " + lb + " / " + rb,
                            "Yön + " + a + "  •  Kısayollar: " + x + " / " + y + " / " + lb + " / " + rb,
                            "D-Pad + " + a + "  •  Snel: " + x + " / " + y + " / " + lb + " / " + rb,
                            "方向+" + a + "  •  ショートカット: " + x + "/" + y + "/" + lb + "/" + rb,
                            "방향+" + a + "  •  단축키: " + x + "/" + y + "/" + lb + "/" + rb,
                            "方向+" + a + "  •  快捷键: " + x + "/" + y + "/" + lb + "/" + rb);
                }
                yield tr(lang,
                        "Analógico / Direcional: Mover  •  " + a + " / " + rt + ": Tocar",
                        "Stick / D-Pad: Move  •  " + a + " / " + rt + ": Tap",
                        "Stick / Cruceta: Mover  •  " + a + " / " + rt + ": Tocar",
                        "Stick / Croix: Bouger  •  " + a + " / " + rt + ": Toucher",
                        "Stick / Kreuz: Bewegen  •  " + a + " / " + rt + ": Tippen",
                        "Stick / Croce: Muovi  •  " + a + " / " + rt + ": Tocca",
                        "Páčka / Šipky: Pohyb  •  " + a + " / " + rt + ": Klepnout",
                        "Drążek / Krzyżak: Ruch  •  " + a + " / " + rt + ": Kliknij",
                        "Стик / Крестовина: Выбор  •  " + a + " / " + rt + ": Нажать",
                        "Çubuk / Yön: Hareket  •  " + a + " / " + rt + ": Dokun",
                        "Stick / D-Pad: Beweeg  •  " + a + " / " + rt + ": Tik",
                        "スティック:移動  •  " + a + "/" + rt + ":タップ",
                        "스틱: 이동  •  " + a + "/" + rt + ": 터치",
                        "摇杆: 移动  •  " + a + "/" + rt + ": 点击");
            }
            case MINIGAME_DRAG_X -> tr(lang,
                    "Analógico Esq. / Direcional: Mover Pou  •  " + lb + "/" + rb + ": Rápido",
                    "L-Stick / D-Pad: Move Pou  •  " + lb + "/" + rb + ": Fast",
                    "Stick Izq. / Cruceta: Mover Pou  •  " + lb + "/" + rb + ": Rápido",
                    "Stick G. / Croix: Déplacer Pou  •  " + lb + "/" + rb + ": Rapide",
                    "L-Stick / Kreuz: Pou bewegen  •  " + lb + "/" + rb + ": Schnell",
                    "Stick S. / Croce: Muovi Pou  •  " + lb + "/" + rb + ": Veloce",
                    "L-páčka / Šipky: Pohyb Pou  •  " + lb + "/" + rb + ": Rychle",
                    "L-drążek / Krzyżak: Ruch Pou  •  " + lb + "/" + rb + ": Szybko",
                    "Л-стик / Крестовина: Двигать Pou  •  " + lb + "/" + rb + ": Быстро",
                    "Sol Çubuk: Pou'yu Hareket Ettir  •  " + lb + "/" + rb + ": Hızlı",
                    "L-Stick: Beweeg Pou  •  " + lb + "/" + rb + ": Snel",
                    "Lスティック:移動  •  " + lb + "/" + rb + ":ダッシュ",
                    "L스틱: 이동  •  " + lb + "/" + rb + ": 빠르게",
                    "左摇杆: 移动Pou  •  " + lb + "/" + rb + ": 加速");
            case MINIGAME_AIM_RAY, MINIGAME_SLINGSHOT -> tr(lang,
                    "Analógico / Direcional: Mirar  •  " + a + " / " + rt + ": Disparar",
                    "Stick / D-Pad: Aim  •  " + a + " / " + rt + ": Shoot",
                    "Stick / Cruceta: Apuntar  •  " + a + " / " + rt + ": Disparar",
                    "Stick / Croix: Viser  •  " + a + " / " + rt + ": Tirer",
                    "Stick / Kreuz: Zielen  •  " + a + " / " + rt + ": Schießen",
                    "Stick / Croce: Mira  •  " + a + " / " + rt + ": Spara",
                    "Páčka / Šipky: Mířit  •  " + a + " / " + rt + ": Vystřelit",
                    "Drążek / Krzyżak: Celuj  •  " + a + " / " + rt + ": Strzel",
                    "Стик / Крестовина: Прицел  •  " + a + " / " + rt + ": Выстрел",
                    "Çubuk / Yön: Nişan  •  " + a + " / " + rt + ": Ateş",
                    "Stick / D-Pad: Richten  •  " + a + " / " + rt + ": Schiet",
                    "スティック:照準  •  " + a + "/" + rt + ":発射",
                    "스틱: 조준  •  " + a + "/" + rt + ": 발사",
                    "摇杆: 瞄准  •  " + a + "/" + rt + ": 发射");
            case MINIGAME_SWIPE_LANES -> tr(lang,
                    "Cima / Baixo (ou " + lb + "/" + rb + "): Trocar de Faixa",
                    "Up / Down (or " + lb + "/" + rb + "): Switch Lane",
                    "Arriba / Abajo (o " + lb + "/" + rb + "): Cambiar Carril",
                    "Haut / Bas (ou " + lb + "/" + rb + "): Changer de Voie",
                    "Hoch / Runter (oder " + lb + "/" + rb + "): Spur wechseln",
                    "Su / Giù (o " + lb + "/" + rb + "): Cambia Corsia",
                    "Nahoru / Dolů (nebo " + lb + "/" + rb + "): Změnit pruh",
                    "Góra / Dół (lub " + lb + "/" + rb + "): Zmień pas",
                    "Вверх / Вниз (или " + lb + "/" + rb + "): Смена полосы",
                    "Yukarı / Aşağı (veya " + lb + "/" + rb + "): Şerit Değiştir",
                    "Omhoog / Omlaag (of " + lb + "/" + rb + "): Baan wisselen",
                    "上下 (または" + lb + "/" + rb + "): レーン移動",
                    "위 / 아래 (또는 " + lb + "/" + rb + "): 레인 변경",
                    "上/下 (或" + lb + "/" + rb + "): 切换跑道");
            case MINIGAME_SWIPE_3WAY -> tr(lang,
                    "Cima / " + y + ": Nuvem  •  Direita / " + x + ": Árvore  •  Baixo / " + b + ": Formigueiro",
                    "Up / " + y + ": Cloud  •  Right / " + x + ": Tree  •  Down / " + b + ": Anthill",
                    "Arriba / " + y + ": Nube  •  Der. / " + x + ": Árbol  •  Abajo / " + b + ": Hormiguero",
                    "Haut / " + y + ": Nuage  •  Droite / " + x + ": Arbre  •  Bas / " + b + ": Fourmilière",
                    "Hoch / " + y + ": Wolke  •  Rechts / " + x + ": Baum  •  Runter / " + b + ": Hügel",
                    "Su / " + y + ": Nuvola  •  Destra / " + x + ": Albero  •  Giù / " + b + ": Formicaio",
                    "Nahoru / " + y + ": Mrak  •  Vpravo / " + x + ": Strom  •  Dolů / " + b + ": Mraveniště",
                    "Góra / " + y + ": Chmura  •  Prawo / " + x + ": Drzewo  •  Dół / " + b + ": Mrowisko",
                    "Вверх / " + y + ": Облако  •  Вправо / " + x + ": Дерево  •  Вниз / " + b + ": Муравейник",
                    "Yukarı / " + y + ": Bulut  •  Sağ / " + x + ": Ağaç  •  Aşağı / " + b + ": Tepe",
                    "Omhoog / " + y + ": Wolk  •  Rechts / " + x + ": Boom  •  Omlaag / " + b + ": Mier",
                    "上/" + y + ":雲  •  右/" + x + ":木  •  下/" + b + ":アリ塚",
                    "위/" + y + ":구름  •  오른쪽/" + x + ":나무  •  아래/" + b + ":개미집",
                    "上/" + y + ":云  •  右/" + x + ":树  •  下/" + b + ":蚁丘");
            case MINIGAME_VOLLEY -> tr(lang,
                    "Analógico / Direcional: Mover  •  " + a + " / " + rb + " / Cima: Pular",
                    "Stick / D-Pad: Move  •  " + a + " / " + rb + " / Up: Jump",
                    "Stick / Cruceta: Mover  •  " + a + " / " + rb + " / Arriba: Saltar",
                    "Stick / Croix: Bouger  •  " + a + " / " + rb + " / Haut: Sauter",
                    "Stick / Kreuz: Bewegen  •  " + a + " / " + rb + " / Hoch: Springen",
                    "Stick / Croce: Muovi  •  " + a + " / " + rb + " / Su: Salta",
                    "Páčka / Šipky: Pohyb  •  " + a + " / " + rb + " / Nahoru: Skok",
                    "Drążek / Krzyżak: Ruch  •  " + a + " / " + rb + " / Góra: Skok",
                    "Стик / Крестовина: Движ.  •  " + a + " / " + rb + " / Вверх: Прыжок",
                    "Çubuk / Yön: Hareket  •  " + a + " / " + rb + " / Yukarı: Zıpla",
                    "Stick / D-Pad: Beweeg  •  " + a + " / " + rb + " / Omhoog: Spring",
                    "スティック:移動  •  " + a + "/" + rb + "/上:ジャンプ",
                    "스틱: 이동  •  " + a + "/" + rb + "/위: 점프",
                    "摇杆: 移动  •  " + a + "/" + rb + "/上: 跳跃");
            case MINIGAME_TWO_HOP -> tr(lang,
                    "Esq. / " + lb + " / " + x + ": Pulo Curto  •  Dir. / " + rb + " / " + a + ": Pulo Longo",
                    "Left / " + lb + " / " + x + ": Left/1 Hop  •  Right / " + rb + " / " + a + ": Right/2 Hop",
                    "Izq. / " + lb + " / " + x + ": Salto Izq.  •  Der. / " + rb + " / " + a + ": Salto Der.",
                    "Gauche / " + lb + " / " + x + ": Saut G.  •  Droite / " + rb + " / " + a + ": Saut D.",
                    "Links / " + lb + " / " + x + ": Sprung L  •  Rechts / " + rb + " / " + a + ": Sprung R",
                    "Sin. / " + lb + " / " + x + ": Salto S.  •  Des. / " + rb + " / " + a + ": Salto D.",
                    "Vlevo / " + lb + " / " + x + ": Skok L  •  Vpravo / " + rb + " / " + a + ": Skok P",
                    "Lewo / " + lb + " / " + x + ": Skok L  •  Prawo / " + rb + " / " + a + ": Skok P",
                    "Влево / " + lb + " / " + x + ": Прыжок Л  •  Вправо / " + rb + " / " + a + ": Прыжок П",
                    "Sol / " + lb + " / " + x + ": Sol Zıpla  •  Sağ / " + rb + " / " + a + ": Sağ Zıpla",
                    "Links / " + lb + " / " + x + ": Sprong L  •  Rechts / " + rb + " / " + a + ": Sprong R",
                    "左/" + lb + "/" + x + ":小ジャンプ  •  右/" + rb + "/" + a + ":大ジャンプ",
                    "왼쪽/" + lb + "/" + x + ": 점프1  •  오른쪽/" + rb + "/" + a + ": 점프2",
                    "左/" + lb + "/" + x + ":左跳  •  右/" + rb + "/" + a + ":右跳");
            case MINIGAME_PEDAL -> tr(lang,
                    lt + " / Esq.: Freio  •  " + rt + " / " + a + " / Dir.: Acelerar",
                    lt + " / Left: Brake  •  " + rt + " / " + a + " / Right: Gas",
                    lt + " / Izq.: Freno  •  " + rt + " / " + a + " / Der.: Acelerar",
                    lt + " / Gauche: Frein  •  " + rt + " / " + a + " / Droite: Gaz",
                    lt + " / Links: Bremse  •  " + rt + " / " + a + " / Rechts: Gas",
                    lt + " / Sin.: Freno  •  " + rt + " / " + a + " / Des.: Gas",
                    lt + " / Vlevo: Brzda  •  " + rt + " / " + a + " / Vpravo: Plyn",
                    lt + " / Lewo: Hamulec  •  " + rt + " / " + a + " / Prawo: Gaz",
                    lt + " / Влево: Тормоз  •  " + rt + " / " + a + " / Вправо: Газ",
                    lt + " / Sol: Fren  •  " + rt + " / " + a + " / Sağ: Gaz",
                    lt + " / Links: Rem  •  " + rt + " / " + a + " / Rechts: Gas",
                    lt + "/左:ブレーキ  •  " + rt + "/" + a + "/右:アクセル",
                    lt + "/왼쪽: 브레이크  •  " + rt + "/" + a + "/오른쪽: 가속",
                    lt + "/左:刹车  •  " + rt + "/" + a + "/右:油门");
            case MINIGAME_HOLD_JUMP, MINIGAME_TAP_FLAP -> tr(lang,
                    a + " / " + rt + " / " + rb + " / Cima: Pular / Voar",
                    a + " / " + rt + " / " + rb + " / Up: Jump / Fly",
                    a + " / " + rt + " / " + rb + " / Arriba: Saltar / Volar",
                    a + " / " + rt + " / " + rb + " / Haut: Sauter / Voler",
                    a + " / " + rt + " / " + rb + " / Hoch: Springen / Fliegen",
                    a + " / " + rt + " / " + rb + " / Su: Salta / Vola",
                    a + " / " + rt + " / " + rb + " / Nahoru: Skok / Let",
                    a + " / " + rt + " / " + rb + " / Góra: Skok / Lot",
                    a + " / " + rt + " / " + rb + " / Вверх: Прыжок / Полёт",
                    a + " / " + rt + " / " + rb + " / Yukarı: Zıpla / Uç",
                    a + " / " + rt + " / " + rb + " / Omhoog: Spring / Vlieg",
                    a + "/" + rt + "/" + rb + "/上: ジャンプ/飛行",
                    a + "/" + rt + "/" + rb + "/위: 점프/비행",
                    a + "/" + rt + "/" + rb + "/上: 跳跃/飞行");
            case MINIGAME_TILT -> tr(lang,
                    "Analógico Esq. / Direcional: Inclinar",
                    "L-Stick / D-Pad: Tilt",
                    "Stick Izq. / Cruceta: Inclinar",
                    "Stick G. / Croix: Incliner",
                    "L-Stick / Kreuz: Neigen",
                    "Stick S. / Croce: Inclina",
                    "L-páčka / Šipky: Naklonit",
                    "L-drążek / Krzyżak: Przechyl",
                    "Л-стик / Крестовина: Наклон",
                    "Sol Çubuk / Yön: Eğ",
                    "L-Stick / D-Pad: Kantelen",
                    "Lスティック/方向: 傾ける",
                    "L스틱/방향: 기울이기",
                    "左摇杆/方向: 倾斜");
            default -> null;
        };
    }

    public static String formatOfflineReturnToast(long elapsedSeconds) {
        long hours = elapsedSeconds / 3600L;
        long mins = (elapsedSeconds % 3600L) / 60L;
        String dur = hours > 0 ? (hours + "h " + mins + "m") : (mins + " min");
        String lang = activeLang();
        return tr(lang,
                "Tempo real offline: " + dur + " — Pou atualizou enquanto você esteve fora!",
                "Offline real time: " + dur + " — Pou updated while you were away!",
                "Tiempo real offline: " + dur + " — ¡Pou se actualizó mientras no estabas!",
                "Temps réel hors ligne : " + dur + " — Pou a évolué pendant votre absence !",
                "Echtzeit offline: " + dur + " — Pou hat sich weiterentwickelt!",
                "Tempo reale offline: " + dur + " — Pou si è aggiornato!",
                "Reálný čas offline: " + dur + " — Pou se mezitím změnil!",
                "Czas offline: " + dur + " — Pou się zmienił podczas nieobecności!",
                "Время офлайн: " + dur + " — Pou обновился пока вас не было!",
                "Çevrimdışı süre: " + dur + " — Pou siz yokken güncellendi!",
                "Offline tijd: " + dur + " — Pou is bijgewerkt!",
                "オフライン経過時間: " + dur + " — Pouの状態が更新されました！",
                "오프라인 경과 시간: " + dur + " — Pou 상태가 업데이트되었어요!",
                "离线真实时间: " + dur + " — Pou状态已更新！");
    }

    public static String outsideGoalPoolHint(int subMode, boolean ps) {
        String a = ps ? "×" : "A";
        String x = ps ? "□" : "X";
        String y = ps ? "△" : "Y";
        String lb = ps ? "L1" : "LB";
        String rb = ps ? "R1" : "RB";
        String rt = ps ? "R2" : "RT";
        String lang = activeLang();
        return tr(lang,
                "Analógico: Mirar  •  " + a + "/" + rt + ": Chutar / Jogar  •  " + x + "/" + y + ": Futebol ↔ Piscina  •  " + lb + "/" + rb + ": Zonas",
                "Stick: Aim  •  " + a + "/" + rt + ": Kick / Toss  •  " + x + "/" + y + ": Goal ↔ Pool  •  " + lb + "/" + rb + ": Zones",
                "Stick: Apuntar  •  " + a + "/" + rt + ": Patear / Lanzar  •  " + x + "/" + y + ": Gol ↔ Piscina  •  " + lb + "/" + rb + ": Zonas",
                "Stick: Viser  •  " + a + "/" + rt + ": Tirer / Lancer  •  " + x + "/" + y + ": But ↔ Piscine  •  " + lb + "/" + rb + ": Zones",
                "Stick: Zielen  •  " + a + "/" + rt + ": Schießen / Werfen  •  " + x + "/" + y + ": Tor ↔ Pool  •  " + lb + "/" + rb + ": Zonen",
                "Stick: Mira  •  " + a + "/" + rt + ": Calcia / Lancia  •  " + x + "/" + y + ": Porta ↔ Piscina  •  " + lb + "/" + rb + ": Zone",
                "Páčka: Mířit  •  " + a + "/" + rt + ": Kopnout / Hodit  •  " + x + "/" + y + ": Branka ↔ Bazén  •  " + lb + "/" + rb + ": Zóny",
                "Drążek: Celuj  •  " + a + "/" + rt + ": Kopnij / Rzuć  •  " + x + "/" + y + ": Bramka ↔ Basen  •  " + lb + "/" + rb + ": Strefy",
                "Стик: Прицел  •  " + a + "/" + rt + ": Удар / Бросок  •  " + x + "/" + y + ": Ворота ↔ Бассейн  •  " + lb + "/" + rb + ": Зоны",
                "Çubuk: Nişan  •  " + a + "/" + rt + ": Şut / Atış  •  " + x + "/" + y + ": Kale ↔ Havuz  •  " + lb + "/" + rb + ": Bölgeler",
                "Stick: Richten  •  " + a + "/" + rt + ": Schieten / Gooien  •  " + x + "/" + y + ": Doel ↔ Zwembad  •  " + lb + "/" + rb + ": Zones",
                "スティック:照準  •  " + a + "/" + rt + ":シュート  •  " + x + "/" + y + ":ゴール↔プール  •  " + lb + "/" + rb + ":移動",
                "스틱: 조준  •  " + a + "/" + rt + ": 슛 / 던지기  •  " + x + "/" + y + ": 골대 ↔ 수영장  •  " + lb + "/" + rb + ": 구역",
                "摇杆: 瞄准  •  " + a + "/" + rt + ": 射门/投球  •  " + x + "/" + y + ": 球门↔泳池  •  " + lb + "/" + rb + ": 区域");
    }

    public static String outsideGardenHint(boolean ps) {
        String a = ps ? "×" : "A";
        String rt = ps ? "R2" : "RT";
        String lb = ps ? "L1" : "LB";
        String rb = ps ? "R1" : "RB";
        String lang = activeLang();
        return tr(lang,
                a + " na Nuvem: Regar Flores / Banho  •  Segure " + rt + " + Analógico: Mover Nuvem  •  " + lb + "/" + rb + ": Zonas",
                a + " on Cloud: Water Flowers / Shower  •  Hold " + rt + " + Stick: Fly Cloud  •  " + lb + "/" + rb + ": Zones",
                a + " en Nube: Regar / Ducha  •  Mantén " + rt + " + Stick: Mover Nube  •  " + lb + "/" + rb + ": Zonas",
                a + " sur Nuage: Arroser / Douche  •  Maint. " + rt + " + Stick: Déplacer Nuage  •  " + lb + "/" + rb + ": Zones",
                a + " auf Wolke: Gießen / Duschen  •  " + rt + " halten + Stick: Wolke steuern  •  " + lb + "/" + rb + ": Zonen",
                a + " su Nuvola: Annaffia / Doccia  •  Tieni " + rt + " + Stick: Muovi Nuvola  •  " + lb + "/" + rb + ": Zone",
                a + " na Mrak: Zalít / Sprcha  •  Držte " + rt + " + páčku: Pohyb mraku  •  " + lb + "/" + rb + ": Zóny",
                a + " na Chmurę: Podlej / Prysznic  •  Przytrzymaj " + rt + " + drążek: Chmura  •  " + lb + "/" + rb + ": Strefy",
                a + " на Облако: Полить / Душ  •  Зажмите " + rt + " + стик: Облако  •  " + lb + "/" + rb + ": Зоны",
                a + " Bulutta: Sula / Duş  •  " + rt + " basılı tut + çubuk: Bulutu Taşı  •  " + lb + "/" + rb + ": Bölgeler",
                a + " op Wolk: Water / Douche  •  Houd " + rt + " + stick: Beweeg Wolk  •  " + lb + "/" + rb + ": Zones",
                "雲で" + a + ": 水やり/シャワー  •  " + rt + "長押し+スティック: 雲を操作  •  " + lb + "/" + rb + ": 移動",
                "구름에서 " + a + ": 물주기/샤워  •  " + rt + " 누른 채 스틱: 구름 이동  •  " + lb + "/" + rb + ": 구역",
                "在云上按" + a + ": 浇花/淋浴  •  按住" + rt + "+摇杆: 移动云  •  " + lb + "/" + rb + ": 区域");
    }

    /** Translates desktop menu bar &amp; window strings according to Pou's active language. */
    public static String ui(String key) {
        String lang = activeLang();
        return switch (key) {
            case "window.subtitle" -> tr(lang,
                    "Widescreen • Sem Anúncios", "Widescreen • Ad-Free", "Widescreen • Sin Anuncios",
                    "Écran Large • Sans Pub", "Breitbild • Werbefrei", "Widescreen • Senza Pubblicità",
                    "Širokoúhlý • Bez reklam", "Panoramiczny • Bez reklam", "Широкий экран • Без рекламы",
                    "Geniş Ekran • Reklamsız", "Breedbeeld • Reclamevrij", "ワイド画面 • 広告なし",
                    "와이드스크린 • 광고 없음", "宽屏 • 无广告");
            case "menu.game" -> tr(lang,
                    "Jogo", "Game", "Juego", "Jeu", "Spiel", "Gioco", "Hra", "Gra", "Игра",
                    "Oyun", "Spel", "ゲーム", "게임", "游戏");
            case "menu.back" -> tr(lang,
                    "Voltar (ESC)", "Back (ESC)", "Volver (ESC)", "Retour (ESC)", "Zurück (ESC)",
                    "Indietro (ESC)", "Zpět (ESC)", "Wstecz (ESC)", "Назад (ESC)",
                    "Geri (ESC)", "Terug (ESC)", "戻る (ESC)", "뒤로 (ESC)", "返回 (ESC)");
            case "menu.openSaves" -> tr(lang,
                    "Abrir pasta de Saves...", "Open Saves Folder...", "Abrir carpeta de Guardados...",
                    "Ouvrir le dossier de sauvegardes...", "Speicherordner öffnen...", "Apri cartella salvataggi...",
                    "Otevřít složku uložení...", "Otwórz folder zapisów...", "Открыть папку сохранений...",
                    "Kayıt klasörünü aç...", "Opslagmap openen...", "セーブフォルダを開く...",
                    "저장 폴더 열기...", "打开存档文件夹...");
            case "menu.switchApk" -> tr(lang,
                    "Trocar arquivo Pou.apk...", "Switch Pou.apk file...", "Cambiar archivo Pou.apk...",
                    "Changer de fichier Pou.apk...", "Pou.apk wechseln...", "Cambia file Pou.apk...",
                    "Změnit soubor Pou.apk...", "Zmień plik Pou.apk...", "Выбрать другой Pou.apk...",
                    "Pou.apk dosyasını değiştir...", "Pou.apk wisselen...", "Pou.apk を変更...",
                    "Pou.apk 파일 변경...", "更换 Pou.apk 文件...");
            case "menu.exit" -> tr(lang,
                    "Salvar e Sair", "Save & Exit", "Guardar y Salir", "Sauvegarder et Quitter",
                    "Speichern & Beenden", "Salva ed Esci", "Uložit a ukončit", "Zapisz i wyjdź",
                    "Сохранить и выйти", "Kaydet ve Çık", "Opslaan & Afsluiten", "保存して終了",
                    "저장 후 종료", "保存并退出");
            case "menu.view" -> tr(lang,
                    "Tela", "Screen", "Pantalla", "Écran", "Bildschirm", "Schermo", "Obrazovka",
                    "Ekran", "Экран", "Ekran", "Scherm", "画面", "화면", "画面");
            case "menu.fullscreen" -> tr(lang,
                    "Tela Cheia (F11)", "Fullscreen (F11)", "Pantalla Completa (F11)", "Plein écran (F11)",
                    "Vollbild (F11)", "Schermo Intero (F11)", "Celá obrazovka (F11)", "Pełny ekran (F11)",
                    "Полный экран (F11)", "Tam Ekran (F11)", "Volledig scherm (F11)", "フルスクリーン (F11)",
                    "전체 화면 (F11)", "全屏 (F11)");
            case "menu.cycleMode" -> tr(lang,
                    "Alternar Modo de Tela (F10)", "Cycle Screen Mode (F10)", "Cambiar Modo de Pantalla (F10)",
                    "Changer mode d'écran (F10)", "Bildschirmmodus wechseln (F10)", "Cambia modalità schermo (F10)",
                    "Přepnout režim obrazovky (F10)", "Przełącz tryb ekranu (F10)", "Сменить режим экрана (F10)",
                    "Ekran Modunu Değiştir (F10)", "Schermmodus wisselen (F10)", "画面モード切替 (F10)",
                    "화면 모드 전환 (F10)", "切换画面模式 (F10)");
            case "menu.fpsOsd" -> tr(lang,
                    "Mostrar Contador FPS / TPS (F3)", "Show FPS / TPS Counter (F3)", "Mostrar Contador FPS / TPS (F3)",
                    "Afficher le compteur FPS / TPS (F3)", "FPS / TPS anzeigen (F3)", "Mostra FPS / TPS (F3)",
                    "Zobrazit FPS / TPS (F3)", "Pokaż licznik FPS / TPS (F3)", "Показать FPS / TPS (F3)",
                    "FPS / TPS Göster (F3)", "FPS / TPS tonen (F3)", "FPS / TPS 表示 (F3)",
                    "FPS / TPS 표시 (F3)", "显示 FPS / TPS (F3)");
            case "menu.controls" -> tr(lang,
                    "Controles", "Controls", "Controles", "Contrôles", "Steuerung", "Controlli",
                    "Ovládání", "Sterowanie", "Управление", "Kontroller", "Besturing", "操作", "조작", "控制");
            case "menu.noController" -> tr(lang,
                    "Nenhum controle conectado (Plug & Play)", "No controller connected (Plug & Play)",
                    "Ningún mando conectado (Plug & Play)", "Aucune manette connectée (Plug & Play)",
                    "Kein Controller verbunden (Plug & Play)", "Nessun controller connesso (Plug & Play)",
                    "Žádný ovladač nepřipojen (Plug & Play)", "Brak kontrolera (Plug & Play)",
                    "Геймпад не подключён (Plug & Play)", "Kontrolcü bağlı değil (Tak & Çalıştır)",
                    "Geen controller verbonden (Plug & Play)", "コントローラー未接続 (Plug & Play)",
                    "컨트롤러 연결 안 됨 (플러그 앤 플레이)", "未连接手柄 (即插即用)");
            case "menu.connectedPrefix" -> tr(lang,
                    "Conectado", "Connected", "Conectado", "Connecté", "Verbunden", "Connesso",
                    "Připojeno", "Połączono", "Подключён", "Bağlı", "Verbonden", "接続済み", "연결됨", "已连接");
            case "menu.controlsHelp" -> tr(lang,
                    "Ver Controles (Teclado, Mouse e Controle) (F1)", "View Controls (Keyboard, Mouse & Gamepad) (F1)",
                    "Ver Controles (Teclado, Ratón y Mando) (F1)", "Voir les contrôles (F1)",
                    "Steuerung anzeigen (F1)", "Mostra controlli (F1)", "Zobrazit ovládání (F1)",
                    "Pokaż sterowanie (F1)", "Показать управление (F1)", "Kontrolleri Gör (F1)",
                    "Besturing tonen (F1)", "操作一覧を見る (F1)", "조작법 보기 (F1)", "查看操作说明 (F1)");
            case "menu.language" -> tr(lang,
                    "Idioma", "Language", "Idioma", "Langue", "Sprache", "Lingua", "Jazyk",
                    "Język", "Язык", "Dil", "Taal", "言語", "언어", "语言");
            case "menu.langSystem" -> tr(lang,
                    "Padrão do Sistema", "System Default", "Predeterminado", "Par défaut",
                    "Systemstandard", "Predefinito", "Výchozí systém", "Domyślny", "Системный",
                    "Sistem Varsayılanı", "Systeemstandaard", "システム既定", "시스템 기본값", "系统默认");
            case "menu.cheats" -> tr(lang,
                    "Cheats", "Cheats", "Trucos", "Triche", "Cheats", "Trucchi", "Cheaty",
                    "Kody", "Читы", "Hileler", "Cheats", "チート", "치트", "作弊");
            case "menu.achievements" -> tr(lang,
                    "Conquistas (270)...", "Achievements (270)...", "Logros (270)...", "Succès (270)...",
                    "Erfolge (270)...", "Obiettivi (270)...", "Úspěchy (270)...", "Osiągnięcia (270)...",
                    "Достижения (270)...", "Başarımlar (270)...", "Prestaties (270)...", "実績 (270)...",
                    "업적 (270)...", "成就 (270)...");
            case "menu.achievementsTitle" -> tr(lang,
                    "Conquistas — Pou PC", "Achievements — Pou PC", "Logros — Pou PC", "Succès — Pou PC",
                    "Erfolge — Pou PC", "Obiettivi — Pou PC", "Úspěchy — Pou PC", "Osiągnięcia — Pou PC",
                    "Достижения — Pou PC", "Başarımlar — Pou PC", "Prestaties — Pou PC", "実績 — Pou PC",
                    "업적 — Pou PC", "成就 — Pou PC");
            case "cheat.addCoins1k" -> tr(lang,
                    "+1.000 Moedas", "+1,000 Coins", "+1.000 Monedas", "+1 000 Pièces", "+1.000 Münzen",
                    "+1.000 Monete", "+1 000 mincí", "+1 000 monet", "+1 000 монет", "+1.000 Altın",
                    "+1.000 Munten", "+1,000 コイン", "+1,000 코인", "+1,000 金币");
            case "cheat.addCoins10k" -> tr(lang,
                    "+10.000 Moedas", "+10,000 Coins", "+10.000 Monedas", "+10 000 Pièces", "+10.000 Münzen",
                    "+10.000 Monete", "+10 000 mincí", "+10 000 monet", "+10 000 монет", "+10.000 Altın",
                    "+10.000 Munten", "+10,000 コイン", "+10,000 코인", "+10,000 金币");
            case "cheat.addCoins100k" -> tr(lang,
                    "+100.000 Moedas", "+100,000 Coins", "+100.000 Monedas", "+100 000 Pièces", "+100.000 Münzen",
                    "+100.000 Monete", "+100 000 mincí", "+100 000 monet", "+100 000 монет", "+100.000 Altın",
                    "+100.000 Munten", "+100,000 コイン", "+100,000 코인", "+100,000 金币");
            case "cheat.setCoins" -> tr(lang,
                    "Definir Moedas...", "Set Exact Coins...", "Definir Monedas...", "Définir Pièces...",
                    "Münzen festlegen...", "Imposta Monete...", "Nastavit mince...", "Ustaw monety...",
                    "Установить монеты...", "Altın Belirle...", "Munten instellen...", "コイン数を指定...",
                    "코인 설정...", "设置金币数...");
            case "cheat.setCoinsPrompt" -> tr(lang,
                    "Digite a quantidade de moedas desejada (0 a 99.999.999):",
                    "Enter desired coin balance (0 to 99,999,999):",
                    "Ingresa la cantidad de monedas (0 a 99.999.999):",
                    "Entrez le nombre de pièces (0 à 99 999 999) :",
                    "Gewünschte Münzzahl eingeben (0 bis 99.999.999):",
                    "Inserisci la quantità di monete (0 a 99.999.999):",
                    "Zadejte požadovaný počet mincí (0 až 99 999 999):",
                    "Podaj liczbę monet (0 do 99 999 999):",
                    "Введите количество монет (0 до 99 999 999):",
                    "İstediğiniz altın miktarını girin (0 - 99.999.999):",
                    "Voer het gewenste aantal munten in (0 t/m 99.999.999):",
                    "希望のコイン数を入力 (0〜99,999,999):",
                    "원하는 코인 수를 입력하세요 (0 ~ 99,999,999):",
                    "输入想要的金币数量 (0 至 99,999,999):");
            case "cheat.infiniteCoins" -> tr(lang,
                    "Moedas Infinitas (sempre 999.999)", "Infinite Coins (always 999,999)",
                    "Monedas Infinitas (siempre 999.999)", "Pièces Infinies (toujours 999 999)",
                    "Unendlich Münzen (immer 999.999)", "Monete Infinite (sempre 999.999)",
                    "Nekonečno mincí (vždy 999 999)", "Nieskończone monety (zawsze 999 999)",
                    "Бесконечные монеты (всегда 999 999)", "Sınırsız Altın (her zaman 999.999)",
                    "Oneindig Munten (altijd 999.999)", "コイン無限 (常に999,999)",
                    "무한 코인 (항상 999,999)", "无限金币 (始终 999,999)");
            case "cheat.maxAllStats" -> tr(lang,
                    "Encher Tudo 100% (Fome, Saúde, Diversão, Energia + Limpar)",
                    "Max All Stats 100% (Food, Health, Fun, Energy + Clean)",
                    "Llenar Todo 100% (Comida, Salud, Diversión, Energía + Limpiar)",
                    "Tout à 100% (Faim, Santé, Joie, Énergie + Propre)",
                    "Alle Werte 100% (Essen, Gesundheit, Spaß, Energie + Sauber)",
                    "Tutto al 100% (Fame, Salute, Divertimento, Energia + Pulizia)",
                    "Vše na 100 % (Jídlo, Zdraví, Zábava, Energie + Úklid)",
                    "Wszystko na 100% (Głód, Zdrowie, Zabawa, Energia + Czystość)",
                    "Всё на 100% (Сытость, Здоровье, Веселье, Энергия + Чистота)",
                    "Her Şeyi %100 Doldur (Açlık, Sağlık, Eğlence, Enerji + Temizlik)",
                    "Alles 100% (Honger, Gezondheid, Plezier, Energie + Schoon)",
                    "全ステータス100% + 治療 & 掃除", "모든 상태 100% + 치료 & 청소", "全状态100% + 治愈与清洁");
            case "cheat.infiniteStats" -> tr(lang,
                    "Status Sempre no Máximo (Sem Fome/Sono/Sujeira)",
                    "Keep All Stats Maxed (No Hunger/Sleep/Dirt)",
                    "Mantener Todo al Máximo (Sin Hambre/Sueño/Suciedad)",
                    "Garder tout au max (Sans Faim/Sommeil/Saleté)",
                    "Werte immer auf 100% (Kein Hunger/Schlaf/Schmutz)",
                    "Mantieni tutto al 100% (Senza Fame/Sonno/Sporco)",
                    "Vždy vše na 100 % (Bez hladu/spánku/špíny)",
                    "Zawsze wszystko na 100% (Bez głodu/snu/brudu)",
                    "Всегда 100% (Без голода/сна/грязи)",
                    "Durumları Hep %100 Tut (Açlık/Uyku/Kir Yok)",
                    "Altijd 100% (Geen Honger/Slaap/Vuil)",
                    "全ステータス常にMAX (空腹/眠気/汚れなし)",
                    "모든 상태 항상 최대 유지", "始终保持满状态 (无饥饿/困倦/脏污)");
            case "cheat.cleanPoops" -> tr(lang,
                    "Limpar Cocôs e Sujeira", "Clean All Poops & Dirt", "Limpiar Cacas y Suciedad",
                    "Nettoyer Cacas & Saleté", "Kot & Schmutz entfernen", "Pulisci Cacche e Sporco",
                    "Uklidit bobky a špínu", "Posprzątaj kupy i brud", "Убрать все какашки и грязь",
                    "Tüm Kaka ve Kiri Temizle", "Poep & Vuil opruimen", "うんち＆汚れを全部掃除",
                    "모든 똥과 먼지 청소", "清理所有便便和污渍");
            case "cheat.waterGarden" -> tr(lang,
                    "Regar Flores do Jardim", "Water Garden Flowers", "Regar Flores del Jardín",
                    "Arroser les Fleurs du Jardin", "Gartenblumen gießen", "Annaffia Fiori del Giardino",
                    "Zalít květiny na zahradě", "Podlej kwiaty w ogrodzie", "Полить цветы в саду",
                    "Bahçe Çiçeklerini Sula", "Tuinbloemen water geven", "庭の花に水やり",
                    "정원 꽃 물주기", "给花园花朵浇水");
            case "cheat.levelUp1" -> tr(lang,
                    "Subir +1 Nível", "Level Up +1", "Subir +1 Nivel", "Niveau +1", "Level +1",
                    "Livello +1", "Úroveň +1", "Poziom +1", "Уровень +1", "Seviye +1",
                    "Level +1", "レベル +1", "레벨 +1", "升级 +1");
            case "cheat.levelUp10" -> tr(lang,
                    "Subir +10 Níveis", "Level Up +10", "Subir +10 Niveles", "Niveau +10", "Level +10",
                    "Livello +10", "Úroveň +10", "Poziom +10", "Уровень +10", "Seviye +10",
                    "Level +10", "レベル +10", "레벨 +10", "升级 +10");
            case "cheat.maxLevel" -> tr(lang,
                    "Nível Máximo (270)", "Max Level (270)", "Nivel Máximo (270)", "Niveau Max (270)",
                    "Max. Level (270)", "Livello Massimo (270)", "Max. úroveň (270)", "Maks. poziom (270)",
                    "Макс. уровень (270)", "Maks. Seviye (270)", "Max Level (270)", "最大レベル (270)",
                    "최대 레벨 (270)", "满级 (270)");
            case "cheat.makeBaby" -> tr(lang,
                    "Tamanho: Pou Bebê", "Size: Baby Pou", "Tamaño: Pou Bebé", "Taille : Pou Bébé",
                    "Größe: Baby-Pou", "Taglia: Pou Bebè", "Velikost: Miminko Pou", "Rozmiar: Mały Pou",
                    "Размер: Малыш Поу", "Boyut: Bebek Pou", "Grootte: Baby Pou", "サイズ: 赤ちゃんPou",
                    "크기: 아기 포우", "体型: 宝宝 Pou");
            case "cheat.makeAdult" -> tr(lang,
                    "Tamanho: Pou Adulto", "Size: Adult Pou", "Tamaño: Pou Adulto", "Taille : Pou Adulte",
                    "Größe: Erwachsener Pou", "Taglia: Pou Adulto", "Velikost: Dospělý Pou", "Rozmiar: Dorosły Pou",
                    "Размер: Взрослый Поу", "Boyut: Yetişkin Pou", "Grootte: Volwassen Pou", "サイズ: 大人Pou",
                    "크기: 어른 포우", "体型: 成年 Pou");
            case "cheat.burnFat" -> tr(lang,
                    "Queimar Gordura (Emagrecer)", "Fat Burner (Slim Pou)", "Quemar Grasa (Adelgazar)",
                    "Brûleur de Graisse", "Fettverbrenner", "Brucia Grassi", "Spalovač tuků",
                    "Spalacz tłuszczu", "Сжечь жир", "Yağ Yakıcı", "Vetverbrander", "脂肪燃焼",
                    "다이어트 (지방 연소)", "燃烧脂肪 (变瘦)");
            case "cheat.unlockAllShop" -> tr(lang,
                    "Desbloquear TODOS os Itens da Loja", "Unlock ALL Shop Items",
                    "Desbloquear TODOS los Artículos de la Tienda", "Débloquer TOUS les Articles",
                    "ALLE Shop-Artikel freischalten", "Sblocca TUTTI gli Oggetti del Negozio",
                    "Odemknout VŠECHNY předměty v obchodě", "Odblokuj WSZYSTKIE przedmioty",
                    "Разблокировать ВСЕ товары в магазине", "TÜM Mağaza Eşyalarının Kilidini Aç",
                    "ALLE Winkelitems ontgrendelen", "ショップ全アイテム解放",
                    "상점 모든 아이템 잠금 해제", "解锁商店所有物品");
            case "cheat.addAllPotions" -> tr(lang,
                    "+99 de Todas as Poções (Laboratório)", "+99 of All Potions (Lab)",
                    "+99 de Todas las Pociones (Laboratorio)", "+99 de Toutes les Potions (Labo)",
                    "+99 von allen Tränken (Labor)", "+99 di Tutte le Pozioni (Lab)",
                    "+99 všech lektvarů (Laboratoř)", "+99 wszystkich mikstur (Lab)",
                    "+99 всех зелий (Лаборатория)", "+99 Tüm İksirler (Laboratuvar)",
                    "+99 van Alle Drankjes (Lab)", "全ポーション +99 (ラボ)",
                    "모든 물약 +99 (실험실)", "全药水 +99 (实验室)");
            case "cheat.addAllFoods" -> tr(lang,
                    "+99 de Todas as Comidas (Geladeira)", "+99 of All Foods (Fridge)",
                    "+99 de Todas las Comidas (Nevera)", "+99 de Tous les Aliments (Frigo)",
                    "+99 von allen Speisen (Kühlschrank)", "+99 di Tutti i Cibi (Frigo)",
                    "+99 všech jídel (Lednice)", "+99 wszystkich potraw (Lodówka)",
                    "+99 всей еды (Холодильник)", "+99 Tüm Yiyecekler (Buzdolabı)",
                    "+99 van Al het Eten (Koelkast)", "全食べ物 +99 (冷蔵庫)",
                    "모든 음식 +99 (냉장고)", "全食物 +99 (冰箱)");
            case "cheat.unlockAchievements" -> tr(lang,
                    "Desbloquear Todas as Conquistas", "Unlock All Achievements",
                    "Desbloquear Todos los Logros", "Débloquer Tous les Succès",
                    "Alle Erfolge freischalten", "Sblocca Tutti gli Obiettivi",
                    "Odemknout všechny úspěchy", "Odblokuj wszystkie osiągnięcia",
                    "Разблокировать все достижения", "Tüm Başarımları Aç",
                    "Alle Prestaties ontgrendelen", "全実績を解除", "모든 업적 잠금 해제", "解锁所有成就");
            default -> key;
        };
    }

    private static String tr(
            String lang,
            String pt, String en, String es, String fr, String de,
            String it, String cs, String pl, String ru, String trStr,
            String nl, String ja, String ko, String zh) {
        return switch (lang) {
            case "pt" -> pt;
            case "es" -> es;
            case "fr" -> fr;
            case "de" -> de;
            case "it" -> it;
            case "cs", "sk" -> cs;
            case "pl" -> pl;
            case "ru", "uk" -> ru;
            case "tr" -> trStr;
            case "nl" -> nl;
            case "ja" -> ja;
            case "ko" -> ko;
            case "zh" -> zh;
            default -> en;
        };
    }
}
