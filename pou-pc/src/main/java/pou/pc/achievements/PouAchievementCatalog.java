package pou.pc.achievements;

import pou.pc.input.ConsoleUiLocale;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Complete achievement and leaderboard catalog for Pou PC ({@code pou-port}), combining:
 * <ul>
 *   <li>All <strong>212 native Pou achievements</strong> ({@code q2}/{@code l2}, IDs {@code 101..807})
 *       covering Care, Garden, Food Mastery, and 28 Minigames.</li>
 *   <li><strong>58 extended PC Recomp achievements</strong> covering Level &amp; Growth, Wardrobe/Outfits,
 *       Hats/Accessories, Pets, Cars/Skateboards, Home Customization, Economy/Coins, Poop/Petting/Potions,
 *       Sudoku, Beach Volley, Tic Tac Pou, Four Pous, Arcade Explorer, and Platinum Mastery.</li>
 *   <li><strong>10 Recomp Launcher Leaderboards</strong> (Pou Level, top arcade high scores, Goal streak,
 *       and Sudoku Hard fastest time).</li>
 * </ul>
 *
 * <p>Generates {@code docs/recomp-achievements.json} directly so runtime events and Recomp Launcher
 * definitions are guaranteed 100% in sync.</p>
 */
public final class PouAchievementCatalog {

    public static final String GAME_ID = "pou-port";
    public static final String PORT_VERSION = "1.0.0";

    public enum Category {
        LEVEL("Nível & Crescimento", "Level & Growth"),
        CARE("Cuidados & Jardim", "Care & Garden"),
        FOOD("Gastronomia", "Food Mastery"),
        WARDROBE("Guarda-Roupa, Pets & Casa", "Wardrobe, Pets & Home"),
        ECONOMY("Economia & Moedas", "Economy & Coins"),
        MINIGAMES("Minigames", "Minigames"),
        MASTERY("Maestria", "Mastery");

        private final String labelPt;
        private final String labelEn;

        Category(String labelPt, String labelEn) {
            this.labelPt = labelPt;
            this.labelEn = labelEn;
        }

        public String label() {
            return "pt".equals(ConsoleUiLocale.activeLang()) ? labelPt : labelEn;
        }
    }

    public record AchievementDef(
            int id,
            String event,
            Category category,
            int points,
            String type,       // null, "progression", or "win"
            boolean bonus,
            int nativeL2Id,    // >0 if backed directly by Pou's native l2 achievement ID
            String titleEn,
            String titlePt,
            String descEn,
            String descPt
    ) {
        public String localizedTitle() {
            return "pt".equals(ConsoleUiLocale.activeLang()) ? titlePt : titleEn;
        }

        public String localizedDesc() {
            return "pt".equals(ConsoleUiLocale.activeLang()) ? descPt : descEn;
        }
    }

    public record LeaderboardDef(
            int id,
            String title,
            String description,
            String format,
            boolean lowerIsBetter,
            int gameId // 0 = Pou Level, >0 = s41 game ID (28 = Sudoku Hard best time)
    ) {
    }

    private static final List<AchievementDef> ALL;
    private static final Map<String, AchievementDef> BY_EVENT;
    private static final Map<Integer, AchievementDef> BY_NATIVE_L2;
    private static final List<LeaderboardDef> LEADERBOARDS;

