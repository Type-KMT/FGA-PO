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

| Button | Skills | Servants |
|---|---|---|
| [Choices (2)](#choices-2) | 1st, 2nd and 3rd | Kukulkan, UDK-Barghest, Dante Alighieri, Ryougi Shiki (Summer) |
| [Choices (3)](#choices-3) | 1st and 3rd | Van Gogh (Miner), Kishinami Hakuno, Shizuki Soujuurou, Charlotte Corday |
| [NP Type (2)](#np-type-2) | 3rd | Emiya, BB Dubai |
| [NP Type (3)](#np-type-3) | 2nd | Space Ishtar |
| [Transform](#transform) | 3rd | Mélusine, Ptolemaios |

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

  Everything you add afterwards is only used in the next wave, so check your command for mistakes.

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
- **Delete selected** removes the selected entry, **Clear** removes everything.
- **Done** saves the command.

# Command text format

You can also type a command as text in the battle config. This is the format the Command Editor produces:

| Text | Meaning |
|---|---|
| `a` to `i` | Servant skills |
| `j`, `k`, `l` | Master skills |
| `1`, `2`, `3` after a skill | Target Servant, e.g. `b1` |
| `4`, `5`, `6` | NPs of the Servants on the field |
| `t1`, `t2`, `t3` | Target an enemy |
| `n1`, `n2` | Cards before NP |
| `x12` | Order Change: swap Starting Member 1 with Sub Member 2 |
| `o1`, `o2`, `o3` | Command Spell: charge a Servant's NP |
| `0` | Do nothing this turn |
| `,` | Next turn in the same wave |
| `,#,` | Next wave |

Special skills use these targets after the skill: `7` and `8` for [NP Type (2)](#np-type-2), `M` for [Transform](#transform), `[Ch2A]` and `[Ch2B]` for [Choices (2)](#choices-2), `[Ch3A]` to `[Ch3C]` for [Choices (3)](#choices-3).
Several targets in a row go in brackets, e.g. `b([Ch2A]1)` for Kukulkan's 2nd skill without stars on Servant 1.

## FGA-PO: strict face-card order

In the graphical Command Editor, open **Attack**, turn on **Strict face-card order**, and choose three colors.
Choose the servant by their original party position (1–6), or choose **Any** if only color order matters.
Confirm **Next turn** or **Next wave**, then save the command. Other turns continue to use their own existing commands.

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
- The optional experimental JP card-change detector described below uses a locally imported icon; no FGA-Modified game image is included. Actual recognition of Super Aoko after transformation/card-color change remains unverified, and upstream Issue #2185 is not claimed fixed. Strict selection only succeeds when all requested effective colors and, if specified, owner identities are recognized.
- The compatible subset of FGA-Modified syntax is limited to three face-card colors (for example, `&qab`). Its `&?` fallback, `p`, and NP choices `4/5/6` are not supported in this strict command.

Example: select party member 2's QAB on the first turn, then BBB in the same wave regardless of owner, then party member 1's BQA on the next wave:

```text
&2qab,&bbb,#,&1bqa
```

The configuration screen also offers a text-editor entry point. Its copy action copies the **saved** command; the paste action replaces only the current draft and does not save until you confirm it. Invalid commands are rejected on save. Imports and exports keep using the existing skill-command string, so no new storage keys are needed. A configuration that contains FGA-PO card-selection commands is FGA-PO-specific: unmodified FGA versions may reject the new syntax. Configurations without these commands retain their existing format.

### 日本語での使い方

コマンドエディターの「Attack」画面で「カード順の厳密指定」をオンにし、Q/A/Bを3枚、希望の順に押してください。対象は編成時の番号（1〜6）で指定します。「指定なし」は色の順序のみを制約します。オーダーチェンジ後も編成時の番号を使用します。ターンまたはウェーブの確定後、コマンド全体を保存してください。

例えば、青子が編成時の1番なら `&1qab` で青子のQuick → Arts → Busterの3枚に限定します。対象や色が不足・識別不能なら、別のカードで代用せず停止します。FGA-POのカード選択コマンドを指定しないターンは通常の優先順位を使用します。厳密指定は3枚の通常カードを選ぶ機能で、同じターンの宝具指定とは併用できません。通常カード・所有者の認識精度は画面画像に依存するため、実際の画面での確認は別途必要です。初回登場の控えや変身後の画像を確実に照合できない場合は停止します。初期版では端末内画像による試験的なカード変化認識を使用できますが、FGA-Modifiedの専用画像は同梱しません。スーパー青子での変身後やカード固定時の認識は未検証であり、Issue #2185の解決を保証しません。厳密指定を使う際はrootスクリーンショットとShizukuを無効にし、画面キャプチャ（MediaProjection）・ユーザー補助を使用してください。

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
- The graphical command history displays and preserves the token; edit the ranking itself in the text editor. Export/import preserves its existing string representation. The graphical editor may canonicalize positional ordering and color letter case when saving.
- Like strict order, this feature uses MediaProjection screen capture and Accessibility only; disable root screenshots and Shizuku.

### 日本語

サーヴァント別カード色優先はテキストで編集します。`~1qab2abq` は編成時1番のカードをQ→A→B優先、2番をA→B→Q優先に設定します。各サーヴァントの番号（1〜6）は重複不可で、Q/A/Bを各1文字ずつ指定します。通常のサーヴァント優先順位・チェイン優先・並べ替え・宝具などは引き続き作用します。厳密指定ではないため、対象外のカードも選ばれる場合があります。対象・順序を厳密に限定するなら `&1qab` を使用してください。ターン末尾に配置し、`4~1qab` のように直前の宝具指定は可能です。グラフィカルエディターではこの指定を表示・保持しますが、優先順位の変更はテキスト編集から行います。rootスクリーンショット・Shizukuを無効にしてください。

## Experimental JP card-change icon detection and NP transformation marker

The reference [FGA-Modified v1.8.7](https://github.com/puruuun/FGA-Modified/tree/b70500e6b4388d3c382f8c001fefdf02b6841999)
uses a masked card-swap icon in the lower-right region beside the label, maps a positive
Buster/Quick icon match to Arts, and retains the original detected color.
This fork independently implements the same concept and region geometry, with a conservative
threshold of at least the existing default similarity (0.8) and a 0.1 uncertainty band.
The 0.1 band is uncalibrated, not measured on an actual Super Aoko screenshot; it deliberately
causes a stop rather than guessing near the threshold. A score below the uncertainty band
leaves the original label unchanged; this is an **uncalibrated assumption**, not proof of
absence of the icon. A wrong/cropped-at-wrong-scale template can cause false negatives.
No strict selection accuracy is guaranteed before actual positive and negative validation.
Native matching must still be validated
against positive and negative game images. Missing/invalid/uncertain evidence fails closed.
Original recognized label and effective selection color remain separate. Arts, stunned cards
and disabled mode are not converted. The normal detector remains unchanged when disabled.

### Local template

1. In the Battle Config command panel, use **Select or replace the local JP icon PNG**.
2. Choose an 8-bit RGBA PNG of the actual icon, at the existing 720p matching scale (game area
   720 pixels high). Size limits are 8–136 × 8–120 pixels, maximum 512 KiB.
   Fully opaque pixels are matched; surrounding pixels must be transparent and the retained
   pixels must have real grayscale detail, not a uniform fill. Do not use a full screenshot.
3. Enable **JP card-change icon detection (experimental)** only for the configuration you want.
   It is off by default. The template is stored once in this app's private no-backup directory,
   outside the shared SAF root and configuration export. No image is shipped or uploaded.
   **Remove local template for all battle configs** deletes that shared on-device copy.
4. Use the JP game screen, MediaProjection capture and Accessibility gestures only. Root,
   Shizuku and other servers are rejected for this opt-in capability.

A saved template status is not proof of valid game recognition. An import replaces an existing
template only after size, format, decoding and alpha-mask checks. Each run uses its own captured
template bytes; importing a different image during a run is not a supported calibration method.
The Boolean config preference can be exported; the image cannot. Import the image separately
on a new device. A config that enables the feature without a usable template stops before card
selection.

The next useful validation samples are private, full-resolution PNG screenshots, gathered
manually on the device and kept outside the public repository:

- three pre-transformation **Attack card-selection** screens with unmodified B/Q/A labels and
  no swap icon (at least one each for each visible color); no cards tapped;
- immediately after the transforming NP, one stable **battle screen** showing the changed
  portrait/NP state, and three stable **Attack card-selection** screens (ideally icon beside
  displayed Buster in one, Quick in one, and both changed plus ordinary cards in one);
- after card lock, two successive **Attack card-selection** screens across turns, before taps;
- at least two negative controls: a card with a different buff/affinity icon in the same
  lower-right region, and a stunned/immobilized card. Include all five face card positions
  if possible, a clean icon in multiple positions and a card from another servant.

This is a suggested 11-image set plus the tightly cropped transparent icon template, not a
requirement to publish any images. Preserve native dimensions (including letterboxing); avoid
JPEG/resized copies. Crop the icon after applying the app's game-area downscale to 720p, and
remove background, leaving the icon opaque. Redact any personal identifiers outside the
matching areas before sharing only if separately authorised. Runtime verification must
include both positive and negative matching scores and owner identification before using
strict selection. No actual game-derived calibration image is included in this PR.

NP transformation marker: in the text editor, `4^1` requests the NP of field position 1
and explicit verification of post-NP identity for original party member 1 (NP positions 2/3
use `5`/`6`). Do not combine with strict or priority card-selection tokens on that turn.
The graphical history preserves the marker; edit its value in the text editor.
Failure to verify the expected transformation stops the run.

### 日本語

周回設定のコマンド欄から日本版カード変化アイコンを端末内へ取り込みます。ゲーム領域を720pに縮小した状態のアイコンを切り抜いた、透過背景の8ビットRGBA PNG（8〜136×8〜120ピクセル、512KiB以下）が必要です。画像はアプリ内のバックアップ対象外領域に保存され、共有フォルダ・設定エクスポート・公開リポジトリには含めません。初期設定はオフです。有効時は日本版・画面キャプチャ・ユーザー補助のみを用い、画像不足・不正・曖昧な認識では停止します。宝具変身確認の指定はテキストで `4^1` と入力します。場の1番の宝具と元編成1番の対応・変身後の識別を確認できなければ停止します。

The NP marker additionally requires an explicit local before/after portrait pair for the
original party position. In the same command setup panel select position 1–6, choose both
PNGs, then save the pair. Both crops must be distinct, nonuniform, opaque 20×40 pixel,
8-bit PNGs (at most 64 KiB each). Select the actual ascension/form used in the run.
Incomplete, invalid or identical content cannot replace a saved pair. These pairs live
in the app's private no-backup directory, not the shared root, code or configuration exports.

For an actual pair, use the stable idle **battle screen** (Attack button visible, before and
after transforming NP, no NP animation, no card-selection screen, no overlay).
Use the existing `locations.battle.servantChangeCheckRegion(fieldSlot)` at 1440p game-relative
coordinates: x = `locate(slot.skill2()).x + 20`, y = 865, width 40, height 80.
With the existing 720p game-area scaling this is a 20×40 pixel crop. Both captures must
represent the same original party member, same field position and ascension. Keep a support
servant independently tracked in another slot for the guard, and retain native full-lineup
screens before and after privately for verification. A positive pre-form match to the
expected live slot is required; the alternate must positively and uniquely match the
observed new portrait. Missing or ambiguous evidence is not learned automatically.
The previously suggested screenshot set is not yet real-device evidence.

日本語：宝具変身用の前後画像も元編成1〜6の番号を選び、2枚選択して保存してください。変身前の通常青子・変身後スーパー青子の安定したバトル画面（Attackボタン表示、宝具演出やカード選択画面ではない）から、既存のサーヴァント変化照合領域をゲーム領域720pへ縮小し、20×40ピクセルの不透明な8ビットPNGとして切り抜きます。元編成・場の位置・再臨状態を合わせ、別枠に独立照合可能なサポートを配置します。欠落・曖昧な照合を自動学習で補いません。
