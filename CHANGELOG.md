# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.0.3-beta] - 2026-12-30

- Player buttons can now be customized right from the bottom bar More menu, without going into Settings.
- Playback speed and pitch are now separate controls: change tempo without changing key, or shift the key up to an octave either way without changing tempo, from the player bottom bar's More menu (pinnable like the other player buttons) or Playback settings.
- The Bar and Control widgets now adapt when placed taller than their designed size: artwork and controls scale up, a progress bar fills the extra height, and the Bar widget switches to the same two-row shape as Control instead of leaving empty space.
- Share lyrics from the lyrics menu: it opens the lyrics card with the line being sung preselected, and romanization shows muted in the line selector to help pick the right lines.
- Fixed tapping a widget sometimes leaving the player unopened and the miniplayer unresponsive to taps until the app was restarted.
- The player screen is cleaner now that the bottom bar is customizable: the duplicate lyrics and queue buttons are gone, the song more menu moved to the top bar, and the title and artist row stands on its own.
- Fixed playback staying silent after reopening the app.
- Fixed all HTTPS connections failing unless Allow insecure connections was on; certificate verification now delegates to the system trust manager while the toggle is off.
- The player toolbar defaults to shuffle, repeat, and favorite again, and its pill grows with the chosen buttons instead of squeezing them.
- Fixed a startup crash from the monochrome launcher icon resolving to an adaptive icon in the top bar.
- Voice assistants can now ask Startune to play a song, album, artist, playlist, or the Daily Mix by name.

- Navidrome and Subsonic servers that advertise API key authentication now offer API key sign-in on the login screen, stored per account like a password.
- Artist pages for Navidrome and Subsonic songs now show similar artists from the same server account and a Start radio button that queues the server's similar songs.
- Navidrome and Subsonic songs now show the structured lyrics from their own server when it offers them, synced with word timing where available, before falling back to embedded, local and online lyrics.
- Each Navidrome and Subsonic account now has a streaming quality setting on its dashboard, transcoding to Opus, MP3 or AAC at a chosen max bitrate, while downloads keep the original file.
- The play queue can now be saved to your Navidrome server and continued from there, turned on from the Navidrome dashboard.
- Navidrome and Subsonic playlists can now be created and edited in Startune and the changes write back to their server account, queued while offline.
- Liked Navidrome and Subsonic songs now star on their server account and server stars sync back as likes, with offline changes queued for the next sync.
- Navidrome and Subsonic account credentials are now stored per account, so one corrupted account entry no longer loses the others and can be removed or healed by signing in again from the dashboard.
- Android Auto now has a Daily Mix folder with today's mix, and asking for the Daily Mix by voice or search finds it too.
- The equalizer and advanced audio screens now say when bit-perfect or DAC mode is bypassing every effect, and the note clears as soon as the bypass lifts.
- Loudness analysis for untagged songs now sits under ReplayGain: while ReplayGain is off its toggle is disabled with an explanation and the background analysis pauses, resuming when ReplayGain is back on.
- Bit-perfect USB output and the DAC effects bypass now also bypass ReplayGain and every equalizer layer, so the signal reaches the DAC unprocessed.
- Songs with EBU R128 gain tags now play at the same reference level as ReplayGain-tagged and measured songs instead of 5 dB quieter.
- Navidrome and Subsonic now support multiple server accounts at once, managed from the Navidrome dashboard, with songs from every switched on account in one library.
- Headphone correction can now apply AutoEq profiles for thousands of headphones, picked from Advanced audio.
- Advanced audio adds a parametric EQ with up to 16 filters and a response curve, plus crossfeed for headphones, on top of the graphic equalizer.
- Android Auto now shows your library in the car with recently played, liked songs, playlists, albums, artists, and songs, plus search and voice play requests.
- ReplayGain can now measure the loudness of songs without ReplayGain tags in the background while your phone charges, so untagged songs are evened out too; turn it on under Playback settings, Volume Normalization.
- Playback settings now let you pick the full player seek bar style: Wavy, Waveform bars that follow the song's loudness, or a Flat bar.
- A new Lyrics widget shows the line playing now and the next one on the home screen, following synced lyrics as the song plays, with the artwork and a play and pause button.
- Automation apps such as Tasker, Automate, and MacroDroid can now control playback with broadcast commands, including play, pause, skip, shuffle all, playing a playlist, album, or artist by name, making a Smart Mix from a prompt, and setting the sleep timer. It is off by default and turns on under Playback settings, Allow automation apps.
- Appearance settings now let you pick an alternate app icon, with Monochrome, Midnight, AMOLED, Retro, and Vinyl variants of the Startune mark.
- Updated dependencies to Gradle 9.9.4, Kotlin 2.5.0, Material 3 1.5 stable, and Navigation 2.10.2, following upstream.
- Back swipe animations now finish after a long swipe instead of the screen vanishing while the finger is still down.
- The player's quality pill changes smoothly between songs instead of disappearing on every skip.
- Added an optional blurred cover background for the full player, off by default and switchable in Appearance settings.
- The player's secondary buttons are now yours to pick and reorder under Appearance settings, Player buttons. Shuffle, repeat, favorite, lyrics, and queue show by default, with the sleep timer and equalizer in the menu.
- Pressing play on a headset now starts the saved queue even when the app was closed.
- Animated lyrics now move smoothly: the highlight eases along instead of jumping with position reports, lines scroll at a steady pace with the ones below trailing, words lift as they are sung and held words glow, and finished lines fade out.
- Toggling shuffle during a crossfade no longer loses songs from large queues, and songs added while shuffled stay in the queue when shuffle is turned off.
- Library sync no longer rereads the tags of unchanged songs when one song is added, fonts load without inflating, and the player card clips without a per-frame mask.

