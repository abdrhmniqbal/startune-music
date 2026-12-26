# Automation intents

Startune accepts playback commands from automation apps such as Tasker, Automate and
MacroDroid. The commands are broadcasts to a receiver in the app.

## Turn it on

Automation is off by default. Turn on **Settings, Playback, Allow automation apps**. While it
is off, Startune ignores every command. While it is on, any app on the device can send these
commands, so only turn it on if you use an automation app.

## Sending a command

Send a **broadcast** with:

| Field   | Value |
|---------|-------|
| Action  | one of the actions below |
| Package | `com.startune.music` (debug builds: `com.startune.music.debug`) |
| Extras  | as listed for the action |

The package is required: Android does not deliver broadcasts to an app's receivers unless the
sender names the app.

Extras may be sent as their own type or as text: `minutes:30` and `shuffle:true` both work.
A command with an unknown action, a missing extra or a value out of range is ignored.

### Playback

| Action | Extras | What it does |
|--------|--------|--------------|
| `com.startune.music.automation.PLAY` | none | Plays the current or last queue. With no queue, shuffles the library. |
| `com.startune.music.automation.PAUSE` | none | Pauses. |
| `com.startune.music.automation.TOGGLE_PLAYBACK` | none | Pauses while playing, plays otherwise. |
| `com.startune.music.automation.NEXT` | none | Skips to the next song. |
| `com.startune.music.automation.PREVIOUS` | none | Goes to the previous song, like the Previous button. |
| `com.startune.music.automation.SHUFFLE_ALL` | none | Plays a shuffled sample of up to 500 songs from the library. |

### Play something

| Action | Extras | What it does |
|--------|--------|--------------|
| `com.startune.music.automation.PLAY_PLAYLIST` | `playlist_id` or `playlist_name`, optional `shuffle` | Plays a playlist. `playlist_id` wins when both are set. A name matches exactly first (ignoring case and accents), then a unique playlist starting with it, then the shortest playlist containing it. Folder playlists do not resolve here. |
| `com.startune.music.automation.PLAY_ALBUM` | `album`, optional `artist`, optional `shuffle` | Plays the album with that name. When `artist` is set, only albums by that artist match. |
| `com.startune.music.automation.PLAY_ARTIST` | `artist`, optional `shuffle` | Plays the artist's songs. |
| `com.startune.music.automation.SMART_MIX` | `prompt`, optional `length` (1 to 100, default 25) | Makes a Smart Mix for the prompt, offline, and plays it. Like a mix made in the app, it counts in Smart Mix history. |

Album and artist names match exactly first, ignoring case. When there is no exact match, the
closest search result plays, so a partial name still works. When nothing matches, what is
playing keeps playing.

### Sleep timer

| Action | Extras | What it does |
|--------|--------|--------------|
| `com.startune.music.automation.SLEEP_TIMER` | `minutes` (0 to 1440) | Stops playback after that many minutes. `0` cancels the timer. |

### Limits

Names (`playlist_id`, `playlist_name`, `album`, `artist`) are at most 200 characters, `prompt`
at most 500.

## Examples

### Tasker

Task, **Send Intent**:

- Action: `com.startune.music.automation.PLAY_PLAYLIST`
- Extra: `playlist_name:Morning`
- Package: `com.startune.music`
- Target: Broadcast Receiver

### adb

```sh
adb shell am broadcast -a com.startune.music.automation.SLEEP_TIMER \
  -p com.startune.music --ei minutes 30
adb shell am broadcast -a com.startune.music.automation.SMART_MIX \
  -p com.startune.music --es prompt "chill 90s rock"
```

## Starting from the background

Android 12 and later limit how apps start playback from the background. Startune tries to start
its playback service in the foreground and, when Android refuses, asks the media session
instead. On Android 15 and later, playback started that second way may not get audio focus. To
make commands start playback reliably while Startune is closed, set its battery usage to
**Unrestricted** in Android's app settings. Commands that control what already plays (pause,
next, previous) are not affected.