    static {
        List<AchievementDef> list = new ArrayList<>(280);
        int[] nextId = { 1 };

        // =====================================================================
        // 1. LEVEL & GROWTH (11 achievements)
        // =====================================================================
        add(list, nextId, "grow_kid", Category.LEVEL, 10, "progression", false, 0,
                "Growing Up", "Crescendo",
                "Grow Pou into a Kid.", "Faça o Pou crescer até a fase Criança.");
        add(list, nextId, "grow_adult", Category.LEVEL, 15, "progression", false, 0,
                "All Grown Up", "Pou Adulto",
                "Grow Pou into an Adult.", "Faça o Pou crescer até a fase Adulto.");
        int[][] levelMilestones = {
                { 5, 5 }, { 10, 10 }, { 20, 10 }, { 30, 15 }, { 50, 20 },
                { 75, 25 }, { 100, 30 }, { 150, 40 }, { 270, 50 }
        };
        for (int[] m : levelMilestones) {
            int lvl = m[0];
            int pts = m[1];
            boolean isMax = (lvl == 270);
            add(list, nextId, isMax ? "level_max" : ("level_" + lvl), Category.LEVEL, pts,
                    isMax ? "win" : "progression", false, 0,
                    isMax ? "Maximum Pou (Lv. 270)" : ("Level " + lvl),
                    isMax ? "Pou no Máximo (Nível 270)" : ("Nível " + lvl),
                    "Reach Level " + lvl + ".", "Alcance o Nível " + lvl + ".");
        }

        // =====================================================================
        // 2. CARE & GARDEN (35 native l2 + 6 extended = 41 achievements)
        // =====================================================================
        addCareTier(list, nextId, "eat", 101, new int[] { 1, 50, 100, 250, 500, 1000, 5000 },
                "First Bite", "Primeira Mordida", "Gourmet", "Comilão",
                "Feed Pou for the first time.", "Alimente o Pou pela primeira vez.",
                "Feed Pou # times.", "Alimente o Pou # vezes.");
        addCareTier(list, nextId, "clean", 201, new int[] { 1, 10, 50, 100, 500, 1000, 5000 },
                "Squeaky Clean", "Bem Limpinho", "Bubble Master", "Mestre do Banho",
                "Clean Pou for the first time.", "Dê banho no Pou pela primeira vez.",
                "Clean Pou # times.", "Dê banho no Pou # vezes.");
        addCareTier(list, nextId, "heal", 301, new int[] { 1, 10, 50, 100, 500, 1000, 5000 },
                "First Aid", "Primeiros Socorros", "Pou Doctor", "Médico do Pou",
                "Heal Pou for the first time.", "Cure o Pou pela primeira vez.",
                "Heal Pou # times.", "Cure o Pou # vezes.");
        addCareTier(list, nextId, "energize", 401, new int[] { 1, 10, 50, 100, 500, 1000, 5000 },
                "Recharged", "Recarregado", "Full Energy", "Energia Total",
                "Energize Pou for the first time.", "Recarregue a energia do Pou pela primeira vez.",
                "Energize Pou # times.", "Recarregue a energia do Pou # vezes.");
        addCareTier(list, nextId, "flowers", 801, new int[] { 1, 10, 50, 100, 500, 1000, 5000 },
                "Green Thumb", "Mão Verde", "Master Gardener", "Mestre Jardineiro",
                "Water the garden flowers for the first time.", "Regue as flores do jardim pela primeira vez.",
                "Water the garden flowers # times.", "Regue as flores do jardim # vezes.");

        // Extended Care
        add(list, nextId, "clean_poop_1", Category.CARE, 5, "progression", false, 0,
                "Duty Calls", "Hora da Limpeza",
                "Clean up Pou's poop for the first time.", "Limpe o cocô do Pou pela primeira vez.");
        add(list, nextId, "clean_poop_25", Category.CARE, 10, null, false, 0,
                "Spotless Bathroom", "Banheiro Impecável",
                "Clean up 25 poops.", "Limpe 25 cocôs do Pou.");
        add(list, nextId, "clean_poop_100", Category.CARE, 20, null, false, 0,
                "Sanitation Hero", "Herói da Limpeza",
                "Clean up 100 poops.", "Limpe 100 cocôs do Pou.");
        add(list, nextId, "pet_pou_50", Category.CARE, 10, null, false, 0,
                "Best Friends", "Melhores Amigos",
                "Earn 50 coins by petting and tickling Pou.", "Ganhe 50 moedas fazendo carinho no Pou.");
        add(list, nextId, "potion_master", Category.CARE, 15, null, false, 0,
                "Alchemist", "Alquimista",
                "Use 25 potions from the Lab.", "Use 25 poções do Laboratório.");
        add(list, nextId, "perfect_care", Category.CARE, 10, null, false, 0,
                "Happy & Healthy", "Feliz e Saudável",
                "Reach 100% in Food, Health, Fun, and Energy at the same time.",
                "Deixe Comida, Saúde, Diversão e Energia em 100% ao mesmo tempo.");

        // =====================================================================
        // 3. FOOD MASTERY (All 36 native l2 food achievements: 111..193)
        // =====================================================================
        addFoodTier(list, nextId, "eat_all", 111, "Every Food", "Todas as Comidas",
                "Eat each food once.", "Coma cada comida pelo menos 1 vez.",
                "Eat each food # times.", "Coma cada comida # vezes.");
        Object[][] foodCats = {
                { "fruits", 121, "Fruits", "Frutas" },
                { "vegetables", 126, "Vegetables", "Vegetais" },
                { "fast_food", 131, "Fast Food", "Fast Food" },
                { "sushi", 141, "Sushi", "Sushi" },
                { "sea_food", 146, "Seafood", "Frutos do Mar" },
                { "drinks", 151, "Drinks", "Bebidas" },
                { "breakfast", 161, "Breakfast", "Café da Manhã" },
                { "candy", 171, "Candy", "Doces" },
                { "desserts", 176, "Desserts", "Sobremesas" },
                { "snacks", 181, "Snacks", "Salgadinhos" },
                { "soups", 191, "Soups", "Sopas" }
        };
        for (Object[] fc : foodCats) {
            String key = (String) fc[0];
            int baseId = (Integer) fc[1];
            String en = (String) fc[2];
            String pt = (String) fc[3];
            boolean drink = "drinks".equals(key);
            addFoodTier(list, nextId, "food_" + key, baseId, en, pt,
                    (drink ? "Drink" : "Eat") + " each kind of " + en + " once.",
                    (drink ? "Beba" : "Coma") + " cada tipo de " + pt + " 1 vez.",
                    (drink ? "Drink" : "Eat") + " each kind of " + en + " # times.",
                    (drink ? "Beba" : "Coma") + " cada tipo de " + pt + " # vezes.");
        }

        // =====================================================================
        // 4. WARDROBE, PETS, GARAGE & HOME (24 extended achievements)
        // =====================================================================
        add(list, nextId, "first_outfit", Category.WARDROBE, 5, "progression", false, 0,
                "Dressed to Impress", "Roupa Nova",
                "Own your first Outfit.", "Compre sua primeira Roupa no guarda-roupa.");
        add(list, nextId, "wardrobe_5", Category.WARDROBE, 10, null, false, 0,
                "Trendsetter", "Estiloso",
                "Own 5 Outfits.", "Tenha 5 Roupas no guarda-roupa.");
        add(list, nextId, "wardrobe_15", Category.WARDROBE, 25, null, false, 0,
                "Fashion Icon", "Ícone da Moda",
                "Own 15 Outfits.", "Tenha 15 Roupas no guarda-roupa.");
        add(list, nextId, "hat_collector_1", Category.WARDROBE, 5, null, false, 0,
                "Hats Off", "Chapéu Novo",
                "Own your first Hat.", "Compre seu primeiro Chapéu.");
        add(list, nextId, "hat_collector_5", Category.WARDROBE, 15, null, false, 0,
                "Mad Hatter", "Colecionador de Chapéus",
                "Own 5 Hats.", "Tenha 5 Chapéus.");
        add(list, nextId, "glasses_style", Category.WARDROBE, 5, null, false, 0,
                "Looking Sharp", "De Óculos",
                "Own a pair of Glasses.", "Compre um par de Óculos.");
        add(list, nextId, "shoes_style", Category.WARDROBE, 5, null, false, 0,
                "Fresh Kicks", "Tênis Novo",
                "Own a pair of Shoes.", "Compre um par de Sapatos.");
        add(list, nextId, "wig_style", Category.WARDROBE, 5, null, false, 0,
                "New Haircut", "Visual Novo",
                "Own a Wig.", "Compre uma Peruca.");
        add(list, nextId, "mask_style", Category.WARDROBE, 5, null, false, 0,
                "Masquerade", "Mascarado",
                "Own a Mask.", "Compre uma Máscara.");
        add(list, nextId, "neckwear_style", Category.WARDROBE, 5, null, false, 0,
                "Fancy Collar", "Elegante",
                "Own a Necklace or Tie.", "Compre um Colar ou Gravata.");
        add(list, nextId, "body_color_3", Category.WARDROBE, 10, null, false, 0,
                "Colorful Pou", "Pou Colorido",
                "Own 3 Body Colors.", "Tenha 3 Cores de Corpo diferentes.");
        add(list, nextId, "eye_color_3", Category.WARDROBE, 10, null, false, 0,
                "Bright Eyes", "Olhos Brilhantes",
                "Own 3 Eye Colors.", "Tenha 3 Cores de Olhos diferentes.");
        add(list, nextId, "sticker_collector", Category.WARDROBE, 10, null, false, 0,
                "Sticker Fan", "Colecionador de Adesivos",
                "Own 3 Stickers.", "Tenha 3 Adesivos.");
        add(list, nextId, "full_fashionista", Category.WARDROBE, 30, null, false, 0,
                "Ultimate Fashionista", "Guarda-Roupa Completo",
                "Own 25+ combined wardrobe items (outfits, hats, glasses, shoes, wigs, masks, neckwear).",
                "Tenha 25+ itens de guarda-roupa combinados (roupas, chapéus, óculos, sapatos, perucas, máscaras e colares).");

        // Pets, Garage & Home
        add(list, nextId, "first_pet", Category.WARDROBE, 10, "progression", false, 0,
                "Furry Friend", "Primeiro Pet",
                "Adopt your first Pet outside.", "Adote seu primeiro Pet no quintal.");
        add(list, nextId, "pet_lover", Category.WARDROBE, 15, null, false, 0,
                "Pet Lover", "Amante dos Animais",
                "Own 3 different Pets.", "Tenha 3 Pets diferentes.");
        add(list, nextId, "all_pets", Category.WARDROBE, 30, null, false, 0,
                "Full Menagerie", "Todos os Pets",
                "Own all 6 Pets (Hamster, Rabbit, Pig, Monkey, Cat, Dog).",
                "Tenha todos os 6 Pets (Hamster, Coelho, Porco, Macaco, Gato e Cachorro).");
        add(list, nextId, "first_car", Category.WARDROBE, 10, "progression", false, 0,
                "First Wheels", "Primeiro Carro",
                "Own a Car in the Garage.", "Compre um Carro na Garagem.");
        add(list, nextId, "garage_collector", Category.WARDROBE, 25, null, false, 0,
                "Dream Garage", "Garagem dos Sonhos",
                "Own all 4 Car models.", "Tenha todos os 4 modelos de Carro.");
        add(list, nextId, "first_skateboard", Category.WARDROBE, 10, null, false, 0,
                "Skater Pou", "Pou Skatista",
                "Own a Skateboard Deck in the Garage.", "Compre um Skate na Garagem.");
        add(list, nextId, "home_decorator_5", Category.WARDROBE, 10, null, false, 0,
                "Interior Designer", "Decorador",
                "Own 5 Wallpapers.", "Tenha 5 Papéis de Parede.");
        add(list, nextId, "home_decorator_15", Category.WARDROBE, 20, null, false, 0,
                "Home Makeover", "Reforma Completa",
                "Own 15 Wallpapers.", "Tenha 15 Papéis de Parede.");
        add(list, nextId, "outside_scenes_3", Category.WARDROBE, 15, null, false, 0,
                "World Traveler", "Viajante",
                "Own 3 Outside Scenes.", "Tenha 3 Cenários Externos.");
        add(list, nextId, "ball_collector", Category.WARDROBE, 10, null, false, 0,
                "Sports Fan", "Fã de Esportes",
                "Own 3 Balls.", "Tenha 3 Bolas.");

        // =====================================================================
        // 5. ECONOMY & COINS (6 extended achievements)
        // =====================================================================
        add(list, nextId, "coins_1k", Category.ECONOMY, 5, "progression", false, 0,
                "Pocket Change", "Primeiras Economias",
                "Hold 1,000 coins at once.", "Acumule 1.000 moedas ao mesmo tempo.");
        add(list, nextId, "coins_10k", Category.ECONOMY, 15, null, false, 0,
                "Pou Banker", "Cofre Cheio",
                "Hold 10,000 coins at once.", "Acumule 10.000 moedas ao mesmo tempo.");
        add(list, nextId, "coins_50k", Category.ECONOMY, 25, null, false, 0,
                "Treasure Hoarder", "Caçador de Tesouros",
                "Hold 50,000 coins at once.", "Acumule 50.000 moedas ao mesmo tempo.");
        add(list, nextId, "coins_100k", Category.ECONOMY, 40, null, false, 0,
                "Pou Tycoon", "Magnata do Pou",
                "Hold 100,000 coins at once.", "Acumule 100.000 moedas ao mesmo tempo.");
        add(list, nextId, "big_spender_5k", Category.ECONOMY, 15, null, false, 0,
                "Shopping Spree", "Dia de Compras",
                "Spend 5,000 coins in the Shop.", "Gaste 5.000 moedas na Loja.");
        add(list, nextId, "minigame_earner_5k", Category.ECONOMY, 20, null, false, 0,
                "Arcade Pro", "Profissional do Fliperama",
                "Earn 5,000 total coins from Minigames.", "Ganhe 5.000 moedas no total jogando Minigames.");

        // =====================================================================
        // 6. MINIGAMES — ALL 141 NATIVE l2 ACHIEVEMENTS (511..785)
        // =====================================================================
        addGameTiers(list, nextId, "food_drop", "Food Drop", 511, new int[] { 50, 100, 250, 500, 1000 },
                "Eat # foods in Food Drop.", "Coma # comidas no Food Drop.");
        addGameTiers(list, nextId, "sky_jump", "Sky Jump", 521, new int[] { 50, 100, 250, 500, 1000, 2000 },
                "Reach # meters in Sky Jump.", "Alcance # metros no Sky Jump.");
        addGameTiers(list, nextId, "color_match", "Color Match", 531, new int[] { 150, 450, 750, 1500, 3000 },
                "Score # points in Color Match.", "Faça # pontos no Color Match.");
        addGameTiers(list, nextId, "free_fall", "Free Fall", 541, new int[] { 50, 100, 250, 500, 1000 },
                "Avoid # clouds in Free Fall.", "Desvie de # nuvens no Free Fall.");
        addGameTiers(list, nextId, "sad_tap", "Sad Tap", 551, new int[] { 25, 50, 100, 250, 500 },
                "Tap # sad Pous in Sad Tap.", "Toque em # Pous tristes no Sad Tap.");
        addGameTiers(list, nextId, "pou_sounds", "Pou Sounds", 561, new int[] { 10, 20, 30, 40, 50 },
                "Win # rounds in Pou Sounds.", "Vença # rodadas no Pou Sounds.");
        addGameTiers(list, nextId, "pou_popper", "Pou Popper", 571, new int[] { 500, 1000, 1500, 2500, 5000 },
                "Score # points in Pou Popper.", "Faça # pontos no Pou Popper.");
        addGameTiers(list, nextId, "find_pou", "Find Pou", 581, new int[] { 10, 20, 30, 40, 50 },
                "Find Pou # times in Find Pou.", "Encontre o Pou # vezes no Find Pou.");
        addGameTiers(list, nextId, "match_tap", "Match Tap", 591, new int[] { 500, 1000, 1500, 2000, 2500 },
                "Score # points in Match Tap.", "Faça # pontos no Match Tap.");
        addGameTiers(list, nextId, "color_tap", "Color Tap", 601, new int[] { 75, 150, 250, 350, 450 },
                "Score # points in Color Tap.", "Faça # pontos no Color Tap.");
        addGameTiers(list, nextId, "memory", "Memory", 611, new int[] { 1500, 3000, 4500, 6000, 8000 },
                "Score # points in Memory.", "Faça # pontos no Memory.");
        addGameTiers(list, nextId, "connect", "Connect", 621, new int[] { 20, 40, 60, 80, 100 },
                "Win # rounds in Connect.", "Vença # rodadas no Connect.");
        addGameTiers(list, nextId, "goal", "Goal", 631, new int[] { 10, 20, 30, 40, 50 },
                "Score # consecutive goals in Goal.", "Faça # gols seguidos no Futebol (Goal).");
        addGameTiers(list, nextId, "cloud_pass", "Cloud Pass", 641, new int[] { 100, 200, 300, 500, 1000 },
                "Reach # meters in Cloud Pass.", "Alcance # metros no Cloud Pass.");
        addGameTiers(list, nextId, "cliff_jump", "Cliff Jump", 651, new int[] { 200, 400, 600, 800, 1000 },
                "Reach # meters in Cliff Jump.", "Alcance # metros no Cliff Jump.");
        addGameTiers(list, nextId, "pool", "Pool", 661, new int[] { 10, 20, 30, 40, 50 },
                "Win # consecutive shots in Pool.", "Acerte # jogadas seguidas na Piscina (Pool).");
        addGameTiers(list, nextId, "water_hop", "Water Hop", 671, new int[] { 100, 200, 300, 400, 500 },
                "Reach # meters in Water Hop.", "Alcance # metros no Water Hop.");
        addGameTiers(list, nextId, "sky_hop", "Sky Hop", 681, new int[] { 100, 200, 300, 400, 500 },
                "Reach # meters in Sky Hop.", "Alcance # metros no Sky Hop.");
        addGameTiers(list, nextId, "hill_drive", "Hill Drive", 691, new int[] { 75, 150, 250, 350, 450 },
                "Reach # meters in Hill Drive.", "Alcance # metros no Hill Drive.");
        addGameTiers(list, nextId, "cliff_dash", "Cliff Dash", 701, new int[] { 200, 400, 600, 800, 1000 },
                "Reach # meters in Cliff Dash.", "Alcance # metros no Cliff Dash.");
        addGameTiers(list, nextId, "word_find", "Word Find", 711, new int[] { 20, 40, 60, 80, 100 },
                "Find # words in Word Find.", "Encontre # palavras no Word Find.");
        addGameTiers(list, nextId, "pet_walk", "Pet Walk", 721, new int[] { 100, 200, 300, 400, 500 },
                "Clear # obstacles in Pet Walk.", "Ultrapasse # obstáculos no Pet Walk.");
        addGameTiers(list, nextId, "jet_pou", "Jet Pou", 731, new int[] { 30, 60, 90, 120, 150 },
                "Score # points in Jet Pou.", "Faça # pontos no Jet Pou.");
        addGameTiers(list, nextId, "hoops", "Hoops", 741, new int[] { 40, 80, 120, 160, 200 },
                "Score # points in Hoops.", "Faça # pontos no Hoops.");
        addGameTiers(list, nextId, "tumble", "Tumble", 751, new int[] { 50, 100, 150, 200, 250 },
                "Score # points in Tumble.", "Faça # pontos no Tumble.");
        addGameTiers(list, nextId, "star_popper", "Star Popper", 761, new int[] { 600, 1200, 2200, 3600, 7200 },
                "Score # points in Star Popper.", "Faça # pontos no Star Popper.");
        addGameTiers(list, nextId, "food_swap", "Food Swap", 771, new int[] { 25, 50, 75, 100, 125 },
                "Score # points in Food Swap.", "Faça # pontos no Food Swap.");
        addGameTiers(list, nextId, "connect_2", "Connect 2", 781, new int[] { 200, 400, 600, 800, 1000 },
                "Score # points in Connect 2.", "Faça # pontos no Connect 2.");

        // Extended Minigames (Sudoku, Beach Volley, Tic Tac Pou, Four Pous, Variety)
        add(list, nextId, "sudoku_easy", Category.MINIGAMES, 10, null, false, 0,
                "Sudoku Apprentice", "Aprendiz de Sudoku",
                "Complete a Sudoku puzzle on Easy.", "Complete um Sudoku no modo Fácil.");
        add(list, nextId, "sudoku_medium", Category.MINIGAMES, 15, null, false, 0,
                "Sudoku Tactician", "Estrategista de Sudoku",
                "Complete a Sudoku puzzle on Medium.", "Complete um Sudoku no modo Médio.");
        add(list, nextId, "sudoku_hard", Category.MINIGAMES, 25, null, false, 0,
                "Sudoku Grandmaster", "Mestre do Sudoku",
                "Complete a Sudoku puzzle on Hard.", "Complete um Sudoku no modo Difícil.");
        add(list, nextId, "beach_volley_play", Category.MINIGAMES, 5, null, false, 0,
                "Beach Day", "Dia de Praia",
                "Play a match of Beach Volley.", "Jogue uma partida de Beach Volley.");
        add(list, nextId, "beach_volley_vet", Category.MINIGAMES, 15, null, false, 0,
                "Volley Veteran", "Veterano do Vôlei",
                "Play 10 matches of Beach Volley.", "Jogue 10 partidas de Beach Volley.");
        add(list, nextId, "tic_tac_pou_win", Category.MINIGAMES, 10, null, false, 0,
                "Three in a Row", "Três em Linha",
                "Win a match of Tic Tac Pou.", "Vença uma partida de Tic Tac Pou.");
        add(list, nextId, "four_pous_win", Category.MINIGAMES, 10, null, false, 0,
                "Connect Four!", "Quatro Seguidos!",
                "Win a match of Four Pous.", "Vença uma partida de Four Pous.");
        add(list, nextId, "arcade_explorer", Category.MINIGAMES, 15, "progression", false, 0,
                "Arcade Explorer", "Explorador de Jogos",
                "Play 10 different Minigames.", "Jogue 10 Minigames diferentes.");
        add(list, nextId, "arcade_master", Category.MINIGAMES, 35, null, false, 0,
                "Play Them All", "Mestre de Todos os Jogos",
                "Play at least 28 different Minigames.", "Jogue pelo menos 28 Minigames diferentes.");

        // =====================================================================
        // 7. MASTERY (2 Platinum/Meta achievements)
        // =====================================================================
        add(list, nextId, "native_ach_50", Category.MASTERY, 25, null, false, 0,
                "Trophy Hunter", "Caçador de Troféus",
                "Unlock 50 built-in Pou achievements.", "Desbloqueie 50 conquistas nativas do Pou.");
        add(list, nextId, "native_ach_all", Category.MASTERY, 50, "win", true, 0,
                "Pou Completionist", "Platina do Pou",
                "Unlock all 212 built-in Pou achievements.", "Desbloqueie todas as 212 conquistas nativas do Pou.");

        ALL = Collections.unmodifiableList(list);
        Map<String, AchievementDef> byEv = new LinkedHashMap<>();
        Map<Integer, AchievementDef> byL2 = new LinkedHashMap<>();
        for (AchievementDef def : ALL) {
            byEv.put(def.event(), def);
            if (def.nativeL2Id() > 0) {
                byL2.put(def.nativeL2Id(), def);
            }
        }
        BY_EVENT = Collections.unmodifiableMap(byEv);
        BY_NATIVE_L2 = Collections.unmodifiableMap(byL2);

        LEADERBOARDS = List.of(
                new LeaderboardDef(1, "Highest Pou Level", "Highest Pou level reached.", "value", false, 0),
                new LeaderboardDef(2, "Sky Jump — Best Distance", "Best distance (meters) in Sky Jump.", "value", false, 2),
                new LeaderboardDef(3, "Food Drop — High Score", "Most foods eaten in Food Drop.", "value", false, 1),
                new LeaderboardDef(4, "Hill Drive — Best Distance", "Best distance (meters) in Hill Drive.", "value", false, 21),
                new LeaderboardDef(5, "Cliff Dash — Best Distance", "Best distance (meters) in Cliff Dash.", "value", false, 22),
                new LeaderboardDef(6, "Star Popper — High Score", "Highest score in Star Popper.", "value", false, 29),
                new LeaderboardDef(7, "Color Match — High Score", "Highest score in Color Match.", "value", false, 4),
                new LeaderboardDef(8, "Pet Walk — Most Obstacles", "Most obstacles cleared in Pet Walk.", "value", false, 24),
                new LeaderboardDef(9, "Goal — Best Streak", "Most consecutive goals scored.", "value", false, 15),
                new LeaderboardDef(10, "Sudoku (Hard) — Fastest Time", "Fastest completion time in seconds on Hard Sudoku.", "value", true, 28)
        );
    }