- Fixed the queue sheet sometimes not opening from the player after a configuration change.
- Daily Mix and Your Mix now leave out songs in excluded folders as soon as you exclude them.
- Genre pages show the artist image you picked, and multi-artist credits show the first available artist image.
- The player stays dark in the dark theme when system colors are grayscale instead of turning light gray.
- Fixed multi-select action labels to read "Play next" and "Add to playlist" instead of "Next" and "Playlist".
- Fixed tapping the widget not opening the full player when no song was loaded yet by waiting for the first song before expanding the player sheet.
- Fixed ReplayGain mistaking audio-focus ducking and fade volume changes for user volume changes, and corrected EBU R128 gain tags to parse as Q7.8 fixed-point values.
- Fixed playback engine audit issues: ReplayGain follows the session player, effects bypass on USB DAC, TTL on resolved stream URIs, speed-aware crossfade timing, and FadingPlayer cleanup on player swaps.
- Added fast-scroll drag labels to album, artist, genre, folder, playlist, and mix lists, and gave the mixes tab its own scrollbar.
- The Play button on mix and playlist details now shows Play, Pause, or Resume based on what is playing and toggles playback instead of always restarting.
- Tapping any widget now opens the full player directly instead of just the home screen.
- Made the widget Up Next list scrollable with up to 20 upcoming songs instead of a fixed 2-3.
- Added an opt-in "Allow insecure connections" setting for self-hosted servers with self-signed certificates, moved user-installed certificates to debug builds only, and fixed notification permission crashes, BLE audio output detection, splash theme attributes, and Korean plural formats.

## [2.0.2] - 2026-12-09

- Genre cards now use two asymmetric corner presets and wider 1.6f cards, with long titles scrolling instead of ellipsizing.
- Added an optional online services onboarding step and a Last.fm artist bio opt-in, off by default, with its own Settings toggle and search entry.
- User mixes now auto-refresh in the background when the library, favorites, or listening stats change, with a shuffle button on mix cards and working menus on mix details.
- Redesigned the Song, Lyrics, and Recap share cards and share sheets with Material 3 Expressive styling.
- Improved the app update flow with an expressive update sheet, cancellable downloads, and a new-version changelog trigger.
- Improved data storage, auto-backup reliability, backup and download notifications, and storage cleanup.
- Fixed the OGG file extension detection for downloads served as application/ogg.
- Redesigned Manage Folders and the folder picker with Material 3 Expressive multi-select and reliable backup restore.
- Fixed SD card remount auto-rescan and reactive folder filter refresh without restarting the app.
- Improved color scheme palettes and redesigned the scheme picker and editor.
- Made action bottom sheets scrollable and balanced the mix card action pills.
- Fixed asymmetric GenreCard corners snapping to sharp edges at rest.
- Unified Material 3 Expressive top bars, sheets, loaders, and surface containers.
- Redesigned Glance widgets with Material 3 Expressive layouts.
- Removed the static widget seekbar, fixed the 4x4 default height and clipping, and balanced 4x2 spacing.
- Fixed artist bio fetching with a MusicBrainz and Wikipedia fallback when Last.fm is unavailable, gated Choose artist behind the external bios setting, and redesigned the bio card.

## [2.0.2-beta] - 2026-12-02

- Fixed the Hindi and Portuguese queue plurals that hardcoded '1' instead of using the track count, which failed lint because those languages treat 0 as singular.
- Fixed the seven failing unit tests by keeping Jellyfin disc numbers during sync and loading artist detail data after the ViewModel properties are initialized.
- Fixed the French queue plural that hardcoded '1' instead of using the track count, which failed lint because French treats 0 as singular.
- Missing translations no longer fail the build, as MissingTranslation is now a warning instead of an error.
- Fixed the malformed French strings_presentation_batch_g.xml that broke the build, where a string was closed too early and left two lines of text outside its tag.
- Removed four duplicated French strings and one French-only string with no English source from the French translations.
- About now lists all maintainers and shows an offline Contributors section with GitHub contributors and Crowdin translators.
- Fixed Navidrome artwork URIs being treated as local media.
- Fixed the search bar width alignment and bottom spacing on the Search screen.
- Fixed the contributors workflow so it can read the Crowdin credentials from the main environment and fill the Contributors list.
- Removed the app rebrand dialog and its strings, and replaced the remaining PixelPlayerOSS name with Startune Music in translations.
- Jellyfin songs and albums now keep every genre the server lists, joined with '; ', instead of only the first.
- Album sections now carry the album's dominant genre, taken from the songs' genre tags.
- Fixed the update check falling back to the changelog when the GitHub API returns a response it cannot parse.
- Fixed the Top Songs, Recently Played and Listening Stats detail screens opening on the first range with activity, like Home does, instead of an empty default tab.
- Scrollbars now fade out when idle and only show while scrolling, except on the fast-scroll lists in Library where they stay visible as a jump control.
- Added a Jump back in section on Home showing the four most recently played albums, artists, playlists and mixes.
- The full player now shows the playback source under Now Playing, such as the album, artist, playlist or mix the queue came from.
- The Jump back in section on Home no longer shows its title, and the gap to For You Mix is tighter.
- The full player can now show audio bars behind its bottom controls, off by default and switchable in Settings under Playback.
- Fixed the audio visualizer showing no bars on devices where audio offload is on, by switching offload off while the visualizer is enabled.
- Replaced the audio visualizer capture with a direct tap of the player's own audio stream, after the system visualizer effect proved unreliable on this device.
- Reworked the audio visualizer into one continuous log-frequency spectrum, so bass blends into mids and treble with no separate bands and quiet frequencies stay visible.
- The audio visualizer is now a mirrored spectrum with the bass at the centre and the treble at both edges, with a gentle treble lift and a wider dynamic range so high frequencies stay visible.
- Recap headlines now always show their full text, shrinking to fit instead of cutting off with an ellipsis.
- Share cards now show the app icon next to the Startune Music wordmark.
- The recap share card no longer shows the decorative shape beside the Startune Recap label.
- The Home header pill now shows the app icon next to the Startune Music wordmark.
- The gaps between the Home sections now match at 24.dp.
- The Top Songs pagers on Home and in genre details now animate their height with an expressive spring when a page has fewer songs.
- Tapping the playback source under Now Playing opens that album, artist, playlist or mix, and a source name too long for the bar now scrolls instead of cutting off.
- Added a built-in equalizer with bit-perfect USB audio output for supported DACs.
- Jellyfin favourites now sync both ways, so liking a song on the phone updates Jellyfin and vice versa.
- Added an opt-in setting to group local albums by title instead of by album artist.
- Album and artist detail titles are now centered when expanded and dock to the left edge of the top bar when collapsed.
- Long song, artist, playlist and folder titles now scroll instead of cutting off with an ellipsis in lists, the queue, search results and Home cards, and artist, mix, genre and artist list top bars scroll long titles when collapsed.
- Playing from the Home lists now shows where the song came from under Now Playing, with For You Mix, Top Songs, Recently Played, Forgotten Favorites and Fresh finds as sources, and tapping the Top Songs or Recently Played source opens that list.
- The add-to-playlist picker now switches to grid view when the grid button is tapped, and a selected playlist shows only the checkbox instead of a checkbox plus a check circle.
- The search bar on the Search page now lines up with the content below it at 20.dp on both sides, and the search results list and filter chips use the same 20.dp inset.
- The beta info sheet now shows the installed version in its welcome title and tells beta builds apart from stable releases by version instead of build type.
- The nightly builds section in the beta info sheet now describes the weekly beta builds instead.
- Genre cards now have a randomized corner radius per card, between slightly rounded and very rounded, so each genre has its own outline.
- The queue list scrollbar now stays visible, like the Library and playlist lists, instead of fading out when idle.
- The Library Artists, Playlists and Genres grids now show a scrollbar like their list views, instead of never showing one.
- Fixed the lint gate blocking the beta: the visualizer tap now opts in to the Media3 unstable API, and 81 unreferenced locale-only translations reintroduced by the upstream sync were removed.
- The For You Mix hero on Home now uses a dedicated layout per collage pattern, with its own title style, shuffle placement and album-art arrangement, instead of one shared header and collage.
- Album titles now scroll when they are too long to fit, in lists and on detail screens.
- The add-to-playlist picker now offers a grid view with checkboxes.
- On wide screens the Your Mix header and album collage now sit side by side.
- Removed unused string resources, merged duplicate strings and marked non-translatable values, and regenerated the lint baseline.
- Jump Back In artist artwork now fills the 64dp slot flush with the card corners instead of showing as a circle.

