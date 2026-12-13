import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;

/*
 * =====================================================================
 *  軌道調度大師 Track Master
 *  程式設計資料結構 G9 分組期末作品（終端機文字介面）
 * ---------------------------------------------------------------------
 *  遊戲目標：
 *    亂序的火車車廂停在「入口軌」，玩家要利用幾條「調度軌」暫放車廂，
 *    最後讓車廂依 1、2、3… 的順序開進「出口軌」。
 *
 *  本學期資料結構在遊戲裡的角色：
 *    入口軌  → 佇列 Queue (ArrayDeque)：先排隊的車廂先出發（FIFO）
 *    調度軌  → 堆疊 Stack (ArrayDeque)：最後開進去的車廂最先出來（LIFO）
 *    出口軌  → 清單 List  (ArrayList) ：依出站順序記錄車廂
 *    復原 U  → 堆疊 Stack：每走一步 push，按 U 時 pop 回上一步
 *    提示 H  → 佇列 + 集合 + 字典：用 BFS 找出最少步數的走法
 *    排行榜  → 字典 Map   (HashMap) ：玩家名稱 → 最佳星數
 *
 *  操作方式：輸入「起點 + 終點」兩個字元
 *    I = 入口軌、1~3 = 調度軌 H1~H3、O = 出口軌
 *    例：I2 = 入口軌最前面的車廂開進 H2；2O = H2 頂端車廂開到出口軌
 *
 *  執行參數（可省略）：
 *    --no-color  關閉 ANSI 彩色字（終端機出現 [33m 之類亂碼時使用）
 *    --echo      把讀到的輸入印出來（用檔案重新導向輸入、錄製示範時使用）
 *
 *  相容性：只用到 Java 8 語法，方便之後用 CheerpJ 放上網頁執行。
 * =====================================================================
 */
public class TrackMaster {

    // =================================================================
    //  一、終端機顏色（ANSI escape code）
    // =================================================================
    static boolean useColor = true;   // 主選單 [5] 可以切換
    static boolean echoInput = false; // --echo 參數開啟

    static final String RESET = "\u001B[0m";
    static final String BOLD = "\u001B[1m";
    static final String RED = "\u001B[31m";
    static final String GREEN = "\u001B[32m";
    static final String YELLOW = "\u001B[33m";
    static final String MAGENTA = "\u001B[35m";
    static final String CYAN = "\u001B[36m";
    static final String GRAY = "\u001B[90m";

    /** 幫文字上色；關閉彩色時直接回傳原文字 */
    static String c(String color, String text) {
        return useColor ? color + text + RESET : text;
    }

    /** 重複字串 n 次（Java 8 沒有 String.repeat，所以自己寫） */
    static String rep(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(s);
        return sb.toString();
    }

