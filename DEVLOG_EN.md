# Devlog

Records every development change and test build.

## 1.3.6 — 2026-12-22

- Fixed: right-anchored overwide HUD content with an extreme negative `offsetX` could clamp the block's right edge to or beyond the left screen edge and become invisible; it now keeps `EDGE_PADDING` pixels visible inside the screen
- Adjusted: corrected the master switch config comment to state accurately that OFF disables the HUD, H screen, and collector rebuilds, while retained freeze state and Frozen List player snapshot refreshes continue in the background (no behavior change)

## 1.3.5 — 2026-12-22

- Fixed: with a right-side HUD anchor and content wider than the screen, the layout clamped the block incorrectly and pushed right-aligned rows off-screen; the right edge now stays visible and overflow is clipped from the left
- Fixed: Freeze Frame and Freeze List bypassed `tickCache` and rebuilt the list every frame; both modes now honor `tickCache`, tick version, config version, dirty rows, and the cached freeze mode
- Fixed: `ValidatedEditBox` committed invalid input before rolling it back, triggering the responder early, moving the cursor, and breaking the selection; input is now validated against the prospective text before anything is committed or the responder is notified

## 1.3.3 — 2026-12-17

- Adjusted: Freeze List now separates the true list-membership snapshot from current display settings; Freeze Frame stays absolutely frozen and ignores category switches, selection toggles, colors, and player-info display settings
- Adjusted: Freeze List, Freeze Sort, and non-frozen views now apply name colors, count colors and bracket style, player-info display settings, category switches, and individual picker enable/disable state in real time
- Adjusted: entries kept in a Freeze List snapshot survive becoming x0, turning italic on departure, or being hidden by category/selection filters, and can reappear when re-enabled; objects that appear after freezing are not added to the snapshot
- Fixed: departed italic players in Freeze List combine their frozen name, health, and distance values using the current player-info setting and current colors, while values remain frozen at the last reading

## 1.3.2 — 2026-12-17

- Fixed: exiting ghost rows were not counted toward player and other line limits, so hidden rows filled in early during exit animations and temporarily pushed the HUD past its configured line limits
- Fixed: the "remaining X" hidden count did not include live rows temporarily displaced while ghost rows occupied limit slots
- Fixed: the section limit-hide direction (Up/Down) was not respected when ghost rows took part in limit slicing
- Fixed: live rows pushed out of the visible area by ghosts kept an animation state, so disappearing while hidden could spawn extra phantom ghost rows
- Adjusted: line limits now apply uniformly to live rows plus ghost rows, with ghost rows holding their slots until the exit animation finishes
- Fixed: departed italic players in the frozen list ignored changes to the player-info display setting and kept showing the old snapshot segments; they now rebuild name, health, and distance visibility from the current setting while keeping the last frozen values and colors

## 1.3.1 — 2026-12-16

- Fixed: with "keep frozen state after leaving the full-screen list" enabled and Freeze List active, frozen player snapshots now keep updating in the background while the H screen is closed; if a player leaves, reopening the screen shows their last actual distance and health instead of the stale data from when the screen was closed
- Note: only Freeze List keeps updating frozen player snapshots in the background; Freeze Frame remains fully frozen, and Freeze Sort still only locks the ordering

## 1.3.0 — 2026-12-16

- Adjusted: players, entities, and dropped items that still exist in the world but are hidden by line limits, filters, or switches now appear instantly when they re-enter the visible list due to sorting or visibility changes, without playing an entrance animation
- Adjusted: only genuinely new detections play the fade/slide-in animation, and only genuinely disappeared objects play the exit fade
- Note: objects present on the previous state are tracked even while hidden, so hidden players that enter the top 10 due to distance changes snap into place without an entrance animation

## 1.2.23 — 2026-12-16

- Adjusted: swapped the settings footer buttons to Reset all on the left and Done on the right, avoiding accidental Reset all clicks when trying to close with Done
- Adjusted: the Reset all confirmation now uses the title "Reset all?" and the vanilla `selectServer.deleteWarning` body with the localized "Entity List HUD's current settings" target
- Added: reset confirmation title and warning target translations across all 27 languages, bringing the language key count to 145
- Added: the new Minecraft version porting and build guide `docs/VERSION_UPGRADE_GUIDE.zh-CN.md`
- Note: the 1.2.22 source and release stay unchanged; these changes ship as 1.2.23

## 1.2.22 — 2026-12-14

- Added: the ModMenu description translation key `modmenu.descriptionTranslation.entitylist` in all 27 languages
- Classical Chinese description: `方圆有界，所见皆录。`
- Adjusted: the `fabric.mod.json` fallback description now uses the lightweight HUD summary

## 1.2.21 — 2026-12-13

- Added: HUD player-section placement with Auto, Top, and Bottom. Auto follows the anchor: top/middle anchors put players on top, bottom anchors put them on the bottom
- Added: limit-hide direction with Up and Down. When other HUD rows exceed the line limit, choose whether the top or bottom rows are hidden; the default is Down
- Fixed: 1.21.x now includes the ModMenu Modrinth update checker, matching 26.x
- Adjusted: 1.21.1–1.21.10 settings headers now use a full-width centered layout like the native 26.x headers
- Fixed: `pack.mcmeta` resource-pack formats for 26.1.2, 26.2, and 26.4 now match their actual game versions
- Unified: source and Issues links in all versions now point to the new `Entity-List-HUD` repository
- Note: 1.21.x and 26.x now share the same features, settings, and 27 languages; 142 language keys after the additions