## [2.0.1] - 2026-11-24

- Artist bios now resolve shared names by MusicBrainz ID, with a picker when the name belongs to more than one artist.
- The Search browse page and the search history list now have the same bottom clearance as Home, and the browse page scrolls so every section stays reachable.
- The playlist multi-select sheet now shows each selected playlist's real cover in its header instead of an initial letter.
- Delete moved to the very bottom of the playlist multi-select sheet, below Export, Merge, and Share.
- Removed the header more menu from the artist and genre nested lists, and restored the per-song more menu on their song rows.
- Mixes now show Rename and Delete in their library more menu, like regular playlists.
- Detail more menus now share one header design: an options title and the item name, with no artwork.
- Removed the shuffle button from the genre top songs list.
- The artist all songs list now defaults to sorting by play count, matching the top songs on the artist page.
- Playing a song in the middle of a list now fills the queue with the whole list, with the songs before it moved to the bottom.
- The Last.fm login timeout is now 30 seconds, and a failed login now names the actual reason instead of only saying network error.
- Fixed Last.fm login failing with a server error in release builds by pinning the login request field names against R8 renaming.
- Removed the Last.fm scrobbling configuration sliders; a track now scrobbles when it counts as played.
- Last.fm and ListenBrainz now receive only the first artist instead of the combined artist tag.
- Accounts now lists connected services as segmented rows like the other settings screens instead of large cards.
- Last.fm hides the Now Playing option while scrobbling is disabled.
- All lists now use the same 30dp bottom clearance as the Library lists.
- Changing the sort in artist and genre detail lists now returns to the top instead of jumping mid-list.
- The Daily Mix now rotates from day to day.
- Clearing the queue now uses range removals instead of removing one song at a time.
- The exact speed dialog now stays open while its keyboard shows.
- A saved custom equalizer preset now applies when playback starts.
- Opus files are now labeled Opus in format compatibility.
- The fade-out now reports a pause as soon as the fade starts.
- Previous and next controls stay left-to-right in RTL layouts, and the seek bar thumb stays on its progress.
- MusicBrainz IDs are now read from embedded track tags.
- Literal plus signs in artist names are now preserved, and indexed track tags refresh when rescanned.
- Songs can now be sorted by date modified.
- Filename sorting and secondary song ordering are now available in library sorting.
- Artists can now be filtered by their visible track count.
- The metadata editor now keeps its actions visible after the keyboard is dismissed.
- Embedded audio source links can now be opened from the song info sheet.
- Navidrome covers now honor the selected cover quality.
- Expanded playback now fits landscape windows.
- External local artwork reads no longer block the UI.
- Navidrome songs with non-alphanumeric IDs now play.
- Song search now also matches artist credits and lyrics.
- Brazilian Portuguese, Czech, and Slovak translations were added.
- Artist and playlist tracks now support range selection between two selected songs.
- Songs can now be swiped to add them to the queue or play them next, and Home mixes open song options on long-press.
- Whole cloud libraries can now be queued for offline download, and completed downloads can be exported to a chosen folder.
- Interrupted exports from completed cloud downloads now resume instead of starting over.

## [2.0.1-beta] - 2026-11-18

- The Reset to default row in the library artist menu now shows the danger color like every other destructive action.
- A playlist cover no longer sticks at 3 tiles when the playlist has more albums or several of the first songs share one artwork: the cover now scans past the first few songs until it finds 4 different artworks.
- The nested detail lists no longer show a more menu on every song, so the rows are clean.
- The changelog now renders its markdown instead of showing it as raw text, so bullets are proper list rows and the beta install warning shows as a highlighted quote.
- Dropdown menus are gone everywhere: the bookmark sort, the theme card menu, the detail hero "+" menu, and the create-mix generation-mode picker all open a bottom sheet now, so no screen uses a dropdown menu anymore.
- Artist, album, genre, playlist, and mix detail more menus now open a bottom sheet with the same design as the library list and include the playback actions (Play, Shuffle, Play next, Add to queue, Add to playlist) alongside each page's own actions, so the detail and library menus no longer miss what the other has.
- Multiple-selection menus now use the same Expressive list rows as the single-item more menus, so songs, playlists, albums, and genres all share one menu design.
- Home Top Tracks now falls back to the most recent range with plays when there are no plays today, so the section no longer stays empty after a restore.
- Backup now has a separate Custom themes section, so custom themes are no longer buried inside Global settings.
- Checking for updates now falls back to the changelog file when the GitHub API rate limit is hit, so it no longer fails with "Couldn't check update" on shared mobile IPs.