    /** 計算字串在終端機上佔幾格：中文與全形符號佔 2 格，英數佔 1 格 */
    static int displayWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            boolean wide = (ch >= 0x1100 && ch <= 0x115F) || (ch >= 0x2E80 && ch <= 0xA4CF)
                    || (ch >= 0xAC00 && ch <= 0xD7A3) || (ch >= 0xF900 && ch <= 0xFAFF)
                    || (ch >= 0xFE30 && ch <= 0xFE4F) || (ch >= 0xFF00 && ch <= 0xFF60)
                    || (ch >= 0xFFE0 && ch <= 0xFFE6);
            w += wide ? 2 : 1;
        }
        return w;
    }

    /** 在字串右邊補空白，補到指定的顯示寬度（中英文混排也能對齊） */
    static String padRight(String s, int width) {
        return s + rep(" ", Math.max(0, width - displayWidth(s)));
    }

    // =================================================================
    //  二、關卡資料
    // =================================================================
    static class Level {
        final String name;  // 關卡名稱
        final int[] cars;   // 入口軌的車廂順序（索引 0 = 最前面、最先出發）
        final int tracks;   // 調度軌數量
        final int cap;      // 每條調度軌最多可以停幾節車廂

        Level(String name, int[] cars, int tracks, int cap) {
            this.name = name;
            this.cars = cars;
            this.tracks = tracks;
            this.cap = cap;
        }
    }

    /** 闖關模式的關卡清單（清單 List：依序闖關） */
    static final List<Level> LEVELS = new ArrayList<Level>();

    static {
        LEVELS.add(new Level("新手上路", new int[]{2, 1, 3}, 1, 2));
        LEVELS.add(new Level("小站會車", new int[]{3, 1, 2, 5, 4}, 2, 2));
        LEVELS.add(new Level("上班尖峰", new int[]{4, 2, 6, 1, 5, 3}, 3, 3));
        LEVELS.add(new Level("貨運大調度", new int[]{3, 6, 9, 2, 4, 7, 1, 8, 5}, 3, 4));
        LEVELS.add(new Level("終極考驗", new int[]{6, 3, 8, 1, 7, 4, 2, 5}, 2, 3));
    }

    // =================================================================
    //  三、調度場（遊戲盤面）
    // =================================================================
    static class Yard {
        final int n;    // 車廂總數
        final int cap;  // 每條調度軌的容量

        /** 入口軌：佇列。peekFirst() 是最前面、下一個出發的車廂 */
        final ArrayDeque<Integer> in = new ArrayDeque<Integer>();

        /** 調度軌：每一條都是堆疊。peek() 是頂端（最靠近主線、最先出來）的車廂 */
        final List<ArrayDeque<Integer>> holds = new ArrayList<ArrayDeque<Integer>>();

        /** 出口軌：清單。依出站順序存放，正確時會是 1, 2, 3, ... */
        final ArrayList<Integer> out = new ArrayList<Integer>();

        Yard(int[] cars, int tracks, int cap) {
            this.n = cars.length;
            this.cap = cap;
            for (int car : cars) in.offerLast(car);          // 依序排進佇列尾端
            for (int i = 0; i < tracks; i++) holds.add(new ArrayDeque<Integer>());
        }

        /** 複製建構子：BFS 搜尋時使用，避免改到玩家真正的盤面 */
        Yard(Yard o) {
            this.n = o.n;
            this.cap = o.cap;
            in.addAll(o.in);
            for (ArrayDeque<Integer> h : o.holds) holds.add(new ArrayDeque<Integer>(h));
            out.addAll(o.out);
        }

        /** 下一節應該開進出口軌的車廂編號 */
        int nextCar() {
            return out.size() + 1;
        }

        /** 全部車廂都依序出站就過關 */
        boolean solved() {
            return out.size() == n;
        }

        /** 看起點最前面（或頂端）的車廂是幾號 */
        int peekSource(char s) {
            return s == 'I' ? in.peekFirst() : holds.get(s - '1').peek();
        }

        /**
         * 檢查一步指令是否合法。
         * @param m 兩個字元的指令，例如 "I2"
         * @return 合法回傳 null；不合法回傳錯誤原因（顯示給玩家看）
         */
        String check(String m) {
            int k = holds.size();
            if (m.length() != 2) return "指令要剛好兩個字元（起點+終點），例如 I2、2O、IO";
            char s = m.charAt(0), t = m.charAt(1);
            if (s == 'O') return "出口軌的車廂已經出站了，不能再開回來";
            if (t == 'I') return "車廂不能倒退回入口軌";
            boolean srcIn = s == 'I';
            boolean srcHold = s >= '1' && s < '1' + k;
            boolean dstOut = t == 'O';
            boolean dstHold = t >= '1' && t < '1' + k;
            if (!srcIn && !srcHold) return "起點「" + s + "」看不懂，只能是 I 或 1~" + k;
            if (!dstOut && !dstHold) return "終點「" + t + "」看不懂，只能是 O 或 1~" + k;
            if (srcHold && dstHold) return "調度軌之間不能互開，車廂只能往出口方向前進";
            if (srcIn && in.isEmpty()) return "入口軌已經沒有車廂了";
            if (srcHold && holds.get(s - '1').isEmpty()) return "H" + s + " 是空的，沒有車廂可以開";
            if (dstHold && holds.get(t - '1').size() >= cap)
                return "H" + t + " 已經停滿 " + cap + " 節，放不下了";
            if (dstOut && peekSource(s) != nextCar())
                return "出口軌要先接 " + nextCar() + " 號，" + peekSource(s) + " 號還不能出站";
            return null;
        }

        /** 執行一步（呼叫前請先用 check 確認合法），回傳被移動的車廂編號 */
        int apply(String m) {
            char s = m.charAt(0), t = m.charAt(1);
            int car = (s == 'I') ? in.pollFirst() : holds.get(s - '1').pop(); // 佇列出隊 / 堆疊 pop
            if (t == 'O') out.add(car);                                        // 清單加到尾端
            else holds.get(t - '1').push(car);                                 // 堆疊 push
            return car;
        }

        /** 把一步倒回去（復原功能用），回傳被移回去的車廂編號 */
        int undo(String m) {
            char s = m.charAt(0), t = m.charAt(1);
            int car = (t == 'O') ? out.remove(out.size() - 1) : holds.get(t - '1').pop();
            if (s == 'I') in.addFirst(car);       // 插回佇列最前面
            else holds.get(s - '1').push(car);    // 放回原本的堆疊頂端
            return car;
        }

        /** 列出目前所有合法的走法（BFS 展開下一層時使用） */
        List<String> legalMoves() {
            List<String> all = new ArrayList<String>();
            all.add("IO");
            for (int i = 1; i <= holds.size(); i++) all.add("I" + i);
            for (int i = 1; i <= holds.size(); i++) all.add(i + "O");
            List<String> ok = new ArrayList<String>();
            for (String m : all) if (check(m) == null) ok.add(m);
            return ok;
        }

        /** 把盤面轉成一個字串當作「鑰匙」，放進集合 / 字典判斷有沒有走過 */
        String key() {
            return in + "|" + holds + "|" + out.size();
        }
    }

    // =================================================================
    //  四、BFS 求最少步數解（提示功能、計算最佳解、判斷死路）
    // =================================================================
    /**
     * 用廣度優先搜尋（BFS）從目前盤面找出最少步數的走法。
     * @return 走法清單（例如 [I1, IO, 1O]）；無解時回傳 null
     */
    static List<String> solve(Yard start) {
        ArrayDeque<Yard> queue = new ArrayDeque<Yard>();           // 佇列：一層一層往外找
        HashSet<String> visited = new HashSet<String>();           // 集合：走過的盤面不再重複
        HashMap<String, String> parent = new HashMap<String, String>(); // 字典：子盤面 → 父盤面
        HashMap<String, String> moveOf = new HashMap<String, String>(); // 字典：子盤面 → 走到它的那一步

        String startKey = start.key();
        queue.offer(new Yard(start));
        visited.add(startKey);

        while (!queue.isEmpty()) {
            Yard cur = queue.poll();
            String curKey = cur.key();
            if (cur.solved()) {
                // 從終點沿著 parent 倒著走回起點；用堆疊把順序翻轉成正確的走法
                ArrayDeque<String> stack = new ArrayDeque<String>();
                for (String k = curKey; !k.equals(startKey); k = parent.get(k)) stack.push(moveOf.get(k));
                return new ArrayList<String>(stack);
            }
            for (String m : cur.legalMoves()) {
                Yard nxt = new Yard(cur);
                nxt.apply(m);
                String nk = nxt.key();
                if (visited.add(nk)) {   // add 回傳 true 代表第一次看到這個盤面
                    parent.put(nk, curKey);
                    moveOf.put(nk, m);
                    queue.offer(nxt);
                }
            }
        }
        return null; // 佇列清空還沒找到：無解
    }

    // =================================================================
    //  五、畫面輸出
    // =================================================================
    static final int LINE_W = 66;

    /** 軌道名稱：I → 入口軌、O → 出口軌、數字 → H 幾 */
    static String place(char p) {
        if (p == 'I') return "入口軌";
        if (p == 'O') return "出口軌";
        return "H" + p;
    }

    /** 把一步指令翻成中文說明，例如「3 號車廂：入口軌 → H2」 */
    static String describe(int car, String m) {
        return car + " 號車廂：" + place(m.charAt(0)) + " → " + place(m.charAt(1));
    }

    /** 畫一節車廂 [5]；下一個該出站的車廂用醒目的顏色標出來 */
    static String carBox(int car, int next, String color) {
        String box = "[" + car + "]";
        return car == next ? c(BOLD + MAGENTA, box) : c(color, box);
    }

    /**
     * 畫出整個調度場：
     *   出口軌在左、入口軌在右，調度軌像死巷一樣掛在主線下方，
     *   最上面那格是堆疊頂端（最先出來），最下面是底部（最早開進去）。
     */
    static void render(Yard y, String title, int steps, int best, String msg) {
        int k = y.holds.size();
        int next = y.nextCar();
        int outW = y.n * 3;                         // 出口軌欄位寬度：每節車廂 "[5]" 佔 3 格
        String indent = rep(" ", 2 + outW + 3);     // 調度軌左邊要空的寬度
        int inStart = 2 + outW + 3 + k * 7 + 3;     // 入口軌車廂開始的位置

        System.out.println();
        System.out.println(c(CYAN, rep("=", LINE_W)));
        System.out.println("  " + c(BOLD, title));
        System.out.println("  車廂 " + y.n + " 節｜調度軌 " + k + " 條（每條最多 " + y.cap + " 節）｜步數 "
                + c(YELLOW, String.valueOf(steps)) + "｜最佳解 " + best + " 步");
        System.out.println(c(CYAN, rep("=", LINE_W)));
        System.out.println();

        // 軌道名稱列
        System.out.println(padRight("  出口軌 OUT", inStart) + "入口軌 IN");

        // 主線：出口軌車廂（靠右對齊）+ 道岔 + 入口軌車廂
        StringBuilder main = new StringBuilder("  ");
        main.append(rep(" ", outW - y.out.size() * 3));
        for (int car : y.out) main.append(c(GREEN, "[" + car + "]"));
        main.append(" <=");
        for (int i = 0; i < k; i++) main.append("===+===");
        main.append("== ");
        for (int car : y.in) main.append(carBox(car, next, YELLOW));
        System.out.println(main);

        // 道岔連到調度軌的那一條線
        System.out.println(indent + rep("   |   ", k));

        // 調度軌內容：由上（堆疊頂端）往下（堆疊底部）畫
        for (int row = 0; row < y.cap; row++) {
            StringBuilder sb = new StringBuilder(indent);
            for (ArrayDeque<Integer> h : y.holds) {
                // 把堆疊從底部到頂端取出成清單，方便用索引找某一格
                List<Integer> bottomToTop = new ArrayList<Integer>(h);
                Collections.reverse(bottomToTop);
                int depth = y.cap - 1 - row;        // 這一格距離底部第幾格
                if (depth < bottomToTop.size()) sb.append(" |").append(carBox(bottomToTop.get(depth), next, CYAN)).append("| ");
                else sb.append(" |   | ");
            }
            System.out.println(sb);
        }
        System.out.println(indent + rep(" +---+ ", k));
        StringBuilder labels = new StringBuilder(indent);
        for (int i = 1; i <= k; i++) labels.append("  H").append(i).append("   ");
        System.out.println(labels);
        System.out.println();

        // 狀態與訊息
        if (!y.solved()) System.out.println("  下一節要出站：" + c(BOLD + MAGENTA, next + " 號車廂"));
        System.out.println("  " + msg);
        if (y.solved()) return;                     // 過關了就不用再顯示指令說明
        System.out.println(c(GRAY, rep("-", LINE_W)));
        String range = (k == 1) ? "1" : "1~" + k;   // 只有一條調度軌時顯示「1」就好
        System.out.println("  指令  起點+終點（I=入口軌  " + range + "=調度軌  O=出口軌）例：I2、2O、IO");
        System.out.println("        U=復原  H=提示  R=重來  Q=回主選單");
    }

    static final String[] BANNER = {
        " _____               _      __  __           _            ",
        "|_   _| __ __ _  ___| | __ |  \\/  | __ _ ___| |_ ___ _ __ ",
        "  | || '__/ _` |/ __| |/ / | |\\/| |/ _` / __| __/ _ \\ '__|",
        "  | || | | (_| | (__|   <  | |  | | (_| \\__ \\ ||  __/ |   ",
        "  |_||_|  \\__,_|\\___|_|\\_\\ |_|  |_|\\__,_|___/\\__\\___|_|   ",
    };

    static final String[] TRAIN = {
        "  ____________   _________   _________   _________ ",
        " |  TRACK  [] |=|    3    |=|    1    |=|    2    |",
        " '--(o)--(o)--' '--o---o--' '--o---o--' '--o---o--'",
    };

    static void showMenu() {
        System.out.println();
        System.out.println(c(CYAN, rep("=", LINE_W)));
        for (String s : BANNER) System.out.println("    " + c(YELLOW + BOLD, s));
        System.out.println();
        for (String s : TRAIN) System.out.println("       " + c(GREEN, s));
        System.out.println();
        System.out.println("        " + c(BOLD, "軌道調度大師") + " ── 用堆疊與佇列，把亂掉的車廂排回 1、2、3");
        System.out.println(c(CYAN, rep("=", LINE_W)));
        System.out.println("     [1] 闖關模式    " + c(GRAY, LEVELS.size() + " 個關卡，由簡單到困難"));
        System.out.println("     [2] 自由挑戰    " + c(GRAY, "隨機車廂順序，自己選節數"));
        System.out.println("     [3] 遊戲規則    " + c(GRAY, "第一次玩請先看這裡"));
        System.out.println("     [4] 排行榜      " + c(GRAY, "看看誰是最強站長"));
        System.out.println("     [5] 彩色顯示    " + c(GRAY, "目前：" + (useColor ? "開" : "關")));
        System.out.println("     [0] 離開遊戲");
        System.out.println(c(GRAY, rep("-", LINE_W)));
    }

    static void showRules() {
        System.out.println();
        System.out.println(c(CYAN, rep("=", LINE_W)));
        System.out.println("  " + c(BOLD, "【遊戲規則】"));
        System.out.println("  1. 入口軌（佇列）：車廂依序排隊，只有最前面那節可以開走。");
        System.out.println("  2. 調度軌 H1~H3（堆疊）：像一條死巷，最後開進去的車廂最先出來；");
        System.out.println("     每條調度軌有容量上限，停滿就不能再放。");
        System.out.println("  3. 出口軌（清單）：一定要依 1、2、3… 的順序接收車廂。");
        System.out.println("  4. 車廂只能往前走：入口軌 → 調度軌 → 出口軌，或入口軌直接開到出口軌；");
        System.out.println("     調度軌之間不能互開。");
        System.out.println("  5. 步數越少星星越多：等於最佳解 ★★★，最佳解 +2 步以內 ★★，其餘 ★；");
        System.out.println("     用過提示最多 ★★。");
        System.out.println();
        System.out.println("  " + c(BOLD, "【指令】"));
        System.out.println("  I2 = 入口軌 → H2    2O = H2 → 出口軌    IO = 入口軌 → 出口軌");
        System.out.println("  U = 復原上一步      H = 提示下一步      R = 重新開始    Q = 回主選單");
        System.out.println(c(CYAN, rep("=", LINE_W)));
        readLine("  按 Enter 回主選單…");
    }

    static void showLeaderboard() {
        System.out.println();
        System.out.println(c(CYAN, rep("=", LINE_W)));
        System.out.println("  " + c(BOLD, "【排行榜】闖關模式總星數"));
        if (leaderboard.isEmpty()) {
            System.out.println("  目前還沒有紀錄，快去闖關吧！");
        } else {
            // 把字典的內容放進清單，再依星數由多到少排序
            List<Map.Entry<String, Integer>> list = new ArrayList<Map.Entry<String, Integer>>(leaderboard.entrySet());
            Collections.sort(list, (a, b) -> b.getValue() - a.getValue());
            int rank = 1;
            for (Map.Entry<String, Integer> e : list) {
                System.out.println(String.format("  %2d. ", rank++) + padRight(e.getKey(), 16)
                        + c(YELLOW, e.getValue() + " 顆星"));
            }
        }
        System.out.println(c(CYAN, rep("=", LINE_W)));
        readLine("  按 Enter 回主選單…");
    }

    // =================================================================
    //  六、遊戲流程
    // =================================================================
    static final Scanner sc = new Scanner(System.in);
    static final Random rand = new Random();

    /** 排行榜（字典 Map）：玩家名稱 → 闖關模式的最佳總星數 */
    static final HashMap<String, Integer> leaderboard = new HashMap<String, Integer>();

    /** 印出提示文字並讀一行輸入；輸入結束（例如檔案讀完）時直接結束程式 */
    static String readLine(String prompt) {
        System.out.print(prompt);
        if (!sc.hasNextLine()) {
            System.out.println();
            System.out.println("  （輸入結束，遊戲關閉）");
            System.exit(0);
        }
        String s = sc.nextLine().trim();
        if (echoInput) System.out.println(s);
        return s;
    }

    /** 讀一個介於 min~max 的整數，輸入錯誤就重問 */
    static int readInt(String prompt, int min, int max) {
        while (true) {
            String s = readLine(prompt);
            try {
                int v = Integer.parseInt(s);
                if (v >= min && v <= max) return v;
            } catch (NumberFormatException e) {
                // 不是數字，往下印錯誤訊息後重問
            }
            System.out.println(c(RED, "  請輸入 " + min + "~" + max + " 的數字"));
        }
    }

    /**
     * 玩一個關卡。
     * @return 獲得的星數 1~3；中途按 Q 離開回傳 0
     */
    static int play(Level lv, String title) {
        Yard yard = new Yard(lv.cars, lv.tracks, lv.cap);
        int best = solve(yard).size();                          // 開局先算好最佳解步數
        ArrayDeque<String> history = new ArrayDeque<String>(); // 堆疊：記錄走過的每一步，支援復原
        boolean usedHint = false;
        String msg = c(GRAY, "輸入 H 看提示、U 復原上一步。加油，站長！");

        while (true) {
            render(yard, title, history.size(), best, msg);

            if (yard.solved()) {
                int steps = history.size();
                int stars = steps == best ? 3 : (steps <= best + 2 ? 2 : 1);
                if (usedHint) stars = Math.min(stars, 2);
                String starText = rep("★", stars) + rep("☆", 3 - stars);
                System.out.println();
                System.out.println(c(YELLOW, "  " + rep("*", 50)));
                System.out.println("     " + c(BOLD + GREEN, "過關！") + " 用了 " + steps + " 步（最佳解 " + best
                        + " 步）  評價 " + c(YELLOW, starText));
                System.out.println(c(YELLOW, "  " + rep("*", 50)));
                return stars;
            }

            String cmd = readLine("  第 " + (history.size() + 1) + " 步 > ").toUpperCase()
                    .replace(" ", "")      // 允許「I 2」這種中間有空白的寫法
                    .replace('0', 'O');    // 數字 0 和字母 O 長得很像，一律當成出口軌

            if (cmd.equals("Q")) {
                return 0;
            } else if (cmd.equals("U")) {
                if (history.isEmpty()) {
                    msg = c(RED, "還沒走任何一步，不能復原");
                } else {
                    String last = history.pop();                // 堆疊 pop：取出最後一步
                    int car = yard.undo(last);
                    msg = c(CYAN, "已復原 ← " + describe(car, last));
                }
            } else if (cmd.equals("R")) {
                yard = new Yard(lv.cars, lv.tracks, lv.cap);
                history.clear();
                msg = c(CYAN, "本關已重新開始");
            } else if (cmd.equals("H")) {
                List<String> sol = solve(yard);
                if (sol == null) {
                    msg = c(RED, "現在的盤面已經無解了，請按 U 復原或 R 重來");
                } else {
                    usedHint = true;
                    String m = sol.get(0);
                    msg = c(YELLOW, "提示：輸入 " + m + "（" + describe(yard.peekSource(m.charAt(0)), m)
                            + "），之後最少還要 " + sol.size() + " 步");
                }
            } else {
                String err = yard.check(cmd);
                if (err != null) {
                    msg = c(RED, "不行！" + err);
                } else {
                    int car = yard.apply(cmd);
                    history.push(cmd);                          // 堆疊 push：記下這一步
                    msg = c(GREEN, "OK  " + describe(car, cmd));
                    if (!yard.solved() && solve(yard) == null) {
                        msg += "\n  " + c(RED, "注意：這樣走已經無解了，按 U 復原吧！");
                    }
                }
            }
        }
    }

    /** 闖關模式：依序挑戰 LEVELS 清單裡的每一關 */
    static void campaign() {
        String name = readLine("  請輸入玩家名稱 > ");
        if (name.isEmpty()) name = "無名站長";
        int total = 0;
        for (int i = 0; i < LEVELS.size(); i++) {
            Level lv = LEVELS.get(i);
            int stars = play(lv, "第 " + (i + 1) + " 關「" + lv.name + "」   玩家：" + name);
            if (stars == 0) {
                System.out.println("  已離開闖關模式。");
                break;
            }
            total += stars;
            if (i < LEVELS.size() - 1) readLine("  按 Enter 前往下一關…");
        }
        if (total > 0) {
            leaderboard.merge(name, total, Math::max);  // 字典：同一位玩家只保留最好的成績
            System.out.println("  本次共獲得 " + total + " 顆星，已記錄到排行榜！");
        }
    }

    /** 自由挑戰：隨機產生車廂順序（保證有解） */
    static void freePlay() {
        int n = readInt("  要挑戰幾節車廂？（5~9）> ", 5, 9);
        int[] cars;
        do {
            List<Integer> list = new ArrayList<Integer>();       // 清單：1~n 洗牌
            for (int i = 1; i <= n; i++) list.add(i);
            Collections.shuffle(list, rand);
            cars = new int[n];
            for (int i = 0; i < n; i++) cars[i] = list.get(i);
        } while (solve(new Yard(cars, 3, 4)) == null);           // 無解就重新洗牌
        play(new Level("自由挑戰", cars, 3, 4), "自由挑戰（" + n + " 節車廂）");
    }

    public static void main(String[] args) {
        for (String a : args) {
            if (a.equalsIgnoreCase("--no-color")) useColor = false;
            if (a.equalsIgnoreCase("--echo")) echoInput = true;
        }
        while (true) {
            showMenu();
            String choice = readLine("  請選擇 > ");
            if (choice.equals("1")) campaign();
            else if (choice.equals("2")) freePlay();
            else if (choice.equals("3")) showRules();
            else if (choice.equals("4")) showLeaderboard();
            else if (choice.equals("5")) useColor = !useColor;
            else if (choice.equals("0")) {
                System.out.println("  謝謝遊玩，下次見！");
                return;
            } else System.out.println(c(RED, "  請輸入 0~5 的數字"));
        }
    }
}
