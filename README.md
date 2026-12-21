# Borasisi-Pabu-Addon by HACKPATATO

A client-side [Meteor Client](https://meteorclient.com/) addon for Minecraft Java Edition.
Open the **Borasisi-Pabu** category in Meteor to configure these modules.

| Module | What it does | Default behavior |
| --- | --- | --- |
| [AutoSorter](#autosorter) | Moves items between your inventory and registered storage | Previews transfers without moving items |
| [AutoTrader](#autotrader) | Repeats a selected villager or wandering trader offer | Empty whitelist and one purchase per session |
| [ArmorAlert](#armoralert) | Warns about low armor and Elytra durability | Local warnings at 20% and 10% |
| [CryptMessage](#cryptmessage) | Exchanges encrypted messages with players who share a key | Encrypts messages starting with `!crypt ` |
| [AutoWither](#autowither) | Builds one Wither structure at a selected site | Requires a preview and separate final confirmation |
| [ContainerSearch](#containersearch) | Finds matching slots in open storage | Searches names and item IDs in storage only |
| [Hitmarkers](#hitmarkers) | Shows confirmed hits at the crosshair | Mint chevrons for 220 ms, sound off |
| [ExtraCraft](#extracraft) | Repeats an unlocked crafting recipe | Preview only, no shortcut assigned |
| [AutoReply](#autoreply) | Sends private replies to selected players | Signed whispers from Meteor friends only when enabled |

## Installation

This build targets Minecraft **26.3**, Fabric Loader **0.19.5**, Meteor Client
**26.3-SNAPSHOT** and Java **25**.

1. Install Fabric Loader and place the matching Meteor Client JAR in your Minecraft instance’s `mods` folder.
2. Download the addon JAR from [Releases](https://github.com/hackpatato/Borasisi-Pabu-addon/releases) or [build it locally](#build-and-test).
3. Remove any previous copy of the addon, including `addon-template-0.1.0.jar`, before adding `Borasisi-Pabu-Addon-0.2.0.jar` to the same folder.
4. Launch the Fabric profile. With Meteor’s title screen credits enabled, look for **Borasisi-Pabu-Addon by HACKPATATO**.

## AutoSorter

Open **Borasisi-Pabu → Auto Sorter** in Meteor. The module starts disabled. Assign
a registration key, enter a destination group (letters, digits, underscores
and hyphens), enable the module and press the key while aiming at a reachable
chest, trapped chest or barrel. Press again to remove the registration.
Both halves of a double chest share one registration. Registrations use the
save ID or server address, dimension, position and storage type.

Open each registered container manually. Preview reports a plan locally.
Choose Put to deposit or Pull to withdraw on subsequent opens. Turn off
Inventory Tweaks and Auto Replenish while sorting. Any other inventory click
interrupts the session. Wait for completion before closing the screen.

Use one rule per line, for example

```text
stone 10 16 64 minecraft:cobblestone
wood 5 0 32 #minecraft:logs
books 20 0 1 =minecraft:enchanted_book
```

The fields are destination group, priority, quantity to keep when depositing,
target total when withdrawing, and selector. Higher priority wins, then the
first matching line. Counts apply to the rule across eligible inventory slots.
A leading equals sign compares item and components with the offhand sample.
The offhand, equipment, protected hotbar and protected item types are excluded
from both transfers and counts. For example, if birch logs are protected,
they do not count toward the keep or pull target for `#minecraft:logs`.
Pull skips a stack
if there is insufficient space to return the entire stack after interruption.

Only use on trusted vanilla-style storage screens. A chest menu does not
identify its block position. Matching relies on the preceding interaction,
menu size and initial synchronization. Server plugins can substitute menus.
If synchronization fails, inspect the cursor before closing the screen.


## AutoTrader

In **Borasisi-Pabu → Auto Trader**, add one rule per line before enabling the
module. Whitelist starts empty. All explicitly permits every affordable
offer except those spending protected resources.

```text
emerald*12 book*1 enchanted_book*1 unbreaking*3
emerald*1 - bread*3
```

The first two fields set maximum payment quantities at the current effective
price. A dash means no second payment. The third field requires an exact
output quantity. The optional fourth field gives an enchantment and minimum
level. Prefix the output with `=` to require the same components as an
offhand sample. Whitelisted enchanted books need an enchantment or a sample.

Open a merchant with empty payment slots and cursor. Optional Auto Open
tries the trader under the crosshair once on activation using normal reach.
The first eligible offer is fixed for this screen. The default limit is one
purchase. Target Output caps the number of items bought in this session.
The module stops on price or offer changes, inventory conflicts, insufficient
space, manual interaction or a sync timeout. Reopen the screen to start
another session. Auto Close applies when a purchase limit is reached.
Disable Inventory Tweaks and Auto Replenish while trading.

Vanilla can fill payment slots from any inventory stack, including hotbar
items. Protect payment types you want to keep. Check the cursor and unused
payments after interruption.

## ArmorAlert

Enable **Borasisi-Pabu → Armor Alert** to monitor head, chest, leg and foot gear,
including Elytra. Low and critical warnings default to 20% and 10% remaining.
Monitoring pauses if Critical is greater than or equal to Low. A newly
equipped low item can trigger an immediate warning.

Alerts stay local. Choose chat, a Meteor toast or both and optionally enable
sound and recovery messages. Repeat defaults to zero (off). Cooldown applies
per player, equipment slot and severity, so a low warning will not delay the
first critical warning. Timers use 20 client ticks per second.

Friends and Others are separate opt-ins. Visible players are checked every
ten ticks. Only explicit damage data on their client-side equipment is used.
Remote notifications omit numbers. A server can hide or alter equipment
data, and missing damage data can prevent a recovery notice.

## CryptMessage

Enable **Borasisi-Pabu → Crypt Message** and follow the
[profile setup guide](CRYPTMESSAGE.md#using-the-module). Exchange keys
outside Minecraft. Profiles are cleared when you disconnect or disable the
module. Bouncy Castle 1.87 is bundled for Argon2id password profiles.

In Prefix mode, type `!crypt hello` to encrypt `hello`. Ordinary chat remains
public. Commands and private-message commands are outside this protection.
Read the [privacy and compatibility limits](CRYPTMESSAGE.md#limits) before use.

## AutoWither

**A summoned Wither can destroy blocks and harm nearby entities.** Use an
isolated test world on a difficulty above Peaceful.

1. Bind two different keys for **Build Key** and **Confirm Key**. Put four
   Soul Sand or Soul Soil blocks and three Wither Skeleton skulls in the
   hotbar. Mixed materials and split stacks are supported.
2. Choose **Upright** or **Flat**. Face the site and aim at the top of a
   solid floor block under the stem. Flat mode requires floor support below
   all seven placements and extends the skull row toward you.
3. Enable Auto Wither and press Build Key to preview the layout. The red
   outline marks the last skull. Stay still and press Build Key again to
   place the four soul blocks and the two outer skulls.
4. Wait for the final warning. Press Confirm Key to summon, or disable the
   module to leave the structure unfinished. Each prompt expires after
   30 seconds at 20 ticks per second.

The module uses the hotbar and restores the original selection after each
interaction. Movement, a competing inventory action, an obstructed site or
a timeout stops the attempt. Disable Inventory Tweaks and Auto Replenish
before building. A stop leaves placed blocks in the world. Inspect the site
before restarting. With One Shot off, another build still needs a new
manual selection.

## ContainerSearch

Enable **Borasisi-Pabu → Container Search** and open a chest, double chest,
barrel, ender chest or shulker box. Click the search field beside the
inventory label or press **Ctrl+F**. Type part of a display name or an item
ID such as `minecraft:oak_log`. The number counts matching slots, including
duplicates. Search only changes the display.

- **Right-click** the field to clear it. **Enter** or **Escape** releases
  keyboard focus and keeps the results. Press Escape again to close storage.
- **Include Inventory** extends the search to your inventory and hotbar.
  **Remember Query** keeps the text across screens until disconnect or disable.
- **Include Tags** enables searches such as `#minecraft:logs`.
  **Include Components** matches component IDs such as `@minecraft:custom_name`.
  It does not inspect arbitrary component values.
- Matching ignores case by default. Adjust the highlight color, dimming
  and match count in module settings.

## Hitmarkers

Enable **Borasisi-Pabu → Hitmarkers**. Two small chevrons appear beside the
crosshair when the server reports damage from your attack. Adjust Duration
(milliseconds), Scale, Color (including opacity), Fade and Sound. Players,
Mobs and Projectiles are enabled by default. Repeated hits refresh one marker.

Melee hits require an attack on the same target within the last second.
Arrows and thrown tridents must still be identifiable as yours when damage
arrives. Missing damage events, long latency, secondary sweep targets and
projectiles removed early can result in no marker. The packet does not
report the amount of health lost. There is no estimated-hit mode.

## ExtraCraft

1. Open **Borasisi-Pabu → Extra Craft** and bind **Start Key** to a spare
   keyboard key. Use a shortcut you will not type in the recipe book.
2. Set **Output** to an item ID such as `minecraft:crafting_table`. If
   multiple unlocked recipes produce it, set **Ingredient** to an item ID
   that distinguishes one recipe. For example, `minecraft:oak_planks` can
   distinguish a stick recipe from the bamboo variant. The server may
   still use any permitted plank type, including stacks in your hotbar.
3. Enable the module. Open your survival inventory (2×2) or a crafting
   table (3×3) with the grid and cursor empty. Press **Start Key** in
   **Preview** to see the expected output, ingredients and estimated
   batch count within the session cap in local chat. Preview moves nothing.
4. Disable Auto Sorter, Auto Trader, Inventory Tweaks and Auto Replenish
   before crafting. Choose **Once** for one batch, **Amount** for up to
   the configured number of batches or **Repeat** to continue until the
   session cap or an earlier stop. Press **Start Key** on the crafting
   screen to begin. One batch can produce multiple items.
5. Press the key again to stop. A manual inventory click, screen change or
   sync timeout also stops the session. A request already sent can still
   finish. Inspect the grid before restarting.

Minecraft 26.3 sends session-specific recipe display IDs. ExtraCraft
resolves your item IDs against the current recipe book and requires one
matching shaped or shapeless recipe with known ingredients and one fixed
result. It checks the actual output and ingredients before collecting a
batch. Modified ingredients can prevent crafting. Leave room for both
the output and returned items such as buckets. Server-specific recipes
and menus are unverified.

## AutoReply

Configure **Borasisi-Pabu → Auto Reply** before enabling it. Once enabled,
it sends a private message automatically when a Meteor friend whispers to
you. Add other players by exact account name under **Allowlist**, one per
line. Friends take priority when both lists match. Set **Friend Reply** and
**Allowlist Reply** separately. A blank reply skips that group.

- **Away Only** requires an unfocused game window. It starts off.
- **Mentions** optionally matches a public `@YourName` or a case-insensitive
  literal **Trigger** of up to 48 characters. Replies still go privately.
- Each reply begins with `[AutoReply]`. Reply text can contain up to 200
  characters. Avoid secrets. These commands are outside CryptMessage
  encryption and the server can read them. Selectors, control characters
  and recognized CryptMessage or automatic reply markers are rejected.
- Defaults allow one reply every 10 seconds globally, one per sender every
  120 seconds and 10 total per connection or activation. Repeated identical
  requests from one sender are ignored. Only one reply can wait for the
  next client tick. Disabling or disconnecting clears pending work.
- **Server Commands** accepts one address and alias per line, for example
  `play.example.org tell`. The default is `msg`. Only a vanilla-style
  `msg` command and its `tell` or `w` redirects are supported. If the
  command is unavailable, the module sends nothing.

Only use this on trusted servers. The module checks signed player messages
and the current player list. It skips system text, unsigned or filtered
messages, messages with replacement content and recognized CM1 frames.
Plugin-formatted whispers may be ignored. Servers control chat types and
command behavior. Third-party bots without recognizable markers may receive
a reply within the configured limits.

## ChorusControl availability

ChorusControl is unavailable on the standard Minecraft 26.3 protocol.
The player position packet has no cause field. The chorus sound follows
the position update and carries no matching teleport ID. Holding the next
update after eating could delay an unrelated correction. The previous
landing marker was removed. The addon leaves teleport handling unchanged.

## Build and test

With JDK 25 installed, run the Gradle wrapper from the repository root.

```sh
./gradlew build
```

On Windows, run `gradlew.bat build`. The output is
`build/libs/Borasisi-Pabu-Addon-0.2.0.jar`.

The build runs nine offline checks. To run them separately, use
`./gradlew checkSortPlan checkTradePlan checkArmorState checkChatFrames checkWitherPlan checkContainerQuery checkHitTracker checkCraftPlan checkReplyPolicy`.
AutoReply delivery, ExtraCraft screen interactions, hitmarker rendering,
multiplayer synchronization, server-specific menus and signed chat still
need testing on the intended server.

## License

The project uses the [BSD 3-Clause License](LICENSE).

### secret!
*{yeah ı used codex .}*