## 1.2.20 — 2026-12-13

- Stable release: the first stable release; version number changed from `b1.2.19` to `1.2.20` with no changes to code, features, or assets
- Builds: Minecraft 26.x (26.1.2, 26.2, 26.3, and 26.4) and 1.21.x (1.21.1 through 1.21.11)

## b1.2.19 — 2026-12-12

- Fixed: exiting rows free their slot immediately once fully transparent, leaving no blank rows; rows that exit mid-fade-in or mid-reversal are now also removed at their actual transparency end time
- Fixed: exiting player rows are now sorted by last distance and name, so several players exiting in succession no longer flip their order
- Fixed: added a 300 ms click guard when returning to the settings screen, the full-screen list, or opening the picker, so double-clicking Done/Cancel no longer accidentally triggers Reset All, a freeze button, or a picker row
- Fixed: the picker's rapid-click guard no longer swallows keyboard Enter/Space input
- Fixed: the Classical Chinese settings screen uses full-width Chinese colons
- Cleanup: removed the no-longer-used position animation easing and the old ghost index field

## b1.2.18 — 2026-12-12

- Fixed: exiting rows no longer keep a fixed old row index while fading out; they are now re-sorted by name width together with the currently live drop/entity rows
- Fixed: during heavy entry/exit churn, exiting rows with short names no longer drift faintly above rows with longer names
- Note: exiting rows still keep their slot and fade out; when their sort position changes they snap into place without a position animation
- Note: player rows are still sorted by distance and are unaffected by this drop/entity row width sorting

## b1.2.17 — 2026-12-12

- Removed: the remaining position transitions for player rows; player rows now also occupy real slots directly, with no more reposition animation
- Kept: fade-in/fade-out, exit dwell, and the last distance readout for player rows
- Note: all rows now play only fade-in/fade-out and horizontal slide; position changes snap directly into place

## b1.2.16 — 2026-12-12

- Removed: the collapse, make-room, and reposition animations for non-player rows; rows occupy their final slot on appearance and snap into place when the row count changes
- Kept: non-player rows' own fade-in/fade-out and horizontal slide; rows exiting with a count of 0 or that can no longer be detected keep their original slot and are removed only after the fade-out ends
- Note: the exiting row's dwell time now ends together with the fade-out, after which the remaining rows collapse instantly with no collapse animation
- Note: player rows still keep their own position transitions and are unaffected by these non-player row rules

## b1.2.15 — 2026-12-12

- Reworked: HUD row entry and exit are now two-stage; the list no longer collapses on the first frame of an exit
- Entry: existing rows first make room using "animation duration / 2"; once that completes, the new row fades/slides in over the full animation duration
- Exit: the exiting row keeps its original slot and fades out over the full animation duration; after the fade-out ends, the remaining rows collapse over "animation duration / 2"
- Adjusted: make-room, collapse, and whole-block displacement for bottom/middle anchors now uniformly use half the animation duration, roughly twice the speed of fade-in/fade-out
- Fixed: the list no longer collapses immediately during an exit, preventing exiting rows from overlapping new or remaining rows

## b1.2.14 — 2026-12-12

- Fixed: exiting rows no longer occupy a list layout slot; instead they stay at their last displayed position and fade out on their own
- Fixed: newly added rows and rows still in the list are no longer pushed around by exiting rows; new rows fade in at their true sorted position and exiting rows only cross-fade
- Note: when an exiting row briefly overlaps a new row, they cross-fade, avoiding the old slot pushing the rows below down and then bouncing them back

## b1.2.13 — 2026-12-12

- Classical Chinese: 设置→置设, 颜色→色, 聊天→議; the related hover tooltips were updated to match
- Classical Chinese: the three freeze buttons in the full-screen list now read "凍排 / 凍畫 / 凍列", with matching short banner labels "排 / 畫 / 列"
- Fixed: when the HUD reappears after being hidden by the inventory, F1, the chat bar, or a menu screen, player rows no longer fade in separately; the entire list appears at once
- Note: only player rows that appear while the HUD stays visible keep their fade-in; reappearing, switching worlds, or re-enabling the HUD all display immediately

## b1.2.12 — 2026-12-12

- Restored: the bottom buttons of the full-screen list again use the full labels "Freeze Sort / Freeze Frame / Freeze List" instead of only "Sort / Frame / List"
- Adjusted: the blue freeze banner now uses separate short-label keys and still shows "Frozen Sort!", so it no longer duplicates the full button labels
- Adjusted: the three freeze buttons now size themselves to the current language's label width, avoiding clipping after the long labels were restored
- Translations: 3 new short banner-label keys across 27 languages, now 133 keys total; in Classical Chinese they are "凍結排序 / 凍結畫面 / 凍結列表" with the banner "已凍排序！"

## b1.2.11 — 2026-12-12

- Added: Classical Chinese (華夏) language `lzh` with complete translations for all 130 text keys; registered through the `language` metadata in the root `pack.mcmeta`, selectable in the vanilla language menu
- Fixed: freeze button labels and the blue banner were duplicated, so Simplified Chinese no longer shows "已冻结冻结排序" and English no longer shows "Frozen Freeze sort"; button labels are now short nouns and the banner shows "已冻结排序！" / "Frozen Sort!"
- Translations: filled in 45 missing or English-fallback text keys across 23 non-Chinese languages, covering the full-screen list, freezing, count/bracket colors, and all hover tooltips
- Verified: all 27 language files have 130 keys, with matching key names and placeholders and no duplicate JSON keys; no Simplified Chinese characters were found in `zh_tw` or `lzh`
- Note: Classical Chinese lives only in the `lzh` language file; normal communication still uses modern Chinese