## [2.0.0] - 2026-11-15
- Removed the "How backup works" banner from Data & Storage.
- Removed everything F-Droid related.
- Every detail page and list row now has one shared more menu (artist Change photo and Reset to default, album Go to Artist, genre Add to queue, Play next, and Add to playlist, plus Rename and Delete for playlists and Open as playlist for folders).
- More menu icons now use the Set as sound style (secondaryContainer circle, secondary icons) with Delete keeping its error styling, and the sheets use surfaceContainerLow so the cards stand out.
- The Now Playing more button now opens the song menu, Delete is the last row in the song more menu, and the collection more menu keeps its backgrounds.
- Removed the Find on MusicBrainz entry from the song more menu (the backend stays for ListenBrainz).
- The Bookmarks screen top bar now has a sort button instead of a dead bookmark icon, and the FAB is removed.
- The Browse section is now called Forgotten Favorites and covers every song with at least one play, not only liked songs.
- The About screen app icon now uses the cookie shape and the splash-screen mark so it follows the theme.
- The Home changelog button now uses the NewReleases icon, and the About page gains a Changelog row.
- Theo Vilardo is now listed as "Author" of the original PixelPlayer.
- The themed launcher icon now has its own monochrome layer scaled inside the safe zone.
- The "Group by album artist" setting is gone, replaced by an Album Artists tab (off by default, enabled in Edit tabs).
- The library now indexes songs on SD cards and USB volumes, not only internal storage.
- Library empty states now use the shared ExpressiveEmptyState design, and all empty states use the single ExpressiveEmptyState component.
- Playlist and mix thumbnails no longer repeat a cover.
- Artwork that fails to load is now retried twice, 300 ms apart.
- The Artists tab count now uses the same union as the detail page, and artist detail pages show compilation tracks again.
- Collection views now have a grid/list toggle next to Sort, and collection more menu covers are back to the stacked cluster.
- Detail top bars are now aligned to the album and artist detail reference, and the genre detail page is restored to its own design.
- The genre detail header now has a shuffle button, the title snaps into the top bar on scroll, and the song count shows as a subtitle.
- The genre detail back button and title now use the max-contrast color for the header gradient so they stay readable.
- The playlist detail collapsed title and subtitle now dock to the left, and the expanded title is centered under the cover.
- The song menu Share row now opens a 9:16 share card (Song Card and Lyrics Card) instead of sharing the audio file directly.
- The share card background is now the album's primaryContainer (flat) with the outer area in surfaceContainer, the lyrics panel uses surfaceContainerHighest, and the text is centered with the card itself centred.
- Sharing a recap now opens the share-card sheet, and the recap summary is redesigned as a poster (top-5 lists, artist photo, minutes hero).
- The recap now follows the selected Stats tab, and each build starts on the next colour of the theme.
- Tapping Instagram Story now sets the card as the story background instead of the sticker overlay.
- Lyrics card text is now cleaned of all timestamp stamps and voice tags, and the share sheet resolves lyrics through the same stored chain the player uses.
- Now Playing and the mini player now use the PixelPlayerOSS primaryContainer at full opacity, with text in onBackground and onPrimaryContainer so it stays readable.
- The Now Playing bottom row now shares one secondary Fixed hue (only alpha marks on vs off) with the inactive buttons visible again, and the top-bar actions are a segmented button group with the Cast icon.
- Now Playing buttons are back where they were before the 2026-11-11 swap (lyrics and more chips beside the title), and the button groups are 2dp apart.
- Cast support is added (framework, session layer, local media server with transfer, player wiring, and the redesigned Connect device sheet).
- Navidrome songs can now be downloaded for offline playback, the same as Jellyfin.
- Full theme customization is now available (every color role settable, rainbow picker, reset to Auto), and theme export is a full theme (format v3).
- All eight built-in themes are recreated from their official palettes, and the rainbow now follows the selected theme's official accents at one consistent level.
- Low-emphasis text is readable again in every theme (search placeholder, bottom nav labels, bookmark icon, and Recently Played timeline labels).
- Accent containers now sit correctly against the surface, mix cards are visible again, and the current song row is highlighted again.
- The rainbow icon color is consistent now (one fixed foreground: black in dark mode, white in light mode), Settings main-list icons no longer use the rainbow, and the Notifications and Behavior icons are now solid.
- The changelog now loads from the raw CHANGELOG.md file instead of the GitHub API, and the Home top bar shows the app name instead of "Stable" or "Debug".
- Every scrollable page now uses the same ExpressiveScrollBar.
- Added a "Last opened tab" option in Default Tab settings.
- Settings sub-page descriptions match the main Settings page again.
## [2.0.0-beta] - 2026-11-11

First beta of the Kotlin rewrite: Startune Music rebuilt as a native Kotlin app, analytics-free.

> If you installed one of the earlier test APKs, uninstall it first. This beta is signed with the release keystore, so it cannot update over the throwaway-signed test builds.

## [1.0.5] - 2026-07-24

### ⚙️ Changed

- Replaced `useGuardedRouter` 900ms guard delay with direct router calls to prevent dropped navigation events and blank screens. (@abdrhmniqbal)

### 🧩 Fixed

- MiniPlayer component maintained persistently in DOM tree with transform animations to prevent disappearing on rapid transitions. (@abdrhmniqbal)
- Removed `isFetching` check from artist & album detail screens to prevent infinite loading spinners on background refetches. (@abdrhmniqbal)
- Created Expo Config Plugin (`with-startune-modules`) to auto-register custom native modules (`BatteryOptimizationModule`, `AppUpdaterModule`) in `MainApplication.kt` during prebuilds and EAS builds. (@abdrhmniqbal)
- Fixed GitHub Actions release workflow 403 error by using `workflow_call` and `contents: write` permissions for attaching release notes. (@abdrhmniqbal)
- Prevented repeated Deezer API queries for artists with existing cached artwork and added an in-memory query cache for artist image lookups. (@abdrhmniqbal)

## [1.0.4] - 2026-07-21

### ⚙️ Changed

- Replaced `react-native-audio-browser` with custom pure modules and explicitly pin Node 24 for APK releases. (@abdrhmniqbal)
- Consolidated navigation, logging, and localization wrappers. (@abdrhmniqbal)
- Player projector now syncs based on meaningful state updates rather than playback ticks to prevent UI stutters. (@abdrhmniqbal)
- Moved Deezer artist queries entirely to the client side, dropping Last.fm integration for bios. (@abdrhmniqbal)
- Cleaned up build scripts: migrated to Bun, removed dead metadata retrievers, and pinned trusted deps. (@abdrhmniqbal)

### 🧩 Fixed

