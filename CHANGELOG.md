# Changelog

Notable changes to Entity List HUD from version 1.3.3 through 2.0.0.

## 2.0.0

- Starting with 2.0.0, Minecraft 26.2 and older versions are no longer supported. The builds for Minecraft 1.21.1, 1.21.4, 1.21.8, 1.21.11, and 26.2 are provided as final 2.0.0 beta builds only. Their older-version code is frozen and will not be updated again. Future updates will target Minecraft 26.3 and newer only (26.3, 26.4, and 26.4.1).
- New tabbed settings screen with General, Layout, Animation, Advanced, and Colors tabs. Setting names are on the left and their controls are on the right, with spacing that adapts to the window width. Colors has its own tab with a color preview and a hex input box; there is no interactive color picker.
- Search in the full-screen list and both filter pickers now supports multiple words that must all match, `#category` to filter by group, `@namespace` to filter by mod namespace, and `-word` or `!word` to exclude matches. Pickers remember the last search and collapsed groups during the session, and Escape clears a non-empty search before closing the picker.
- Position and Size: arrow keys nudge the preview by 1 pixel, or 10 pixels while holding Shift. Shift-clicking the size button cycles presets backward.
- The full-screen list no longer shows the total count line or the "Esc or H to close" hint, and the search box and list moved up into the freed space. The Copy button was removed.
- Hovering a full-screen list entry now shows only its nearest location with whole-number coordinates (decimal parts are dropped, not rounded) and a "Click to copy coordinates" hint. Clicking copies the integer coordinates; while the pointer stays on that row, the hint changes to "Copied" for up to 3 seconds. Leaving the row or moving to another row resets the hint immediately.
- Added an optional setting to show named entities under their custom names as separate rows; unnamed entities still group by entity type.
- Fixed category headings being off-center in the full-screen list on Minecraft 1.21.1, 1.21.4, and 1.21.8, and aligned the color preview square with the color input box.
- The two key binding names are now "Toggle Full-Screen List" and "Toggle HUD" (localized in all languages).
- Update checks now compare beta and pre-release versions correctly against stable releases.
- All 27 language files were updated and kept in sync.

Stable 2.0.0 builds cover Minecraft 26.3, 26.4, and 26.4.1. Final beta 2.0.0 builds cover Minecraft 1.21.1, 1.21.4, 1.21.8, 1.21.11, and 26.2.

## 1.3.9

- Long rows in the full-screen list now scroll their text inside their column instead of cutting it off with "...", so names, health, distance, and counts stay readable.
- Added a 2.0x size option to the Position and Size screen.
- Fixed list scrolling on Minecraft 1.21.1 and 1.21.4: a scrolled list no longer jumps back to the top when rows update or when filter options change.
- Improved the filter picker heading layout on Minecraft 1.21.1 and 1.21.4.
- Invalid saved anchor values are now cleaned up when the config is loaded.
- The Position and Size preview remains a fixed sample and is not affected by section switches, filters, or line limits.
- Supported versions: Minecraft 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.2, 26.3, 26.4, and 26.4.1 (8 jars).

## 1.3.8

- Version support is now focused on Minecraft 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.2, 26.3, 26.4, and 26.4.1. Other 1.21.x versions are no longer built or supported.
- New settings layout with left-aligned section titles and cleaner controls.
- "Position and Size..." now opens a visual drag screen with a live preview, standard size presets, and safe spacing from screen edges.
- The H full-screen list now shows categories in multiple columns with vanilla-style headings and independent scrolling, while keeping search and all freeze modes.
- Entity and drop filters now use a clean two-column list layout with search, item counts, group controls, and Cancel/Done buttons in the usual order.
- Counts always display as " xN"; the old count style option has been removed.
- Removed the separate chat/inventory visibility switches and the old anchor/coordinate page. The HUD still shows in chat and hides in containers and other screens by default.
- All 27 language files are updated and kept in sync.
- Fixed a crash when opening the full-screen list on Minecraft 1.21.1.
- Fixed filter picker headings sitting too low on Minecraft 1.21.1, 1.21.4, and 1.21.8.
- Removed the short click delay on filter picker buttons so repeated clicks respond immediately.

## 1.3.7

- Fixed the search box in the full list and entity/drop pickers: after selecting the search box and then clicking somewhere else, you could no longer select it again. Clicking empty space now keeps focus; only clicking buttons and other controls leaves the search box, and you can select it again normally.
- The search box placeholder now matches the vanilla search box with gray italic text.
- Swapped the Cancel and Done buttons on the entity/drop picker screens: Cancel is now on the left and Done on the right.
- Fixed the color settings page on older versions: the Dynamic Color and Reset Colors buttons were stuck to the left instead of spanning the centered row like the color fields.
- Fixed a crash when opening "Drops..." from the settings screen before entering a world.

## 1.3.6

- Fixed right-anchored HUD content wider than the screen being pushed completely off-screen with an extreme negative horizontal offset; it now keeps visible spacing inside the screen edge.
- Corrected the master switch description to match its existing behavior. No gameplay change.

## 1.3.5

- Fixed right-anchored HUD layouts wider than the screen: the right edge now stays visible and overflow is clipped on the left instead of pushing right-aligned rows off-screen.
- Improved frozen views so they no longer rebuild every frame and now update reliably when the world or settings change.
- Fixed color input fields so invalid text no longer changes the field, moves the cursor, or breaks the selection before being rejected.

## 1.3.3

- Freeze List now acts as a true list-membership snapshot separated from display settings; Freeze Frame stays completely frozen and ignores category switches, selection toggles, colors, and player-info display settings.
- Freeze List, Freeze Sort, and normal views now apply name colors, count colors and bracket style, player-info display settings, category switches, and individual picker enable/disable state in real time.
- Entries in a Freeze List snapshot that reach zero, become italic on departure, or are hidden by category/selection filters remain in the snapshot and can reappear when re-enabled. Objects that appear after freezing are not added to the snapshot.
- Departed italic players in Freeze List combine their frozen name, health, and distance values with the current player-info display settings and colors, while the values remain frozen at the last reading.

Note: Version 1.3.4 was skipped.