## b1.2.10 — 2026-12-12

- Adjusted: when the search boxes in the full-screen list screen and the entity/drop picker are unfocused, the hint text now uses vanilla `gui.recipebook.search_hint`, i.e. vanilla's "Search..." / "搜索..." and its corresponding ellipsis style
- Removed: the custom `entitylist.list.search` hint key to avoid mismatching the vanilla text style

## b1.2.9 — 2026-12-12

- Adjusted: every "H list / H screen" reference in hover tooltips, settings entries, and settings groups is now "full-screen list screen"; English uses full-screen list
- Adjusted: the settings group title changed from "Full List Screen" to "Full-Screen List Screen"
- Adjusted: the hover tooltip for "remaining hint" no longer hardcodes the H key and now reads "the key that opens the list"; the actual HUD hint still reads the current keybind
- Note: the title, total count, and close hint at the top of the full-screen list screen were not changed, and no new text was added
- Note: the "press [H]" text in the actual HUD is still rendered dynamically from the user's current keybind, not hardcoded

## b1.2.8 — 2026-12-12

- Fixed: vertical position changes under different sort modes. Each row now has its own displayIndex transition, so additions, removals, sort changes, and ghost returns no longer jump instantly
- Fixed: with bottom/middle anchors the whole block now moves smoothly when its height changes, so new rows entering, ghosts ending, and the "remaining hint" appearing/disappearing no longer snap
- Fixed: row indices and the whole-block position use the same animation duration and easing, so under bottom/middle anchors the two offsets cancel each other out and existing rows don't jitter when a row is added at the top
- Fixed: when the animation duration is set very short, a fully hidden ghost is retained for at least 100 ms, so a count that returns on the next tick can still fade back in instead of popping in
- Fixed: right-aligned rendering of exiting rows with a count of 0 now supports split bracket/count segments while keeping the right edge aligned
- Added: "count color" and "bracket color" settings, both defaulting to white; both the `x3` and `[x3]` formats are supported
- Adjusted: counts and brackets in the HUD and the full-screen list screen each use their own color; exiting rows, frozen frame, frozen list, and frozen sort stay consistent
- Note: while an exiting row occupies its old slot, a new row may still briefly sit behind it; post-ghost returns now have a vertical transition instead of snapping
- Translations: added labels for count color and bracket color

## b1.2.7 — 2026-12-12

- Added: three mutually exclusive freeze buttons at the bottom of the full-screen list screen: Freeze Sort, Freeze Frame, Freeze List. Clicking the active one cancels it; switching to another replaces the previous mode
- Added: while frozen, a blue "Frozen <mode>! yyyy-MM-dd HH:mm:ss" banner appears above the buttons
- Freeze Sort: locks the current row order; newly loaded entries go to the front of their category; counts, health, and distance still update in real time
- Freeze Frame: list membership, counts, health, and distance all stay at their state at the moment of freezing; search and collapsing still work
- Freeze List: membership is locked, but counts, health, and distance update in real time; rows with a count of 0 are kept and display x0; players who leave the loaded range keep their last health and distance with italicized, dimmed text
- Added: freeze state is kept only within the current game session and never written to config; it resets after switching worlds/dimensions or quitting the game. "Keep frozen after exit" only decides whether it persists after leaving the full-screen list screen until the end of the session
- Added: a "show disabled" setting on the full-screen list screen that reveals entries disabled in the entity/drop picker; entries hidden by the master switch and category switches remain hidden
- Added: a "Full-Screen List Screen" group on the settings screen containing "Keep frozen after exit" and "Show disabled"
- Added: hover tooltips for each settings feature, color input, freeze button, and full-screen list settings button
- Adjusted: the bottom of the full-screen list screen now reserves space for the freeze buttons and banner, and the scrolling area is shortened accordingly
- Translations: 43 new text keys for freezing, the full-screen list screen, hover tooltips, etc.; English, Simplified Chinese, and Traditional Chinese are fully translated, and missing entries in other languages fall back to English

## b1.2.6 — 2026-12-12

- Added: exit animations can now reverse mid-flight. If a count reappears during the fade-out/slide, it returns directly from the current hidden progress toward 0 instead of resetting to fully transparent and fading in again
- Note: if the count disappears again, the exit continues from the current return progress and can be interrupted repeatedly; the animation duration scales with the remaining progress, and the slide distance also reverses continuously
- Note: the real count of 0 on an exiting row is produced by the normal formatter as `x0` / `[x0]`, not by text substitution; when right-aligned, the name keeps its original position, the 0 count hugs the right edge, and the old width serves only as the layout slot
- Note: row positions still follow the current list sort; this round only guarantees continuous reversal of horizontal slide, opacity, and count — no vertical position animation was added

## b1.2.5 — 2026-12-12

