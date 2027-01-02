The Command Editor records the command of a [battle config](Battle): which skills, NPs and Master skills to use, in which wave and turn.
Open it by tapping **Command** in a battle config.

- [Positions](#positions)
- [Servant skills](#servant-skills)
  - [Targeting](#targeting)
  - [Special skills](#special-skills)
- [Enemy targeting](#enemy-targeting)
- [Noble Phantasms](#noble-phantasms)
- [Master skills](#master-skills)
  - [Order Change](#order-change)
- [Command Spells](#command-spells)
- [Waves and turns](#waves-and-turns)
- [Editing a command](#editing-a-command)
- [Command text format](#command-text-format)

# Positions

Each Servant in your party has a number from 1 to 6, from first to last. Positions 1 to 3 are on the field, 4 to 6 are the backline.

![Battle Configs - Servant Position in FGO ](img/command-editor/servant-positions-fgo.jpeg "Servant Position in FGO ")
![Battle Configs - Servant Position Reference in FGA](img/command-editor/servant-positions-fga.jpeg "Servant Position Reference in FGA")

# Servant skills

The skills of the 3 Servants on the field are the letters `a` to `i`: `a b c` for the first Servant, `d e f` for the second and `g h i` for the third.

![Battle Configs - FGO to FGA Command mapping | Servant skills](img/command-editor/servant-skills-fgo.jpeg "FGO to FGA Command mapping | Servant skills")
![Battle Configs - FGO to FGA Command mapping | Servant skills](img/command-editor/servant-skills-fga.jpeg "FGA Command | Servant skills")

## Targeting

After tapping a skill, choose the Servant it targets, or **No Target** for skills that don't target anyone.
**Long-press** a skill to add it without a target, skipping the target screen.

![Battle Configs - FGA Command | Servant skills - targetable](img/command-editor/targetable-skills-fga.jpeg "FGA Command | Servant skills - targetable")
![Battle Configs - FGO to FGA Command mapping | Servant skills - targetable](img/command-editor/targetable-skills-fgo.jpeg "FGO to FGA Command mapping | Servant skills - targetable")

## Special skills

Some skills open an extra choice in FGO. The target screen shows buttons for them below the Servant buttons.
Each button has an ⓘ button that shows which Servants it is for.

![Special Skill Buttons](https://github.com/user-attachments/assets/2a0c7d82-44a7-4add-9c7d-60cb49b56977)

| Button                    | Skills           | Servants                                                                |
|---------------------------|------------------|-------------------------------------------------------------------------|
| [Choices (2)](#choices-2) | 1st, 2nd and 3rd | Kukulkan, UDK-Barghest, Dante Alighieri, Ryougi Shiki (Summer)          |
| [Choices (3)](#choices-3) | 1st and 3rd      | Van Gogh (Miner), Kishinami Hakuno, Shizuki Soujuurou, Charlotte Corday |
| [NP Type (2)](#np-type-2) | 3rd              | Emiya, BB Dubai                                                         |
| [NP Type (3)](#np-type-3) | 2nd              | Space Ishtar                                                            |
| [Transform](#transform)   | 3rd              | Mélusine, Ptolemaios                                                    |

On the choice screens, the Servant buttons at the bottom only change the labels of the option buttons, so you can see what each option does. They don't change the command.
The exception is the [2nd skill with Choices (2)](#choices-2-on-the-2nd-skill).

### Choices (2)

Pick `Option 1` or `Option 2`.

- **Kukulkan**, 1st and 3rd skill: Option 1 doesn't pay critical stars, Option 2 does.
- **UDK-Barghest**, 3rd skill: Option 1 keeps her NP AoE, Option 2 makes it Single Target.

![Kukulkan use option 1](https://github.com/user-attachments/assets/5b25221d-98d9-49a4-ade6-9c59ed6ae4f5)

![Updating Button labels for choices 2 option](https://github.com/user-attachments/assets/53f7d44b-9af8-4a49-a9ea-525e00eff1da)

![Kuku s1/s3](img/command-editor/kukulkan-s1-s3.webp)

![Barghest s3](https://github.com/user-attachments/assets/d8cfd999-d6b8-493e-b967-ec9751db1477)

#### Choices (2) on the 2nd skill

Here you must first select the Servant. The options stay disabled until you do.

- **Kukulkan:** "Don't use stars" or "Use stars", then choose the Servant to target.
- **Dante Alighieri:** "Paradise (Arts Up)" or "Inferno (Buster Up)".
- **Summer Shiki:** "Moonlight (AOE)" or "Sun (ST)".

![kuku s2](img/command-editor/kukulkan-s2.webp)

### Choices (3)

Pick one of 3 options.

- **Van Gogh (Miner)**, [1st skill](https://fategrandorder.fandom.com/wiki/Van_Gogh_(Miner)#First_Skill): Quick, Arts or Buster.
- **Kishinami Hakuno**, [3rd skill](https://fategrandorder.fandom.com/wiki/Kishinami_Hakuno_(Female)#Third_Skill): Sky, Earth or Man.
- **Shizuki Soujuurou**, [3rd skill](https://fategrandorder.fandom.com/wiki/Shizuki_S%C5%8Dj%C5%ABr%C5%8D#Third_Skill): Quick, Arts or Buster.
- **Charlotte Corday**, [upgraded 3rd skill](https://fategrandorder.fandom.com/wiki/Charlotte_Corday#Third_Skill): Arts, Crit Damage or NP Damage.

![Choice Three Option](https://github.com/user-attachments/assets/3eedd53f-d7ab-40ea-9e08-bc7dd1d55033)

![Updating Button labels for choice three option slot 3](https://github.com/user-attachments/assets/efff0a9c-ad4c-40e8-af36-40139a8269ca)

![Soujuurou](img/command-editor/soujuurou.webp)

### NP Type (2)

Emiya and BB Dubai can change their NP type with their 3rd skill. Pick the left or right option.

Only use it for an Emiya whose 3rd skill is fully upgraded. FGA can't check that, but you can make sure with [Friends Only](Support-Selection#friends) when Emiya is your support.

![Emiya's Third Skill Max Upgrade](img/command-editor/emiya-s3-max-upgrade.png)
![Emiya's Support Third Skill Max Upgrade](img/command-editor/emiya-support-s3-max-upgrade.png)

![Emiya and BB Dubai Options](https://github.com/user-attachments/assets/3c608461-9809-4c8d-851c-9c8bdcb5e0f1)

![Emiya](img/command-editor/emiya.webp)

### NP Type (3)

Space Ishtar's [2nd skill](https://fategrandorder.fandom.com/wiki/Space_Ishtar#Second_Skill) changes her NP to Quick, Arts or Buster.

![Updating Button labels for three targets option](https://github.com/user-attachments/assets/43997d9f-154b-4c7c-89e7-a2d405c154df)

![Ishtar](img/command-editor/ishtar.webp)

### Transform

Mélusine's [3rd skill at Ascension 1 and 2](https://fategrandorder.fandom.com/wiki/M%C3%A9lusine#Third_Skill) and Ptolemaios's [3rd skill](https://fategrandorder.fandom.com/wiki/Ptolemaios#Third_Skill) change the Servant's form during the battle.
`Transform` waits for the long animation and makes FGA recognize the new face cards. Without it, [Servant Priority](Card-Priority#servant-priority) breaks for the rest of the battle.

![Mélusine/Ptolemaios Option](https://github.com/user-attachments/assets/2b224ce2-48a6-4a21-9753-c328b207c7a2)

![Mélusine option](img/command-editor/melusine.webp)

- **Mélusine** only transforms once. Use the normal 3rd skill for every later use, for example `c` when she is in the 1st position. If she starts the battle in Ascension 3, don't use `Transform` at all.
- **Ptolemaios** transforms on every use, so always use `Transform`.

# Enemy targeting

Enemies are numbered too. Selecting an enemy adds a target change to the command. Like in FGO, only one enemy can be targeted at a time.

![Battle Configs - FGO to FGA Command mapping | Enemy Targeting](img/command-editor/enemy-targeting-fgo.jpeg "FGO to FGA Command mapping | Enemy Targeting")![Battle Configs - FGA Command | Enemy Targeting](img/command-editor/enemy-targeting-fga.jpeg "FGA Command | Enemy Targeting")

![Battle Configs - FGA Command | Enemy Targeting](img/command-editor/enemy-targeting.webp "FGA Command | Enemy Targeting")

# Noble Phantasms

Tap **Attack**, then the Servants whose NPs to use. They're used in the order you tap them.

![Battle Configs - FGO to FGA Command mapping | Noble Phantasm](img/command-editor/noble-phantasms-fgo.jpeg "FGO to FGA Command mapping | Noble Phantasm")
![Battle Configs - FGA Command | Noble Phantasm](img/command-editor/noble-phantasms-fga.jpeg "FGA Command | Noble Phantasm")

**Cards before NP** plays 1 or 2 face cards before the NPs.

![Cards before NP](img/command-editor/cards-before-np.png)

The remaining face cards are picked by [Card Priority](Card-Priority).

# Master skills

Master skills work the same for every Mystic Code: `j`, `k` and `l`. Like Servant skills, long-press one to add it without a target.

![Battle Configs - FGO to FGA Command mapping | Mystic Codes](img/command-editor/mystic-code-fgo.jpeg "FGO to FGA Command mapping | Mystic Codes")

![Battle Configs - FGA Command | Mystic Code](img/command-editor/mystic-code-fga.jpeg "FGA Command | Mystic Code")

## Order Change

For Mystic Codes whose 3rd skill is Order Change, such as the Plugsuit or the Chaldea Combat Uniform, use **Order Change / Plug-suit** instead of `l`.
Pick the Starting Member to swap out and the Sub Member to swap in.

![Battle Configs - FGA Command | Mystic Code - Plugsuit](img/command-editor/mystic-code-plugsuit.png "FGA Command | Mystic Code - Plugsuit")

![Order Change](img/command-editor/order-change.png)

# Command Spells

The `CS` button adds a Command Spell that fully charges one Servant's NP gauge. It asks which Servant to charge.
Only the NP charge is supported, not the HP restore.

The number on the button is how many Command Spells the command can still use. You can hold at most three, so a config can use at most three. Deleting a Command Spell entry gives one back.

FGA can't read how many Command Spells your account has. If there are none left when the script gets there, it stops with "Ran out of Command Spell(s)".

# Waves and turns

![Battle Configs - FGA Command | Wave and Turn options](img/command-editor/wave-and-turn-options.jpeg "FGA Command | Wave and Turn options")

After the skills and NPs of a turn, tap Attack and choose how to continue:

- **Next Wave:** wait for the next wave. The wave counter is in the top right in FGO.

  ![Battle Configs - FGA Command | Wave](img/command-editor/wave.jpeg)

  Everything you add afterward is only used in the next wave, so check your command for mistakes.

  ![Battle Configs - FGA Command | Next Wave Symbol](img/command-editor/next-wave-symbol.jpeg "Next Wave Symbol")

- **Next Turn in same wave:** for waves that take more than one turn.

  ![Battle Configs - FGA Command | Next Turn Symbol](img/command-editor/next-turn-symbol.jpeg "Next Turn Symbol")

  ![Battle Configs - FGA Command | Next Turn Symbol](img/command-editor/next-turn-symbol-2.jpeg "Next Turn Symbol")

The Command Editor shows the current wave and turn.

![Main menu](img/command-editor/main-menu.png)

![Attack Menu](img/command-editor/attack-menu.png)

## Raid battles

Raid battles often have only 1 wave, so use **Next Turn in same wave** instead of Next Wave.

![Raid](img/command-editor/raid.jpeg)

![Raid Option](img/command-editor/raid-option.png)

Also turn on the [Raid Turn Delay](Battle#raid).

# Editing a command

- Tap an entry in the history to insert new actions after it.
- Select a committed attack entry in the history to see a one-line summary below it and tap **Edit** to change that attack in place while keeping its turn or wave boundary (`,` / `,#,`).
- **Delete selected** removes the selected entry, **Clear** removes everything.
- **Done** saves the command.

# Command text format

You can also type a command as text in the battle config. This is the format the Command Editor produces:

| Text                        | Meaning                                                |
|-----------------------------|--------------------------------------------------------|
| `a` to `i`                  | Servant skills                                         |
| `j`, `k`, `l`               | Master skills                                          |
| `1`, `2`, `3` after a skill | Target Servant, e.g. `b1`                              |
| `4`, `5`, `6`               | NPs of the Servants on the field                       |
| `t1`, `t2`, `t3`            | Target an enemy                                        |
| `n1`, `n2`                  | Cards before NP                                        |
| `x12`                       | Order Change: swap Starting Member 1 with Sub Member 2 |
| `o1`, `o2`, `o3`            | Command Spell: charge a Servant's NP                   |
| `0`                         | Do nothing this turn                                   |
| `,`                         | Next turn in the same wave                             |
| `,#,`                       | Next wave                                              |

Special skills use these targets after the skill: `7` and `8` for [NP Type (2)](#np-type-2), `[Np3A]` to `[Np3C]` for [NP Type (3)](#np-type-3), `M` for [Transform](#transform), `[Ch2A]` and `[Ch2B]` for [Choices (2)](#choices-2), `[Ch3A]` to `[Ch3C]` for [Choices (3)](#choices-3).

Older NP Type (3) choices saved as `1`, `2` or `3` are indistinguishable from regular Servant targets. Re-select NP Type (3) in the editor to enable NP color refresh for those skills.
Several targets in a row go in brackets, e.g. `b([Ch2A]1)` for Kukulkan's 2nd skill without stars on Servant 1.

## FGA-PO: strict face-card order

In the graphical Command Editor, open **Attack** with **no** Servant NP selected, then turn on **Exact 3-card order** (ⓘ for details).
Pick **Target: Any** or **#1–#6** (original party position; still tracked after Order Change), build three removable Quick / Arts / Buster slots, and confirm **Next turn** or **Next wave**. There is no separate strict-order mode chip outside this flow. Save the command when finished.

The equivalent plain-text syntax in the command editor is:

```text
&qab
&1qab
&2bqa
&3abb
&bbb
```

- `&` starts a strict face-card order.
- An optional single digit `1` through `6` selects the servant in the **original** party order. Position is not the on-screen location after an Order Change.
- Exactly three letters `q` (Quick), `a` (Arts), `b` (Buster) follow.
  Uppercase letters are also accepted; the graphical editor serializes lowercase.
- A strict order terminates the current turn. Keep previous skill commands before it and use the usual delimiters (`,` next turn; `,#,` next wave) after it.
- Do not combine strict order with an NP or cards-before-NP command in the same turn.
- The order is literal; it is not a color ranking. `&1qab` requires Q, A and B from the original party member #1, even when other servants' cards are available. If the selected owner cannot be identified, or any required card is missing, the run stops rather than choosing another card. Without a digit, owner identity is not a condition. There is no implicit fallback or shuffle for strict orders.
- Normal attack priority retains its previous behavior on every turn without an FGA-PO card-selection token.
- Strict order is restricted to MediaProjection screen capture and Accessibility gestures. Disable root screenshots and Shizuku before running a configuration containing strict order.
- Strict owner selection depends on positive recognition of the original party member. If a backline servant enters for the first time after an Order Change and their portrait cannot be matched positively, the operation stops. Transformed portraits that cannot be matched positively also fail safely.
- Strict selection uses the currently visible card color, not the small transformation marker. The marker alone is neither an Arts label nor evidence of who owns the card.
- The compatible subset of FGA-Modified syntax is limited to three face-card colors (for example, `&qab`). Its `&?` fallback, `p`, and NP choices `4/5/6` are not supported in this strict command.

Example: select party member 2's QAB on the first turn, then BBB in the same wave regardless of owner, then party member 1's BQA on the next wave:

```text
&2qab,&bbb,#,&1bqa
```

The configuration screen also offers a text-editor entry point. Its copy action copies the **saved** command; the paste action replaces only the current draft and does not save until you confirm it. Invalid commands are rejected on save. Imports and exports keep using the existing skill-command string, so no new storage keys are needed. A configuration that contains FGA-PO card-selection commands is FGA-PO-specific: unmodified FGA versions may reject the new syntax. Configurations without these commands retain their existing format.

### 日本語での使い方

コマンドエディターの「Attack」で宝具を選ばない状態にすると **3枚のカード順を指定**（ⓘで説明）が表示されます。オンにし、**対象: 指定なし / #1〜#6** と削除可能な Q/A/B スロット3枚を組み立て、**次のターン** または **次のウェーブ** で確定します。別の厳密指定モード切替はありません。コマンド全体を保存してください。

例えば、青子が編成時の1番なら `&1qab` で青子のQuick → Arts → Busterの3枚に限定します。対象や色が不足・識別不能なら、別のカードで代用せず停止します。FGA-POのカード選択コマンドを指定しないターンは通常の優先順位を使用します。厳密指定は3枚の通常カードを選ぶ機能で、同じターンの宝具指定とは併用できません。通常カード・所有者の認識精度は画面画像に依存するため、実際の画面での確認は別途必要です。初回登場の控えや変身後の画像を確実に照合できない場合は停止します。カードの現在色は画面のQ/A/Bを使い、交換アイコンだけで色や所有者を決めません。厳密指定を使う際はrootスクリーンショットとShizukuを無効にし、画面キャプチャ（MediaProjection）・ユーザー補助を使用してください。

## FGA-PO: per-servant color priority (not strict)

Use the text editor to specify a nonstrict color ranking for selected servants on a particular turn:

```text
~1qab2abq
4~1qab
```

- `~` begins a terminal preference token containing one or more groups of an original party position digit (1–6) and a three-color permutation. Use each of Q, A, B exactly once in each group; duplicate positions are rejected.
- `~1qab2abq` prefers Quick, Arts, Buster for original party member 1 and Arts, Buster, Quick for member 2.
- Existing servant priority is used to rank servant groups; servants without a specified color ranking use the existing card priority. Chain priority, rearranging, NP/NP spam and normal fallback still apply.
- This is **not** an exact card order or exclusive owner constraint. If cards are missing or owner recognition fails, normal card selection may choose substitutes. For exact order and an exclusive owner use `&` instead.
- The token must be last in its turn and may immediately follow an ordinary NP/card-before-NP attack; for example, `4~1qab`. Do not combine it with `&` in the same turn.
- The Attack screen shows a compact removable **Color priority: #1 Q → A → B** chip for an existing `~` token. Remove it before switching to NP Transform or exact order. Human-readable turn summaries also appear below the command history and on the Battle Config screen. Edit the ranking itself in the text editor. Export/import preserves its existing string representation. The graphical editor may canonicalize positional ordering and color letter case when saving.
- Like strict order, this feature uses MediaProjection screen capture and Accessibility only; disable root screenshots and Shizuku.

### 日本語

サーヴァント別カード色優先はテキストで編集します。Attack 画面には **色優先: #1 Q → A → B** のように表示されます。変身宝具や3枚指定に切り替える場合は先にこのチップを削除します。履歴下や周回設定画面では読みやすい要約が出ます。`~1qab2abq` は編成時1番をQ→A→B優先、2番をA→B→Q優先に設定します。各番号（1〜6）は重複不可で、Q/A/Bを各1文字ずつ指定します。厳密指定ではないため代用カードが選ばれる場合があります。厳密に限定するなら `&1qab` を使用してください。ターン末尾に配置し、`4~1qab` のように直前の宝具指定は可能です。優先順位の変更はテキスト編集から行います。rootスクリーンショット・Shizukuを無効にしてください。

## Personal Order: transforming NP and strict QAB

On JP, Aoko starts with Q/A/A/B/B and Super Aoko has Q/A/A/A/B. Only the marked
Buster changes to Arts. The mark can appear in any slot: a marked **Buster is Buster now**,
a marked **Arts is Arts now**, and Quick does not change. You do not need an icon image.
Older configuration files remain readable; the retired icon toggle has no effect. An icon stored by an earlier experimental build is left untouched in private no-backup storage; it is no longer opened, exported, or used for matching.

For an NP used by field position 1 with Aoko originally in party position 1, use
`4^1`. The graphical attack editor and the text editor support this command. On the **next turn** use `&1qab` for her three face cards
in Quick → Arts → Buster order. NP positions 2 and 3 use `5` and `6`. Do not combine
the transforming NP and strict order on the same turn. Cards that are absent, unreadable,
or not positively attributed to the selected owner are not replaced with guessed cards.

### Set up once, then start normally

Example: Aoko starts in original party position 1 and uses the NP at field position 1.

* In the graphical editor, open **Attack** and tap **Servant 1 NP** (or 2/3). With exactly one NP selected, turn on **NP Transform** (? for deck counts and Accessibility requirements). Confirm **Start: #N** (auto-filled from a prior Order Change, with **(swapped)** when members were exchanged; override 1–6 manually if needed).
* Choose **Card priority** (`4^1`) or **Q → Unchanged B** (`4^1!qb`; locks **Cards before NP** to 0). Tap **Next Turn** or **Next Wave** to commit the row, then **Done** on the main editor to save. For QAB on the following turn, leave NPs unselected, enable **Exact 3-card order**, set **Target** to the original party slot, and pick Q, A, B.
* Select a committed attack in the history to edit it: a one-line summary appears and **Edit** opens the Attack screen. **Apply** replaces that row in place while preserving `,` / `,#,` boundaries. If the same turn already has another attack or trailing actions, a dialog rejects the replacement.
* Wave/Turn counters reflect the edited or inserted position; summaries appear below the history and in Battle Config. Transforming NP, exact 3-card order, and servant-specific color priority require MediaProjection and Accessibility. Turn off root screenshots and Shizuku, then restart the service if settings changed.

The equivalent two turns in the text command editor are:

```text
4^1,&1qab
```

The comma means **next turn in the same wave**. If the NP turn clears wave 1, use
`4^1,#,&1qab` for QAB on the first turn of wave 2. For either example, turn off
other servants’ automatic NPs for the transformation wave; only Aoko’s NP may be selected on that turn.

Start the usual battle run. On the next stable battle screen FGA re-reads the changed
form in the same party slot. This works the same for an owned or a borrowed member; no
screenshots to register and no special confirmation at the start of each quest.
Plain ^ commands do not predict card colors during the NP turn. If a replacement, an
ambiguous match or a missing Q/A/B prevents strict selection, the run stops instead
of using another member’s cards. Old locally registered images are neither opened,
deleted nor exported by the new command. Use MediaProjection + Accessibility as before.

### Aoko: NP → Quick → the Buster that stays Buster

With one NP selected and **NP Transform** on, pick **Q → Unchanged B** instead of **Card priority**, then **Next Turn** or **Next Wave** and save. In the text editor, change only the NP turn to `4^1!qb`. For three one-turn waves, the attack-only example is `4^1!qb,#,&1qab,#,&1qab`.
Keep skills before each attack. The NP is first; other servants’ automatic NP repeat is ignored for that attack.
Aoko’s Quick and **both** Busters must be identifiable, with an exchange mark on exactly one Buster. The unmarked Buster is tapped last. If cards or the mark cannot be verified, the run stops without tapping substitutes.

### 日本語：青子の宝具変身

1. コマンド編集で「Attack」を開き、**サーヴァント 1 宝具**〜**3 宝具** から1つ選びます。**変身宝具**（? で説明）をオンにし、**開始時: #N**（オーダーチェンジ後は自動推定、**(交代)** 表示あり）を確認します。**通常優先**（`4^1`）か **Q → 変化しないB**（`4^1!qb`）を選び、**次のターン**／**次のウェーブ**で履歴に追加します。次ターンのQABは宝具未選択で **3枚のカード順を指定**、対象を元編成番号にして Q/A/B を指定します。メインの **保存** で確定します。テキストでも `4^1` と `&1qab`、`4^1,#,&1qab` など同じ意味です。変身ウェーブでは他メンバーの宝具リピートを「なし」にしてください。
2. 周回はいつもどおり開始します。`^` と `&` の番号は**元の編成位置**です。
3. 履歴で確定済みの攻撃を選ぶと要約が出て **編集** から **更新** で同じ行を置き換えられます（区切り `,` / `,#,` は維持）。同じターンに別攻撃や後続があるとダイアログで拒否されます。Wave/Turn は編集・挿入位置を反映し、要約は履歴下と周回設定にも表示されます。

通常青子はQ1・A2・B2、スーパー青子はQ1・A3・B1。マーク付きBはB、マーク付きAはA、Qは変わりません。

**宝具→Q→変化しないB**：変身宝具オンで **Q → 変化しないB** を選び、宝具前0枚のまま確定します。テキストなら `4^1!qb`。例 `4^1!qb,#,&1qab,#,&1qab`。

実行前は MediaProjection とユーザー補助を有効にし、rootスクリーンショットと Shizuku をオフにしてください。
