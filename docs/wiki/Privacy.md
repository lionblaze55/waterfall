# Privacy

Waterfall has **no internet permission**. Android does not let it open any network connection,
so nothing it sees can leave your phone through Waterfall.

What Waterfall reads, and why. Everything is kept on your phone:

| What | Why | Stored |
| --- | --- | --- |
| The list of installed apps | It is a launcher | No (read each time) |
| Which apps you open and when | Ranking search results; can be turned off and cleared | Yes, counts and last-opened time only |
| Notifications (if you allow it) | Previews under favorites, dots | No, kept in memory only |
| Media sessions (with notification access) | Media controls | No |
| Next alarm | The glance row | No |
| Calendar (if you allow it) | The next event in the glance row | No |
| Weather your weather app shares (if you turn sharing on there) | The weather beside the clock | The latest temperature, condition and air quality only; the place name and coordinates in the message are ignored |
| Your settings, favorites, folders, renamed and hidden apps | Running the launcher | Yes, in the app's private storage and in backups you set up |

The optional screen lock accessibility service is used only to lock the screen. It does not read
window content (`canRetrieveWindowContent` is off).

Waterfall never fetches weather: it has no way to. Weather apps such as Breezy Weather and Weather
Master can share their latest reading with apps on your phone, in the format the Gadgetbridge
smartwatch app uses, and Waterfall shows what they send. Nothing goes the other way. Any app could
send such a message, so Waterfall checks it and only ever displays it.

Backups are written only to the folder you choose. Waterfall has no accounts, analytics, crash
reporting or ads.
