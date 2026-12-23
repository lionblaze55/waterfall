# Privacy

Waterfall uses the internet for one thing only: getting its own updates from GitHub.
Nothing it sees on your phone is ever sent anywhere.

An update check is one request to GitHub's API for the latest Waterfall release. It carries
nothing about you or your phone beyond what any web request does: your IP address, and "Waterfall"
as the app name. GitHub's own privacy policy covers that request. Waterfall checks
by itself at most once a day while the update popup is on (Settings → Updates). Turn the popup off
and it only checks when you tap **Check for updates**. If you tap **Update**, it downloads the new
version from GitHub and Android asks you to confirm the install.

What Waterfall reads, and why. Everything is kept on your phone:

| What | Why | Stored |
| --- | --- | --- |
| The list of installed apps | It is a launcher | No (read each time) |
| Which apps you open and when | Ranking search results; can be turned off and cleared | Yes, counts and last-opened time only |
| Notifications (if you allow it) | Previews under favorites, dots | No, kept in memory only |
| Media sessions (with notification access) | Media controls | No |
| Next alarm | The glance row | No |
| Calendar (if you allow it) | The next event in the glance row | No |
| When it last checked for updates | Checking at most once a day | Yes, on this phone only |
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