- Fixed: Done and Reset All overlapped on the settings screen. The first click after the settings screen opens is now briefly ignored, and Reset All gained a confirmation screen plus a 10-tick misclick guard
- Fixed: the picker gained Done to save / Cancel and Esc to abort; changes are also saved via `removed()` on death, disconnect, leaving the world, or when the screen is replaced
- Fixed: added same-position rapid-click guards to the picker's Remove/Enable and bulk buttons, so a fast double-click no longer hits the next row or group by mistake
- Fixed: opening the settings screen crashed when the config's `sort` was null; `sort` is normalized on load and the settings screen also has a null fallback
- Fixed: config saving now uses an atomic temp-file replace; failures are logged and retried automatically; a corrupted config is backed up as `entitylist.json.broken`
- Fixed: legacy config migration now runs only once (new schemaVersion), so a user-chosen `55AAFF` is no longer turned purple on every launch
- Fixed: the entity picker excludes `minecraft:item`, so "enabling/disabling Item has no effect" no longer occurs
- Fixed: color inputs accept `#RRGGBB` pastes; incomplete colors are shown in red and never written to config; resetting colors also restores dynamic distance mode
- Fixed: the search box releases focus after clicking a header or the scrollbar, and the H key closes the screen normally; searching no longer changes collapse state, headers show the expanded symbol, and the full-screen list screen no longer shows a total that the search would filter out
- Fixed: scrollbar dragging now ends only on left-button release; scroll values are clamped before header clicks; picker buttons are no longer visible at (0,0) before their first render
- Fixed: HUD exiting rows now use a real count of 0 formatted normally as `x0` / `[x0]` instead of a multi-digit zero placeholder; the original slot width is kept, and when right-aligned the name stays in place and the count hugs the right edge, with neither text rewriting nor trailing gaps
- Fixed: restored fade-in for player rows on first entry/reappearance; removed/null players are filtered out; empty registry keys are skipped instead of crashing
- Adjusted: offset inputs gained X/Y labels; the picker row cache is no longer rebuilt every tick
- Cleanup: updated stale comments (player distance brackets, player rows not animating, old full-screen list screen notes)

## b1.2.3 — 2026-12-12

- Adjusted: HUD list generation and exit animations now mirror the Meteor plugin implementation wholesale. Player rows and drop/entity rows are laid out separately, drop/entity rows sort independently, and player rows do not take part in exit animations
- Fixed: exiting rows are inserted in their original row-index order, so newly appearing rows no longer insert ahead of them and push them below other categories
- Fixed: rows hidden by display switches, checkbox filters, or the row limit no longer play an exit animation and are removed immediately
- Adjusted: entering a world or re-showing the HUD no longer fades in the whole list; it displays immediately on the first frame
- Adjusted: player rows regained their custom fade-in/fade-out and keep the last distance readout while exiting; player rows do not participate in drop/entity row sorting
- Note: replaces the slot-retention approach from b1.2.2 with list logic consistent with the Meteor plugin

## b1.2.2 — 2026-12-12

- Fixed: ordering of HUD exit animations. Multiple rows leaving in the same tick now exit in their original top-to-bottom order instead of swapping places because of differing animation record order
- Fixed: exiting rows now keep their original row-index slot, so newly appearing long-named rows no longer cut into the middle of the exiting block and displace those rows elsewhere
- Note: after the exit ends, new rows still settle into place by normal width sorting

## b1.2.1 — 2026-12-12

- Fixed: drop display was broken. The Collector reverted to the earlier stable approach, restoring "collect everything on load, aggregate once per tick" behavior and removing checkbox and display-switch filtering from the collection stage
- Note: the HUD and full-screen list screen still filter by the display switches and checkboxes in settings; that just no longer affects the Collector's gathering and counting
- Reverted: removed the b1.1.37 Collector optimization in favor of stability

## b1.2.0 — 2026-12-11

- Version bumped to b1.2.0; identical to b1.1.40, with no code changes

## b1.1.40 — 2026-12-11

- Fixed: category header row height reduced from 18 to 16, restoring vertical centering of `+` / `-` and the category text
- Fixed: hovering a category header no longer shows a highlight extending past the bottom of the text
- Note: b1.1.39 already removed the white bar under category headers

## b1.1.39 — 2026-12-11

- Adjusted: `+` / `-` returned to normal text size and now share the category text's baseline and position
- Removed: the white bar under all category headers

## b1.1.38 — 2026-12-11

- Adjusted: expand/collapse in the full-screen list screen and picker is now `+` / `-`, where `+` collapses and `-` expands; symbols are left-aligned and turn bright yellow on hover
- Adjusted: category headers on the full-screen list screen are centered and white, and the list moved down as a whole to space it away from the search box/buttons
- Adjusted: entity/drop picker entry text is indented to form a hierarchy with the category headers
- Fixed: scrolling the picker no longer overlaps list content onto the "Enabled / Disabled" headers
- Note: includes the b1.1.37 changes such as Collector checkbox filtering and empty-category hiding

## b1.1.37 — 2026-12-11

- Optimized: the entity and drop Collector filters by checkbox state and display switches; unchecked entries are no longer counted and drop names are no longer read for them
- Optimized: changing a selection or display switch re-scans currently loaded entities, so re-enabled types appear immediately
- Fixed: the full-screen list screen no longer shows a category header when that category has no enabled content
- Adjusted: expand/collapse in the full-screen list screen and picker is now the `+` / `-` symbols, with `+` meaning collapsed and `-` meaning expanded; symbols turn bright yellow on hover
- Adjusted: full-screen list category headers are now centered white and no longer use category colors
- Adjusted: the full-screen list screen moved down as a whole to space it away from the search box/buttons
- Adjusted: entity/drop picker entry text is indented to form a hierarchy with the category headers
- Fixed: when scrolling the picker up or down, list content no longer overlaps the "Enabled / Disabled" headers

## b1.1.36 — 2026-12-11

- Added: player distance now uses one decimal place and drops the brackets, displayed as `26.0m`
- Added: distance text and dynamic color are computed from the camera position, so they also work under Out of Body / Freecam
- Added: distance text by default dynamically colors along Meteor Nametags' 0–60 block red → yellow → green gradient
- Added: a "distance color mode" button above the distance color input on the colors page, toggling between dynamic and fixed colors
- Added: restored the ModMenu settings entry and the Modrinth update check
- Note: dynamic color is enabled by default; fixed colors are still controlled by the "distance color" input