    private PouAchievementCatalog() {
    }

    private static void add(
            List<AchievementDef> list, int[] nextId, String event, Category cat,
            int points, String type, boolean bonus, int nativeL2Id,
            String titleEn, String titlePt, String descEn, String descPt) {
        list.add(new AchievementDef(
                nextId[0]++, event, cat, points, type, bonus, nativeL2Id,
                titleEn, titlePt, descEn, descPt));
    }

    private static void addCareTier(
            List<AchievementDef> list, int[] nextId, String prefix, int baseL2Id, int[] targets,
            String firstEn, String firstPt, String baseEn, String basePt,
            String firstDescEn, String firstDescPt, String descEnTpl, String descPtTpl) {
        int[] pts = { 5, 5, 10, 10, 15, 20, 25 };
        for (int i = 0; i < targets.length; i++) {
            int t = targets[i];
            int l2Id = baseL2Id + i;
            String ev = prefix + "_" + t;
            String tEn = (i == 0) ? firstEn : (baseEn + " (" + t + ")");
            String tPt = (i == 0) ? firstPt : (basePt + " (" + t + ")");
            String dEn = (i == 0) ? firstDescEn : descEnTpl.replace("#", Integer.toString(t));
            String dPt = (i == 0) ? firstDescPt : descPtTpl.replace("#", Integer.toString(t));
            add(list, nextId, ev, Category.CARE, pts[Math.min(i, pts.length - 1)],
                    (i == 0) ? "progression" : null, false, l2Id, tEn, tPt, dEn, dPt);
        }
    }

