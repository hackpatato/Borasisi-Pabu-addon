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
| [ChorusControl](#choruscontrol) | Marks your landing after eating Chorus Fruit | Shows a purple marker for 60 ticks |

## Installation

This build targets Minecraft **26.3**, Fabric Loader **0.19.5**, Meteor Client
**26.3-SNAPSHOT** and Java **25**.

1. Install Fabric Loader and place the matching Meteor Client JAR in your Minecraft instance’s `mods` folder.
2. Download the addon JAR from [Releases](https://github.com/hackpatato/Borasisi-Pabu-addon/releases) or [build it locally](#build-and-test).
3. Remove any previous copy of the addon, including `addon-template-0.1.0.jar`, before adding `Borasisi-Pabu-Addon-0.1.0.jar` to the same folder.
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
The offhand, equipment and protected hotbar are excluded. Pull skips a stack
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

## ChorusControl

Enable **Borasisi-Pabu → Chorus Control**, eat a Chorus Fruit and move away
from the landing point to see the diamond and four corner marks at your feet.
Enable **Tracer** for a line back to that point. You can change both colors
and adjust **Duration** in ticks.

This is a **post-teleport marker**. Minecraft 26.3 applies the server's
position before acknowledging it. The module leaves that exchange unchanged
and offers no advance preview, confirmation key or cancellation.

The module waits up to **6 ticks** after you finish eating for a single
teleport acknowledgement and a matching chorus sound at the destination.
Adjust **Timeout** if needed. Servers that suppress the sound or change the
event order may produce no marker. Another teleport, a world change,
disconnecting or disabling the module clears the marker.

## Build and test

With JDK 25 installed, run the Gradle wrapper from the repository root.

```sh
./gradlew build
```

On Windows, run `gradlew.bat build`. The output is
`build/libs/Borasisi-Pabu-Addon-0.1.0.jar`.

The build runs seven offline checks. To run them separately, use
`./gradlew checkSortPlan checkTradePlan checkArmorState checkChatFrames checkWitherPlan checkContainerQuery checkChorusTracker`.
Chorus teleport rendering, multiplayer synchronization, server-specific menus and signed chat still
need testing on the intended server.

## License

The project uses the [BSD 3-Clause License](LICENSE).

### secret!
*{yeah ı used codex .}*