## b1.1.35 — 2026-12-11

- Nothing changed; this version was skipped because the version number was disliked

## b1.1.34 — 2026-12-11

- Removed: the ModMenu config entry and the Modrinth update check
- Removed: the ModMenu compile dependency, `suggests` metadata, and the ModMenu fields in the build tooling
- Note: settings are opened exclusively with the H key; the project depends only on Fabric Loader and three Fabric API modules, continuing the lightweight approach

## b1.1.33 — 2026-12-11

- Added: ModMenu update check. Queries the Modrinth API for the latest version matching the current Minecraft version + Fabric and, when an update exists, shows "current version -> latest version" and the Modrinth version page
- Note: no update is shown when the project is unpublished, offline, or the API fails; game startup is unaffected

## b1.1.32 — 2026-12-11

- Metadata: homepage changed to the Modrinth project page, keeping the GitHub source and Issues links, and added `contact.modrinth`
- Note: ModMenu's Website button and launchers that read `contact.homepage` will open the Modrinth page

## b1.1.31 — 2026-12-11

- Fixed: the Norwegian language code changed to `no_no`, so it can now be selected in the game's language list
- Fixed: Japanese and French settings colons now render like vanilla; toggle labels in all languages align with vanilla `options.on/off`
- Fixed: a HUD row's count reaching zero during an exit no longer changes the row width, so the list doesn't wobble horizontally while fading out
- Fixed: disabling the master switch or leaving the world no longer retains entities from the old dimension or a stale `ClientLevel`
- Fixed: picker button text wider than the button falls back to English; all enable/disable buttons are hidden while searching
- Fixed: offset inputs reject values beyond ±4096 and no longer display unsaved numbers
- Fixed: scale, row count, animation duration, and slide pixels are normalized when the config loads
- Adjusted: the Done/reset button widths at the bottom of the settings screen are allocated dynamically per window
- Fixed: the scrollbar thumb no longer exceeds the track height
- Cleanup: removed the unused `byId` in `PickerScreen` and switched player filtering to namespace + path

## b1.1.30 — 2026-12-11

- Added: second-tier languages — Japanese, Korean, Indonesian, Vietnamese, Thai, Dutch, Swedish, Danish, Finnish, Norwegian (Bokmål), Czech, Hungarian, Romanian, and Ukrainian
- Note: 26 languages total now

## b1.1.29 — 2026-12-11

- Added: first-tier languages. Alongside English and Simplified Chinese, added Traditional Chinese, Russian, Brazilian Portuguese, Spanish (Europe / Mexico), German, French, Italian, Polish, and Turkish
- Note: 12 languages total now; missing translation keys fall back to `en_us` automatically

## b1.1.28 — 2026-12-11

- Adjusted: the settings screen was rearranged to the specified layout. The "X / Y Offset" category returned to the layout, scale shares a row with F3 hide, and player info shares a row with count format
- Added: an "HUD hidden hint" toggle under Advanced, controlling the "xx remaining, press [H] to show" row
- Added: a remaining-hint color setting, default `AAAAAA`
- Adjusted: settings colons now follow the current language. Chinese uses a full-width colon with no surrounding spaces, English uses a half-width colon with one space after it, matching vanilla text
- Fixed: the F3-hide toggle label duplicated "F3 Hide"

## b1.1.27 — 2026-12-11

- Added: color settings for high / medium / low player health, replacing the previously hardcoded colors
- Added: a distance text color setting
- Adjusted: four new entries on the colors page; both Reset Colors and Reset All restore these defaults

## b1.1.26 — 2026-12-11

- Removed: the show-self toggle; you never appear in the player list
- Adjusted: the distance brackets toggle became a "Player Info" button that cycles: Health+Distance → Distance only → Health only → neither; distance is always shown with brackets
- Adjusted: removed the "Other" and "X / Y Offset" categories from the settings screen
- Adjusted: count format moved to the bottom-left of the layout, F3 hide to the bottom-right, and the X/Y offset inputs were placed inside the layout
- Adjusted: the bottom buttons now place "Done" on the left and "Reset All" on the right, centered together

## b1.1.25 — 2026-12-11

- Adjusted: the Advanced group now holds only internal-mechanism toggles, with tick caching remaining there
- Adjusted: distance brackets moved to "Other" and show-self to "Display Content". Both are display options, not advanced mechanisms

## b1.1.24 — 2026-12-11

- Added: tick-level caching. The HUD, full-screen list screen, and dual-column picker build only once per tick and reuse the result for repeated renders within the same tick; the cache invalidates automatically when the config is saved
- Added: an "Advanced" group on the settings screen with independent toggles for tick caching, distance brackets, and show-self
- Fixed: the H hint screen shown when the master switch is off now clears focus, so the hidden search box no longer keeps receiving keyboard input
- Fixed: the total count text at the top of the full-screen list screen no longer overlaps the top-right settings button in narrow windows; it now truncates and yields space
- Fixed: entity load/unload events are handled only for the current dimension, so entities from the old dimension no longer leak into the collector when switching dimensions

## b1.1.23 — 2026-12-11

- Adjusted: health display is now "real health + absorption", still truncated to one decimal; color is still based on the real health percentage, and absorption does not affect it

## b1.1.22 — 2026-12-11