    private static void addFoodTier(
            List<AchievementDef> list, int[] nextId, String prefix, int baseL2Id,
            String nameEn, String namePt,
            String d1En, String d1Pt, String dNEn, String dNPt) {
        int[] targets = { 1, 3, 9 };
        int[] pts = { 10, 15, 25 };
        for (int i = 0; i < targets.length; i++) {
            int t = targets[i];
            int l2Id = baseL2Id + i;
            String ev = prefix + "_" + t;
            String tEn = nameEn + " x" + t;
            String tPt = namePt + " x" + t;
            String dEn = (t == 1) ? d1En : dNEn.replace("#", Integer.toString(t));
            String dPt = (t == 1) ? d1Pt : dNPt.replace("#", Integer.toString(t));
            add(list, nextId, ev, Category.FOOD, pts[i], null, false, l2Id, tEn, tPt, dEn, dPt);
        }
    }

    private static void addGameTiers(
            List<AchievementDef> list, int[] nextId, String prefix, String gameName,
            int baseL2Id, int[] targets, String descEnTpl, String descPtTpl) {
        int[] pts = { 5, 10, 15, 20, 25, 35 };
        String[] roman = { "I", "II", "III", "IV", "V", "VI" };
        for (int i = 0; i < targets.length; i++) {
            int t = targets[i];
            int l2Id = baseL2Id + i;
            String ev = "game_" + prefix + "_" + t;
            String title = gameName + " " + roman[Math.min(i, roman.length - 1)];
            String dEn = descEnTpl.replace("#", Integer.toString(t));
            String dPt = descPtTpl.replace("#", Integer.toString(t));
            add(list, nextId, ev, Category.MINIGAMES, pts[Math.min(i, pts.length - 1)],
                    null, false, l2Id, title, title, dEn, dPt);
        }
    }