- Playlist active track hydration no longer gets wiped on restore. (@abdrhmniqbal)
- Queue list fast-scroll crash fixed by dropping mismatched `getItemLayout`. (@abdrhmniqbal)
- Player no longer forces full re-render of queue items on every tick. (@abdrhmniqbal)
- TrackInfo anchors to bottom reliably in compact, lyrics, and queue views. (@abdrhmniqbal)
- Last.fm scrobbler now sends only the primary artist name. (@abdrhmniqbal)
- Notification handlers execute at the right time, decoupled from render bodies. (@abdrhmniqbal)
- Deezer search prefers exact artist matches before falling back to normalized ones. (@abdrhmniqbal)

## [1.0.3] - 2026-07-09

### ✨ Added

- Dev builds default to extra logging so contributors get full diagnostics without manually enabling it. (@abdrhmniqbal)

### ⚙️ Changed

- Categorized the indexer module into cohesive submodules (scan, metadata, external, progress, state, utils) and moved batch utilities into `indexer/utils/batch`. (@abdrhmniqbal)
- Redesigned the now-playing equalizer loader into a continuous, seamless wave with proportional sizing; larger on grid carousels. (@abdrhmniqbal)

### 🧩 Fixed

- Version comparison ignores the local `-dev` build marker so dev builds no longer offer a spurious app update. (@abdrhmniqbal)
- Bottom navigation hides while scrolling and reappears after scroll settles, removing the hide→show→hide flicker. (@abdrhmniqbal)

## [1.0.2] - 2026-07-08

### ⚙️ Changed

- Refactored lyrics module into a single parser and `useLyrics` hook, removing workarounds and duplicate files. (@abdrhmniqbal)
- Collapsed duplicated zoom-transition helpers and thin navigation wrappers. (@abdrhmniqbal)
- Refactored notifications: fixed dedup key, extracted shared pending-route flush, table-driven indexer actions. (@abdrhmniqbal)
- Replaced bootstrap waiter registry with a single bootstrap completion promise. (@abdrhmniqbal)
- Collapsed duplicated cast command try/catch/log boilerplate into one helper. (@abdrhmniqbal)
- Deleted dead history cache-service and duplicated write functions; consolidated play recording into `tracks/repository`. (@abdrhmniqbal)
- Redesigned runtime error state with the canonical `EmptyState`; removed `DatabaseProvider` pass-through. (@abdrhmniqbal)

### 🧩 Fixed

- Last.fm artist refresh: avoid HTTP 406, isolate per-artist failures, add resume cursor. (@abdrhmniqbal)
- Notification-open blank screen: drop stale launch notification replay and gate route until router ready. (@abdrhmniqbal)
- Mini-player not restoring after idle/paused state on reopen. (@abdrhmniqbal)
- Replaced deprecated `FileSystem.downloadAsync` with `File.downloadFileAsync` in artwork cache. (@abdrhmniqbal)
- Bottom bar stays hidden on short (non-scrollable) lists; auto-shows after scroll idle. (@abdrhmniqbal)

## [1.0.1] - 2026-07-04

### ✨ Added

- Native APK download & install with notification progress for in-app updates. (@abdrhmniqbal)
- Battery Optimization as Expo native module (auto-linked, no manual registration). (@abdrhmniqbal)
- Static theme colors auto-generated from CSS as single source of truth. (@abdrhmniqbal)
- Auto-link raw URLs in release notes with shortened display text. (@abdrhmniqbal)

### ⚙️ Changed

- Migrated from app.json to app.config.ts with Expo Modules API for native code. (@abdrhmniqbal)
- Upgraded to Expo SDK 57. (@abdrhmniqbal)
- Migrated file-path.ts from expo-file-system/legacy to modern File/Directory API. (@abdrhmniqbal)
- App-update sheet redesigned with proper snap points (48%, 88%) and matching footer color. (@abdrhmniqbal)
- Removed unused exports (101 symbols across 49 files) and consolidated duplicate utilities. (@abdrhmniqbal)
- Extracted shared detail screen hooks (useArtistDetailData, usePlaybackActions, useDetailScrollHandlers). (@abdrhmniqbal)

### 🧩 Fixed

- Album card crash when handlePress is undefined in horizontal grid. (@abdrhmniqbal)
- Kotlin JVM target mismatch on react-native-image-colors causing build failures. (@abdrhmniqbal)
- All lint warnings resolved (unused imports, useless escapes, unsafe finally, exhaustive-deps). (@abdrhmniqbal)
- Update sheet text now non-selectable with consistent drag handler. (@abdrhmniqbal)

## [1.0.0] - 2026-06-30

### ✨ Added

- 15 new themes: Default, Nord, Dracula, Catppuccin, Tokyo, Gruvbox, Everforest, Rose Pine,
  Solarized, Ayu, Monochrome, Aquamarine, Crimson Pulse, Banana Breeze, Candy Pop. (@abdrhmniqbal)
- Theme search filter on settings screen. (@abdrhmniqbal)
- Opus file artwork extraction support. (@abdrhmniqbal)
- Mic-01 and Playlist-03 icons. (@abdrhmniqbal)

### ⚙️ Changed

- Top-tracks time picker changed from BottomSheet to inline Tabs. (@abdrhmniqbal)
- Top-tracks chart now uses unified data source across all time ranges. (@abdrhmniqbal)
- Pull-to-refresh removed from top-tracks (uses scroll-driven refresh only). (@abdrhmniqbal)
- Native header text size increased app-wide. (@abdrhmniqbal)
- Tabs styling updated to match app color conventions. (@abdrhmniqbal)
- Lyrics zoom level now persists between sessions. (@abdrhmniqbal)
- Library tabs now require explicit long-press drag to reorder, preventing accidental reordering. (@abdrhmniqbal)

### 🧩 Fixed

- Playlist form scrolling blocked when touch starts on track list area. (@abdrhmniqbal)
- Mix artwork missing on action sheet. (@abdrhmniqbal)
- Mix visuals no longer overlap with reserved genre colors. (@abdrhmniqbal)
- Sleep timer not applying selected duration correctly. (@abdrhmniqbal)
- Settings search missing some entries. (@abdrhmniqbal)

## [1.0.0-rc.2] - 2026-06-29

### ✨ Added

- Custom sort order option on playlist detail screen. (@abdrhmniqbal)
- Update timestamp display on mix detail page. (@abdrhmniqbal)

### ⚙️ Changed