- Fixed: pressing H with the master switch off no longer just shows an action-bar message; it opens a full-screen list screen saying "This feature is not enabled", with the top-right settings still usable, so the feature can be enabled from there even without ModMenu
- Adjusted: with the master switch off, the full-screen list screen hides search, the list, and groups, keeping only the hint, close hint, and settings button
- Optimized: opening the full-screen list screen now forces one entity collection refresh, preventing a brief display of stale data after the master switch is re-enabled

## b1.1.21 — 2026-12-11

- Changed: turning the master switch off disables the entire feature. The HUD isn't rendered, the full-screen list doesn't open, and entity collection pauses; pressing H or the HUD hotkey reports "This feature is not enabled"
- Removed: the keybind for the master switch
- Added: an HUD toggle to the right of the master switch that hides only the HUD while keeping the full-screen list screen; the HUD toggle hotkey is unbound by default
- Adjusted: the header text of the full-screen list screen is now "All specified entities loaded nearby, xx entries total"

## b1.1.20 — 2026-12-11

- Adjusted: player health now shows one decimal, truncated rather than rounded, so 19.99 displays as 19.9
- Adjusted: health color follows Meteor: `getHealth() / max(1, maxHealth)`, excluding absorption; above 66% green, above 33% orange, otherwise red
- Adjusted: player distance now has brackets, displayed as `[26m]`

## b1.1.19 — 2026-12-11

- Fixed: press-and-drag on the scrollbars in the full-screen list screen and the dual-column picker did nothing. The root cause was that `MouseHandler.isLeftPressed()` doesn't update while a screen is open, so the drag guard mistook a held button for a release; dragging now updates only through `mouseDragged` and ends on `mouseReleased`

## b1.1.18 — 2026-12-11

- Optimized: colors for the HUD and full-screen list screen are parsed once per build instead of calling `Integer.parseInt` for every row
- Optimized: `EntityCollector` reuses its two counting maps instead of allocating new HashMaps every tick
- Optimized: saving the master-switch hotkey is throttled to at most once per second with a final save on quit, so mashing it no longer hammers the disk
- Fixed: `#RRGGBB` colors in the config are normalized, so the colors page no longer shows truncated values like `#FFFFF`
- Fixed: group buttons in the full-screen list screen are now 12 px tall to match row height, no longer covering the bottom 2 pixels of the row above
- Adjusted: the scrollbar is still 6 px wide visually, with the hit area expanded 2 px on each side for easier grabbing
- Adjusted: the HUD position is clamped on-screen so extreme offsets can't push the list off-screen
- Cleanup: removed unused language keys; deleted `PLAN.md`, `DESIGN_CONFIG_UI.md`, `DESIGN_FULL_LIST.md`, `DESIGN_POSITION_EDITOR.md`
- Note: on review, the exit ghost occupies the departing row's original slot and the block height stays constant during the fade, so the earlier conclusion that "the ghost caused whole-block displacement" was wrong; the list only shrinks when the fade ends and the slot is released

## b1.1.17 — 2026-12-11

- Fixed: opening or switching mod screens flashed deep black for a moment. Screen switching no longer uses `setScreenAndShow` to force an immediate frame and instead uses the normal `Gui.setScreen`, letting the vanilla background blur settle in a regular frame

## b1.1.16 — 2026-12-11

- Fixed: the close hint on the full-screen list screen hardcoded H. It now reads the current "Open Entity List HUD" keybind, so rebinding to J shows "Esc or J to close"

## b1.1.15 — 2026-12-11

- Adjusted: the full-screen list screen reverted to the b1.1.10 grouped text-list layout. Search on top, settings button top-right, group headers as buttons, text blocks centered by content width, and a draggable scrollbar on the right
- Adjusted: the full-screen list screen now uses the vanilla menu background (blur + darkening) instead of a custom dark fill, and no longer hides the entire HUD

## b1.1.14 — 2026-12-11

- Renamed: the mod display name is now Entity List HUD, and the project/repository name is Minecraft-EntityListHUD
- Metadata: homepage, source, and Issues links updated to Minecraft-EntityListHUD
- Build: artifact name changed to `entity-list-hud-<version>-fabric-26.3.jar`
- Note: the mod id is still `entitylist`, and the config path `config/entitylist.json` and keybind category are unchanged

## b1.1.13 — 2026-12-11

- Adjusted: the full-screen list screen reverted to the earlier grouped text list, dropping table headers, per-row "ignore" buttons, and icon mapping to reduce maintenance cost
- Kept: "Show: All" bottom-left, "Settings" bottom-right, the vanilla menu background, flat collapsible headers, the draggable scrollbar, category colors, and dynamic health colors

## b1.1.12 — 2026-12-11

- Full-screen list screen: removed the table header and the per-row "ignore" button; names are left-aligned while count / health / distance are right-aligned
- Full-screen list screen: restored category colors and dynamic health colors
- Full-screen list screen: added icons. Spawn eggs for mobs, the matching item for other entities, item icons for drops, and the same 2D heads used by the Tab list for players
- Full-screen list screen: moved "Show: All" to the bottom-left and "Settings" to the bottom-right
- All screens: removed the custom background and the logic that hid the entire HUD for the full-screen list screen; all screens now use the vanilla menu background (blur + darkening) for consistency with vanilla
- All collapsible groups: changed to flat header rows (arrow + category color + count + separator + hover highlight), unified across H and the dual-column picker
- Scrollbars: H and the dual-column picker keep draggable thumbs; the settings screen continues to use the vanilla draggable scrollbar

## b1.1.11 — 2026-12-11

