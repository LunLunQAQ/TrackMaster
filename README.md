# 軌道調度大師 Track Master

> 程式設計資料結構｜G9 分組期末作品
> 用**堆疊**與**佇列**，把亂序的火車車廂排回 1、2、3 的終端機解謎遊戲

![遊戲畫面](screenshots/game.png)

## 組員

蔡宗倫、林皓天、林妤柔、陳奕嘉、呂孟軒

## 執行方式

### 方法一：NetBeans（建議）

1. `File → Open Project`，選擇這個 `TrackMaster` 資料夾（有 `pom.xml` 的那層）
2. 按 `Run Project`（F6）
3. 在下方輸出視窗輸入數字，開始遊戲

> 第一次執行時 Maven 會自動下載建置工具，需要連上網路。

### 方法二：命令列

```bash
cd src/main/java
javac -encoding UTF-8 TrackMaster.java
java TrackMaster
```

需要 JDK 8 以上。如果有安裝 Maven，也可以在專案根目錄執行：

```bash
mvn compile exec:java
```

## 遊戲玩法

亂序的車廂停在**入口軌**，借用**調度軌 H1～H3** 暫放，最後讓車廂依 1、2、3… 的順序開進**出口軌**。

| 軌道 | 資料結構 | 規則 |
|---|---|---|
| 入口軌 IN | 佇列 Queue | 只有最前面那節可以開走（先進先出） |
| 調度軌 H1～H3 | 堆疊 Stack | 最後開進去的車廂最先出來（後進先出），有容量上限 |
| 出口軌 OUT | 清單 List | 一定要依 1、2、3… 的順序接收 |

### 指令

輸入「**起點＋終點**」兩個字元：`I` = 入口軌、`1`～`3` = 調度軌、`O` = 出口軌

| 指令 | 意思 |
|---|---|
| `I2` | 入口軌最前面的車廂 → H2 |
| `2O` | H2 頂端的車廂 → 出口軌 |
| `IO` | 入口軌最前面的車廂直接 → 出口軌 |
| `U` | 復原上一步 |
| `H` | 提示下一步（BFS 算出最少步數） |
| `R` | 重新開始本關 |
| `Q` | 回主選單 |

調度軌之間不能互開；數字 `0` 會自動當成字母 `O`。

### 星數評價

| 星數 | 條件 |
|---|---|
| ★★★ | 步數等於最佳解 |
| ★★ | 比最佳解多 2 步以內，或用過提示 |
| ★ | 其他過關情況 |

## 本學期資料結構在遊戲中的角色

| 資料結構 | Java 類別 | 用在哪裡 |
|---|---|---|
| 佇列 Queue | `ArrayDeque` | 入口軌；提示功能的 BFS 存放待搜尋盤面 |
| 堆疊 Stack | `ArrayDeque` | 調度軌 H1～H3；復原功能記錄每一步 |
| 清單 List | `ArrayList` | 出口軌、關卡清單、自由挑戰洗牌 |
| 集合 Set | `HashSet` | BFS 記錄走過的盤面，避免重複搜尋 |
| 字典 Map | `HashMap` | 排行榜（玩家 → 最佳星數）；BFS 回溯最短路徑 |

## 畫面截圖

| 主選單 | 輸入錯誤時會說明原因 |
|---|---|
| ![主選單](screenshots/menu.png) | ![錯誤訊息](screenshots/error.png) |
| **走進死路時立刻警告** | **過關評價** |
| ![死路警告](screenshots/deadend.png) | ![過關](screenshots/clear.png) |

![排行榜](screenshots/rank.png)

## 專案結構

```
TrackMaster/
├─ src/main/java/
│  └─ TrackMaster.java   全部原始碼（含中文註解）
├─ screenshots/          畫面截圖
├─ pom.xml               Maven 專案設定
├─ nbactions.xml         NetBeans 執行設定
└─ README.md
```

## 常見問題

- **畫面出現 `[33m` 之類的亂碼**：終端機不支援顏色，在主選單按 `5` 關閉彩色，或用 `java TrackMaster --no-color` 執行。
- **中文變成亂碼**：在執行設定的 VM Options 加上 `-Dstdout.encoding=UTF-8`（NetBeans 已在 `nbactions.xml` 設好）。