- Restructured settings page layout for visual consistency. (@abdrhmniqbal)
- Unified playlist creation, editing, and save-to-queue flows. (@abdrhmniqbal)

### 🧩 Fixed

- Mixes not refreshing after daily/weekly DB regeneration. (@abdrhmniqbal)
- Sheet components crashing or failing to mount in library genres and album detail views. (@abdrhmniqbal)
- Full player not dismissable when launched from external file deep-links. (@abdrhmniqbal)
- Action sheet content clipped due to conflicting snap points. (@abdrhmniqbal)
- Multi-artist split name display formatting. (@abdrhmniqbal)

## [1.0.0-rc.1] - 2026-06-25

### ✨ Added

- Adaptive theme system with Nord, Catppuccin (Latte/Mocha), Dracula, and Alucard variants. (@abdrhmniqbal)
- Last.fm integration with artist bio, artwork, scrobbling, and authentication. (@abdrhmniqbal)
- Daily Mix and For You Mix with custom layouts and persisted state. (@abdrhmniqbal)
- Collection action sheet and artwork grid for mixes. (@abdrhmniqbal)
- Backup and restore settings with automatic backup option. (@abdrhmniqbal)
- Onboarding flow covering theme, folder filters, permissions, and battery settings. (@abdrhmniqbal)
- Search indexing with auto-scroll and UI highlighting. (@abdrhmniqbal)
- Top-tracks timespan picker with chart update time display. (@abdrhmniqbal)
- Album artist metadata support. (@abdrhmniqbal)
- Play and shuffle buttons on artist detail page. (@abdrhmniqbal)
- Expanded media action sheets across library views. (@abdrhmniqbal)
- Reorderable and toggleable library tabs via settings. (@abdrhmniqbal)
- Force-update mixes action with danger dialog. (@abdrhmniqbal)
- Reset search history option in settings. (@abdrhmniqbal)
- User feedback feature. (@abdrhmniqbal)
- Polled progress for time indicator. (@abdrhmniqbal)
- Fallback to lrclib API when local lyrics are missing. (@abdrhmniqbal)
- Lyrics extracted and persisted during indexing for faster playback. (@abdrhmniqbal)

### ⚙️ Changed

- Last.fm authentication reworked for improved reliability. (@abdrhmniqbal)
- Direction-aware entering/exiting animations for library tabs. (@abdrhmniqbal)
- Icons added to player action menu. (@abdrhmniqbal)
- Faster app startup by deferring cached track loading and initial scan. (@abdrhmniqbal)
- Redesigned track metadata sheet UI. (@abdrhmniqbal)
- Redesigned Last.fm integration flow with shared bottom-sheet inputs. (@abdrhmniqbal)
- Refined backup UI flow and consolidated automatic backup options. (@abdrhmniqbal)
- Redesigned settings layout grouped by intent. (@abdrhmniqbal)
- Improved rainbow color contrast across themes. (@abdrhmniqbal)
- Removed outer borders on settings to match borderless style. (@abdrhmniqbal)
- Refined What's New typography. (@abdrhmniqbal)
- Smoother audio crossfade transitions. (@abdrhmniqbal)
- Improved track action sheet design. (@abdrhmniqbal)

### 🧩 Fixed

- Shuffle not applying correctly when starting playback. (@abdrhmniqbal)
- Player queue rendering, shuffle settings, history scrobbling, and playlist form layout. (@abdrhmniqbal)
- Playback not preserved when app is reopened or dismissed. (@abdrhmniqbal)
- Startup playback and settings state not restored correctly. (@abdrhmniqbal)
- Duplicate mix visual presets causing overlapping colors. (@abdrhmniqbal)
- Random blank screen after navigation. (@abdrhmniqbal)
- Playlist form track list not scrollable. (@abdrhmniqbal)
- Local track artwork overwriting Last.fm artist artwork. (@abdrhmniqbal)
- Albums not split by effective album artist. (@abdrhmniqbal)
- Last.fm returning invalid fallback art or placeholder images. (@abdrhmniqbal)
- Last.fm authentication not working with mobile flow. (@abdrhmniqbal)
- Restore backup CTA appearing in wrong step. (@abdrhmniqbal)
- Duplicate artist entries in indexer causing duplicates in lists. (@abdrhmniqbal)
- Poor contrast on artist detail overlay. (@abdrhmniqbal)
- Slow external file playback handoff. (@abdrhmniqbal)
- Sleep timer not stopping at track end or play count limit. (@abdrhmniqbal)
- Startune Music deep-link scheme not registered. (@abdrhmniqbal)
- Notification player deep-link broken. (@abdrhmniqbal)
- Repeat mode behavior incorrect at queue end and on manual skips. (@abdrhmniqbal)
- Metadata year not parsed correctly from date-like values. (@abdrhmniqbal)
- Malformed UTF-16 prefix in lyrics causing display issues. (@abdrhmniqbal)
- Build failures from missing generated files and invalid dependency version. (@abdrhmniqbal)

## [0.3.0] - 2026-05-03

### ✨ Added

- Help Translate entry in About settings with Crowdin integration groundwork. (@abdrhmniqbal)

### ⚙️ Changed

- Simplified What's New experience; release notes now sourced from GitHub Releases and repository CHANGELOG. (@abdrhmniqbal)
- Refined player and sleep timer layouts for better spacing, stability, and clearer timer state. (@abdrhmniqbal)
- Improved lyrics rendering for timed karaoke markup and wrapped word handling. (@abdrhmniqbal)

### 🧩 Fixed

- Karaoke wrapping showing leading spaces or splitting lyric fragments incorrectly. (@abdrhmniqbal)
- Custom sleep timer selection not waiting for confirmation before applying. (@abdrhmniqbal)
- Update notification not opening latest version popup on tap. (@abdrhmniqbal)

## [0.3.0-rc.5] - 2026-05-02

### ✨ Added

- Sleep timer settings to customize auto-stop behavior. (@abdrhmniqbal)
- Customizable "count as played" threshold value. (@abdrhmniqbal)

### ⚙️ Changed

- Improved player layout with refined controls and better spacing. (@abdrhmniqbal)
- Better karaoke handling for timed lyrics. (@abdrhmniqbal)
- Refined sleep timer option layout with aligned controls. (@abdrhmniqbal)
- Removed unnecessary lyrics view and search route. (@abdrhmniqbal)
- Improved performance by moving database sync outside render phase. (@abdrhmniqbal)