    public static List<AchievementDef> all() {
        return ALL;
    }

    public static AchievementDef findByEvent(String event) {
        return BY_EVENT.get(event);
    }

    public static AchievementDef findByNativeL2Id(int l2Id) {
        return BY_NATIVE_L2.get(l2Id);
    }

    public static List<LeaderboardDef> leaderboards() {
        return LEADERBOARDS;
    }

    public static int totalPoints() {
        int sum = 0;
        for (AchievementDef d : ALL) {
            sum += d.points();
        }
        return sum;
    }

    /** Generates the exact RecompAchievements v1 JSON file ({@code docs/recomp-achievements.json}). */
    public static String toRecompAchievementsJson() {
        StringBuilder sb = new StringBuilder(32768);
        sb.append("{\n");
        sb.append("  \"format\": 1,\n");
        sb.append("  \"game\": \"").append(GAME_ID).append("\",\n");
        sb.append("  \"source\": \"events\",\n");
        sb.append("  \"console\": \"pc\",\n");
        sb.append("  \"versions\": \">=").append(PORT_VERSION).append("\",\n");
        sb.append("  \"achievements\": [\n");
        for (int i = 0; i < ALL.size(); i++) {
            AchievementDef a = ALL.get(i);
            sb.append("    {\n");
            sb.append("      \"id\": ").append(a.id()).append(",\n");
            sb.append("      \"title\": \"").append(escapeJson(a.titleEn())).append("\",\n");
            sb.append("      \"description\": \"").append(escapeJson(a.descEn())).append("\",\n");
            sb.append("      \"points\": ").append(a.points()).append(",\n");
            if (a.type() != null) {
                sb.append("      \"type\": \"").append(a.type()).append("\",\n");
            }
            if (a.bonus()) {
                sb.append("      \"bonus\": true,\n");
            }
            sb.append("      \"event\": \"").append(escapeJson(a.event())).append("\"\n");
            sb.append("    }").append(i + 1 < ALL.size() ? ",\n" : "\n");
        }
        sb.append("  ],\n");
        sb.append("  \"leaderboards\": [\n");
        for (int i = 0; i < LEADERBOARDS.size(); i++) {
            LeaderboardDef lb = LEADERBOARDS.get(i);
            sb.append("    {\n");
            sb.append("      \"id\": ").append(lb.id()).append(",\n");
            sb.append("      \"title\": \"").append(escapeJson(lb.title())).append("\",\n");
            sb.append("      \"description\": \"").append(escapeJson(lb.description())).append("\",\n");
            sb.append("      \"format\": \"").append(lb.format()).append("\",\n");
            sb.append("      \"lower_is_better\": ").append(lb.lowerIsBetter()).append("\n");
            sb.append("    }").append(i + 1 < LEADERBOARDS.size() ? ",\n" : "\n");
        }
        sb.append("  ]\n");
        sb.append("}\n");
        return sb.toString();
    }

    static String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