- Reworked: the H full list became a table UI similar to the Litematica material list. Top toolbar (display filter, search, settings), table headers (name / count / health / distance), alternating row stripes, a right-side "ignore" button, a bottom total and close hint, and a draggable scrollbar on the right
- Added: a display filter button cycling between All / Players / Drops / Entities
- Added: a per-row "ignore" button that hides that item or entity from the HUD directly; player rows have no such button
- Kept: category grouping, group collapsing, and search

## b1.1.10 — 2026-12-11

- Changed: the master switch is now only on/off, defaulting to on; the "unset" state was removed
- Changed: on the layout page the row-count slider moved to the second row and scale moved to the bottom
- Added: "Enable All / Disable All" buttons returned to each category in the entity/drop picker; enabled groups on the left get "Disable All" and disabled groups on the right get "Enable All"
- Changed: picker names returned to default white, with red/green moved to button text: "Remove / Disable All" in red, "Enable / Enable All" in green

## b1.1.9 — 2026-12-11

- Corrected: the master switch now defaults to "on", while the hotkey remains unbound by default. "Unset" values in old configs that were never manually changed become "on" automatically; explicit on/off choices are preserved

## b1.1.8 — 2026-12-11

- Removed: the "EntityList HUD Location" placeholder text is no longer shown. When there's nothing to display the HUD simply isn't drawn, and it no longer flashes while teleporting or loading chunks
- Cleanup: deleted the language keys, delay timer, and constants related to the placeholder text

## b1.1.7 — 2026-12-11

- Added: a master switch with unset / on / off, defaulting to unset. It can be toggled at the top of the settings screen; when unset it follows the three section switches, when on it forces display, and when off it hides everything
- Added: a second hotkey, "Toggle EntityList", unbound by default and bindable in the key settings; pressing it toggles the master switch between on and off
- Changed: the settings home page now uses two columns of controls, still with vanilla buttons/sliders/inputs
- Changed: the entity/drop picker became a two-column layout. Enabled entries on the left (green), disabled on the right (red); each row is a left-aligned name plus a "Remove/Enable" button, and the name itself is not a button; both sides keep categories, collapsing, and independent scrollbars
- Fixed: the "EntityList HUD Location" placeholder flashed when teleporting far away before chunks finished loading; the placeholder now appears only after the list has been empty for 1 second
- Adjusted: the remaining-hint text is now "xx remaining, press [H] to show"
- Adjusted: the default color for other entities changed to purple (`AA55FF`), and the old default blue migrates automatically
- Adjusted: the Chinese category "良好" was renamed to "友好"

## b1.1.6 — 2026-12-11

- Changed: HUD visibility now follows the MiniHUD mechanism. It displays normally (no dimming) while chat is open, and hides entirely for container screens like the inventory or chests as well as other screens. Two new settings, "Show in chat" and "Show in inventory screens"
- Fixed: after collapsing a group in the H full list, header counts and the top total became 0
- Fixed: HUD restoration for the H full list moved to `removed()`, so it no longer stays hidden when replaced by another screen or on disconnect
- Fixed: offset inputs accept a `+` prefix; offset directions are consistently positive right/down
- Fixed: the scrollbar no longer keeps following the mouse when the mouse-up event is lost
- Fixed: clearing an offset input now actually resets it to zero and saves, and reopening no longer shows the old number; offset and color inputs accept only valid characters and reject invalid input
- Fixed: clearing a color input restores that entry's default color
- Fixed: opening the colors page NPE'd when a color config was null
- Fixed: rows with identical names sorted unstably in the H full list; player health colors now match the HUD
- Optimized: picker group sorting runs only once; the entity picker filters player and the drop picker filters air
- Added: a scale slider (50%–200%)
- Cleanup: removed the position editor's leftover `previewSize`/`renderPreview`, unused imports, the `padding` config, no-arg constructors, and unused translations
- Docs: README updated to the current version; the position editor and old config UI design docs are marked as deprecated
- Kept: when the HUD reappears after being hidden by a screen/F1/F3, the whole list replays its fade-in animation (a side effect of clearing animation state on hide, intentionally kept)
- Metadata: added `suggests: modmenu` to `fabric.mod.json`

## b1.1.5 — 2026-12-11

- Adjusted: naming rules now fully align with the Meteor version. Drops use `ItemStack.getHoverName()`, so anvil/command custom names display and group as "item + display name"; entities show only the entity type name, and name-tag custom names don't affect display or grouping
- Note: this mirrors Meteor's `EntityUtils.getName` (non-players take `EntityType.getDescription()` directly) and is not an oversight

## b1.1.4 — 2026-12-11

- Adjusted: when an entity/drop can no longer be detected (count reaches 0) the exit animation plays, and the fading row shows a real x0 instead of retaining the last positive count

## b1.1.3 — 2026-12-11