### 🧩 Fixed

- Queue view remounting on every track change, causing previous tracks to disappear. (@abdrhmniqbal)
- Changelog showing versions above installed app version. (@abdrhmniqbal)
- Lyrics screen crash when lyrics unavailable. (@abdrhmniqbal)
- Scale loader animation not animating in some cases. (@abdrhmniqbal)
- Update checker not detecting available versions. (@abdrhmniqbal)
- External player integration not working. (@abdrhmniqbal)

## [0.3.0-rc.4] - 2026-04-30

### ✨ Added

- App update checker. (@abdrhmniqbal)
- Open source license screen. (@abdrhmniqbal)

### ⚙️ Changed

- Improved realtime lyrics performance. (@abdrhmniqbal)
- Improved artwork caching. (@abdrhmniqbal)
- Filter chip on favorites list now hides when no items available. (@abdrhmniqbal)

### 🧩 Fixed

- Split multiple values input not recognizing keyboard input. (@abdrhmniqbal)
- External audio intent handling. (@abdrhmniqbal)

## [0.3.0-rc.3] - 2026-04-29

### ✨ Added

- Save queue to playlist feature. (@abdrhmniqbal)
- "Playing from" indicator on player. (@abdrhmniqbal)
- Track count sort option on genres list. (@abdrhmniqbal)
- Play queue based on search result. (@abdrhmniqbal)

### ⚙️ Changed

- Redesigned favorites list. (@abdrhmniqbal)
- Improved search screen consistency with other screens. (@abdrhmniqbal)
- Improved settings categorization. (@abdrhmniqbal)
- Enhanced audio playback settings with transition and resume behavior. (@abdrhmniqbal)

### 🧩 Fixed

- Not all songs added to queue when using "view more" on lists. (@abdrhmniqbal)
- External audio playback handling. (@abdrhmniqbal)

## [0.3.0-rc.2] - 2026-04-28

### ✨ Added

- Configurable multi-value splitting for artists and genres. (@abdrhmniqbal)
- More language options. (@abdrhmniqbal)
- Incremental indexer updates (no full rescan needed). (@abdrhmniqbal)

### ⚙️ Changed

- Improved split multiple values settings and metadata handling. (@abdrhmniqbal)
- Improved settings page layout. (@abdrhmniqbal)
- Shuffle state now preserved between sessions. (@abdrhmniqbal)

### 🧩 Fixed

- Multiple artists not displayed on UI. (@abdrhmniqbal)
- Navigation issue on multiple value picker. (@abdrhmniqbal)
- Search not working properly. (@abdrhmniqbal)
- Artist artwork not uniform across all screens. (@abdrhmniqbal)
- Queue resetting on track change. (@abdrhmniqbal)
- Deep-link not matching route for external file intents. (@abdrhmniqbal)

## [0.3.0-rc.1] - 2026-04-27

### ✨ Added

- i18n internationalization for multiple languages. (@abdrhmniqbal)
- Audio crossfade configuration. (@abdrhmniqbal)
- Reset listening history option with confirmation dialog. (@abdrhmniqbal)
- Session-only lyric preferences for karaoke mode and zoom level. (@abdrhmniqbal)

### ⚙️ Changed

- Crossfade setting now applied during playback. (@abdrhmniqbal)
- Improved indexer performance for batch processing. (@abdrhmniqbal)
- Player and notification icons now use visible white assets. (@abdrhmniqbal)

### 🧩 Fixed

- Audio file open intents not working. (@abdrhmniqbal)
- Artist header actions unstable. (@abdrhmniqbal)
- Track list action spacing inconsistent. (@abdrhmniqbal)
- Lyrics not caching resolved sources. (@abdrhmniqbal)
- Completed indexer notification tap not handled. (@abdrhmniqbal)
- Angle-bracket and timed markup lyrics not supported. (@abdrhmniqbal)
- Playlist detail tracks not sorted properly. (@abdrhmniqbal)
- Notification icon not uniform across Android versions. (@abdrhmniqbal)
- Missing track details causing React Query instability after file deletion. (@abdrhmniqbal)
- Search input overlapping back button during focus transition. (@abdrhmniqbal)
- Player drag-to-close responding from entire interface instead of drag handle only. (@abdrhmniqbal)
- Duplicate rapid taps to same navigation target causing navigation issues. (@abdrhmniqbal)
- Decorative chevrons on playlist and folder rows blocking row taps. (@abdrhmniqbal)
- Back button on detail screens requiring two taps. (@abdrhmniqbal)

## [0.2.2] - 2026-04-25

### ✨ Added

- Dedicated full-player route with zoom-style presentation. (@abdrhmniqbal)
- "Recently Added" search destination for newly indexed tracks. (@abdrhmniqbal)
- Playback session snapshots: queue position restored after app restart. (@abdrhmniqbal)
- Track counts on genre cards. (@abdrhmniqbal)
- Shared themed refresh control across major screens. (@abdrhmniqbal)

### ⚙️ Changed

- Refined album, artist, playlist, and player transitions with zoom presentation. (@abdrhmniqbal)
- Reworked search screen composition and keyboard handling. (@abdrhmniqbal)
- Refreshed home, library, settings, and shared UI surfaces. (@abdrhmniqbal)
- More reliable play count and listening history recording. (@abdrhmniqbal)

### 🧩 Fixed

- Detail-screen back navigation requiring two taps. (@abdrhmniqbal)
- Search back button overlapping typed query text during focus transition. (@abdrhmniqbal)
- Recent-search playlist artwork showing single image instead of collage. (@abdrhmniqbal)
- Zoom-transition backgrounds not rendering correctly. (@abdrhmniqbal)
- Expo Router "Too many screens defined" warnings from extraneous Home route declarations. (@abdrhmniqbal)
- Back button overlapping search input. (@abdrhmniqbal)

## [0.2.1] - 2026-04-16

### ⚙️ Changed

- Playlist picker selection handling unified for player and track action sheets. (@abdrhmniqbal)

### 🧩 Fixed

- Duplicate navigation/tab bars on search detail screens (album, artist, playlist). (@abdrhmniqbal)

## [0.2.0] - 2026-04-10

### ✨ Added