- Fixed: the scrollbars in the picker and the full-screen list screen can now be dragged with the left button held and jumped by clicking the track (26.3 switched to SDL input, where the left button code is 1; the old check for 0 is why dragging didn't work)
- Fixed: the HUD and full-screen list screen now sort stably by "name width + name", so rows no longer swap back and forth as counts and distances refresh, matching the Meteor version's behavior

## b1.1.2 — 2026-12-11

- Fixed: named items and entities now display their custom names (anvil, name tag, and command renaming all take effect) instead of the registry name
- Stacks with the same name merge their counts; different custom names become separate rows
- When a custom name equals the original name it's treated as unnamed, so two identical name rows never appear

## b1.1.1 — 2026-12-11

- Added: scrollbars on the right of the entity/drop picker and the H full list, with thumb length proportional to content, mouse dragging, and click-to-jump on the track

## b1.1.0 — 2026-12-11

- Reworked: the settings screen now uses vanilla `OptionsSubScreen` + `OptionsList`, with a scrolling list, vanilla buttons/sliders, and a bottom Done button, so it no longer overflows small windows
- Removed: the drag position editor; position is now a cycle of six anchor presets plus X offset and Y offset inputs that accept negative values
- Fixed: every row in the entity/drop picker is now a real button, and group expansion and group checkboxes are buttons too, so clicks always respond
- Fixed: the picker's "Deselect All" now saves; an empty list is no longer treated as select-all (new `allEntities` / `allDrops` flags, compatible with old configs)
- Fixed: typing h in the H full list search box no longer closes the screen by mistake
- Fixed: closing settings from the top-right of the H full list returns to the list instead of going straight back to the game
- Fixed: the H full list now respects display switches and entity/drop filtering, clips overly long rows, and sorts by actual pixel width
- Fixed: the sort setting (Auto / Longest on top / Longest at bottom) actually takes effect
- Fixed: rows squeezed out by the row limit disappear immediately instead of playing an exit animation; exits also apply immediately when animations are off
- Fixed: exit animations keep the last displayed count instead of dropping to 0 while fading out
- Fixed: old animations are cleared when switching worlds/servers, so names from the previous world no longer linger
- Fixed: the HUD is hidden when debug screens such as F3+F4 game mode switching or debug options are open
- Fixed: the HUD-hidden states of the full-screen list screen and F1 no longer overwrite each other
- Fixed: entities removed without receiving an unload event are cleaned up, preventing long-term buildup

## b1.0.9 — 2026-12-11

- Fixed: the position editor showed no sample when the list was empty; it now displays an "EntityList HUD Location" placeholder row
- Fixed: the position editor's drag box now has a clear border and a larger hit area, with move events as a drag fallback, so it can always be dragged
- Fixed: the settings home page now uses only native controls (toggles, cycles, inputs, buttons, per-item R reset), so nothing is "text you can't click"
- Fixed: the entity/drop picker's group headers are now real buttons, plus tri-state group checkboxes (all/partial/none), and rows are clickable
- Fixed: the remaining-undisplayed hint now includes the dynamic hotkey (press [H] to show all), and that hint doesn't take part in fades/slides so it can't overlap exit animations
- Added: keybinds now use their own EntityList category instead of living under "Misc"
- Adjusted: the minimum screen-edge margin now matches the F3 debug screen at 2 pixels

## b1.0.8 — 2026-12-11

- Added: ModMenu integration, with a Config button appearing directly in the mod list that opens the settings home page
- Closing the settings home page returns to the previous screen (the mod list when opened from ModMenu)

## b1.0.7 — 2026-12-11

- Fixed: the "Settings" label in the top-right of the full-screen list screen was plain text and unclickable; it's now a real button
- Fixed: the full-screen list is now centered as a whole by content width; the previous fixed-width left alignment looked off to the left

## b1.0.6 — 2026-12-11

- Fixed: HUD text wasn't dimmed by the dark background of screens like the inventory or chests; HUD opacity now drops to 35% whenever a screen is open

## b1.0.5 — 2026-12-11

- Added: a settings home page, entered from "Settings" in the top-right of the full-screen list screen; includes three master switches, sort, row count, count format, animation, shadow, F3 hide, five colors, per-item reset, and reset all
- Added: entity selection and drop selection screens with groups, tri-state group checkboxes, search, and scrolling
- Added: a position editor with six dashed cells, dragging, magnetic snapping, and Esc to save
- Fixed: group headers on the full-screen list screen are now real buttons that can be clicked to expand and collapse
- Added: opening the full-screen list screen hides the entire game HUD and restores it on close
- Fixed: per-row fade-in/fade-out was lost, with new rows appearing fully opaque

## b1.0.4 — 2026-12-11

- Fixed: the all-entities screen was covered by the default menu blur background; it now overrides the background phase and only darkens the game view

## b1.0.3 — 2026-12-11

- Added: a single keybind, default `H`, that opens the all-entities screen
- Added: the all-entities screen with a darkened background, total count and exit hint at the top, expandable groups, a search box, and mouse-wheel scrolling
- Dependencies: added `fabric-key-mapping-api-v1` (the keybind API was renamed in 26.3)

## b1.0.2 — 2026-12-11

- Fixed: rows of equal length sorted unstably and jumped randomly; rows with equal width now follow a fixed order by id
- Fixed: block height shrank immediately when a row exited, overlapping fading rows with the remaining ones; departing rows now keep their slot and only yield it after the fade-out ends
- Added: a `hideOnDebug` config, on by default, hiding the HUD when the F3 debug screen is open

## b1.0.1 — 2026-12-11

- Fixed a startup crash: the root package `com.dalict.entitylist` conflicted with the fully qualified class names of the installed Meteor version of Entity List; changed to `com.dalict.elist`
- `fabric.mod.json` entrypoints updated accordingly

## b1.0.0 — 2026-12-11

- First beta
- Data: event-driven collection via `ClientEntityEvents`, aggregation recomputed every tick
- Categories: Players, Drops, Hostile, Good, Other
- HUD: left/right anchors, row limit, per-row fade-in/fade-out, slide-in/slide-out direction following the screen half
- Config: `config/entitylist.json`
- Assets: bilingual language files, icon, metadata (author, license, homepage, and source links)