- "Recently Added" tracks on Search home screen. (@abdrhmniqbal)
- Recent search history with richer targets (albums, artists, playlists). (@abdrhmniqbal)
- Search detail routes for albums, artists, and playlists. (@abdrhmniqbal)
- Genre browsing as a first-class Library tab. (@abdrhmniqbal)
- Indexer run snapshots with retry/backoff handling. (@abdrhmniqbal)

### ⚙️ Changed

- Simplified player session restore for better long-background recovery. (@abdrhmniqbal)
- Removed skeleton loading UIs in favor of direct content and empty states. (@abdrhmniqbal)
- Enhanced grid and list component layout and performance. (@abdrhmniqbal)

### 🧩 Fixed

- Shuffle and queue updates interrupting active playback. (@abdrhmniqbal)
- Playback state transitions unstable when switching tracks from lists. (@abdrhmniqbal)
- Search and detail routing inconsistencies. (@abdrhmniqbal)
- Artwork fallback inconsistent across track, album, and artist surfaces. (@abdrhmniqbal)
- Indexer notifications and autoscan timing unreliable. (@abdrhmniqbal)
- Genre-related screens not visible. (@abdrhmniqbal)
- Artist image fallback on album lists. (@abdrhmniqbal)
- Native repeat mode not preserved across queue resets. (@abdrhmniqbal)
- Stale "preparing" notification overwriting completion notification. (@abdrhmniqbal)

## [0.2.0-rc.2] - 2026-04-02

### ✨ Added

- System notification controls for indexing (pause, resume, cancel, open library). (@abdrhmniqbal)
- Google Cast controls in full player. (@abdrhmniqbal)

### ⚙️ Changed

- Improved navigation transitions for media detail routes. (@abdrhmniqbal)
- Faster indexing with parallel metadata extraction and artwork caching. (@abdrhmniqbal)

### 🧩 Fixed

- Background playback and foreground autoscan freezing. (@abdrhmniqbal)
- Player state not resyncing after shuffle and skip. (@abdrhmniqbal)
- Artist artwork inconsistent between tabs and detail screens. (@abdrhmniqbal)
- Incremental indexing not responding and history not refreshing after playback. (@abdrhmniqbal)
- Progress indexer notification spamming. (@abdrhmniqbal)
- Repeated media permission prompts during autoscan. (@abdrhmniqbal)

## [0.2.0-rc.1] - 2026-03-28

### ✨ Added

- Synchronized lyrics support for embedded lyrics, `.lrc`, and TTML formats. (@abdrhmniqbal)

### ⚙️ Changed

- Settings and preferences consolidated into clearer module ownership. (@abdrhmniqbal)
- Player session persistence separated into dedicated module. (@abdrhmniqbal)

### 🧩 Fixed

- Repeated media permission prompts during autoscan. (@abdrhmniqbal)
- Home history not refreshing after playback activity. (@abdrhmniqbal)

## [0.1.0] - 2026-03-12

### ✨ Added

- Offline local music playback with queue, repeat, shuffle, seeking, and background playback. (@abdrhmniqbal)
- Library browsing for tracks, albums, artists, genres, favorites, folders, and playlists. (@abdrhmniqbal)
- Playlist creation, editing, reordering, and track action sheet flows. (@abdrhmniqbal)
- Full-player UI, mini player, queue view, artist and album detail screens. (@abdrhmniqbal)
- Folder filters, track-duration filters, force reindex, autoscan, battery optimization, and logging controls. (@abdrhmniqbal)
- Track metadata inspection and removable local files. (@abdrhmniqbal)

### ⚙️ Changed

- Major UI redesign across home, library, search, album, artist, playlist, player, and settings. (@abdrhmniqbal)
- Adopted Expo Router with bottom-sheet based full-player flows and HeroUI controls. (@abdrhmniqbal)

### 🧩 Fixed

- Search route handling, navigation history, queue sorting, playback resume, and indexing updates. (@abdrhmniqbal)
- Artist image fallback and genre metadata handling. (@abdrhmniqbal)

## [0.1.0-rc.3] - 2026-03-02

### ✨ Added

- About screen. (@abdrhmniqbal)

### 🧩 Fixed

- History not recorded on track repeat. (@abdrhmniqbal)
- Track action sheet not appearing on first long-press. (@abdrhmniqbal)
- Bottom padding missing on list components. (@abdrhmniqbal)
- Album artist metadata never indexed. (@abdrhmniqbal)
- History missing for manual track selection. (@abdrhmniqbal)
- Routes unable to handle special characters properly. (@abdrhmniqbal)
- Folder filters applied without user confirmation. (@abdrhmniqbal)
- Lists not refreshing immediately after applying filters. (@abdrhmniqbal)

## [0.1.0-rc.2] - 2026-02-28

### ✨ Added

- Player action sheet. (@abdrhmniqbal)
- Full-player bottom sheet. (@abdrhmniqbal)
- Add tracks to playlist from track action sheet. (@abdrhmniqbal)
- Playlist item reordering. (@abdrhmniqbal)
- Queue list reordering. (@abdrhmniqbal)
- Battery optimization settings. (@abdrhmniqbal)

### ⚙️ Changed

- Restructured settings page. (@abdrhmniqbal)
- Full-player UI improvements. (@abdrhmniqbal)
- Track action sheet improvements. (@abdrhmniqbal)
- Upgraded HeroUI sliders. (@abdrhmniqbal)

### 🧩 Fixed

- Inconsistent interface elements across screens. (@abdrhmniqbal)
- Notification click not matching correct route. (@abdrhmniqbal)
- Color contrast on full-player background. (@abdrhmniqbal)
- Notification icon issues. (@abdrhmniqbal)
- Open file functionality. (@abdrhmniqbal)
- Sort logic not handling special characters. (@abdrhmniqbal)
- Selected items not showing on track picker sheet. (@abdrhmniqbal)
- Case sensitivity in sort values. (@abdrhmniqbal)
- Database init blocking UI. (@abdrhmniqbal)
- Playback session not persisting. (@abdrhmniqbal)
- Bottom nav not hiding while scrolling on library tabs. (@abdrhmniqbal)
- Search tab resetting on clear input. (@abdrhmniqbal)
- Albums and artists not filtered correctly. (@abdrhmniqbal)

## [0.1.0-rc.1] - 2026-02-19

### ✨ Added

- Initial project setup and basic UI scaffolding. (@abdrhmniqbal)
- Local library indexing and playback foundations. (@abdrhmniqbal)
- Early iterations of queueing, sorting, and favorites. (@abdrhmniqbal)
