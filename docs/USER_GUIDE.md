# RYDNEX user guide

[Bahasa Indonesia](USER_GUIDE.id.md)

This guide walks you through setting up RYDNEX on a spare Android phone mounted on your motorcycle, and using it on the road.

- [1. What you need](#1-what-you-need)
- [2. Install and first setup](#2-install-and-first-setup)
- [3. The home screen](#3-the-home-screen)
- [4. Navigating](#4-navigating)
- [5. Voice commands](#5-voice-commands)
- [6. Saved places](#6-saved-places)
- [7. Connecting your main phone (RYDNEX LINK)](#7-connecting-your-main-phone-rydnex-link)
- [8. Using the intercom button for voice (advanced)](#8-using-the-intercom-button-for-voice-advanced)
- [9. Dock and app drawer](#9-dock-and-app-drawer)
- [10. Trips](#10-trips)
- [11. Settings](#11-settings)
- [12. Ignition automation (root)](#12-ignition-automation-root)
- [13. Updating](#13-updating)
- [14. Troubleshooting](#14-troubleshooting)

## 1. What you need

- A spare Android phone with a 64-bit ARM processor. Android 9 or newer is recommended.
- About 3 GB of free space for maps, a guidance voice and the speech model.
- A phone mount, and USB power from the bike if you can. RYDNEX keeps the screen on while charging.
- Optional extras:
  - A Bluetooth helmet intercom, for hearing directions and giving voice commands.
  - Your main phone with the **RYDNEX LINK** app, for notifications, calls, weather and places.
  - Root (Magisk), for ignition automation.

## 2. Install and first setup

1. Download the latest `RYDNEX-vX.Y.Z-arm64.apk` from [Releases](https://github.com/edgarjuvianno/moto-nav/releases/latest) on the head unit phone and open it. Allow installing from your browser or file manager when Android asks.
2. Press the phone's Home button and choose **RYDNEX** → **Always** to make it the home screen. If Android doesn't ask, go to **Android Settings → Apps → Default apps → Home app**.
3. Open RYDNEX and allow **Location** and **Notifications** when asked.
4. Open the app drawer (grid button, bottom left) → **Settings**. Settings opens on **Setup** while steps are left:
   - **Needed:** **Home screen**, **Location** and **Guidance voice**. Tap **Set**, **Allow** or **Download** next to each.
   - **Features:** voice commands, music controls, the phone link and the intercom button are off until you switch them on. RYDNEX explains what each needs before Android asks. See sections 5, 7 and 8.
5. Download the offline maps for your area: **Settings → Maps**, then **Download** next to an island.

If a step is still missing, RYDNEX reminds you with a banner on the home screen.

RYDNEX works fully offline. You only need internet to download maps, voices and updates, ideally over Wi-Fi.

The signal bars at the top right show your phone's mobile signal: one bar is grey, two or three are orange, four are green. The number of lit bars follows the signal.

## 3. The home screen

<img src="screenshots/home_light.jpg" width="600" alt="Home screen"/>

| Item | What it does |
| --- | --- |
| Search box | Search places and addresses. While you're riding it starts voice input instead. |
| ⛽ Fuel button | Finds the nearest gas stations. |
| ⭐ Star button | Shows your saved places and lets you save your current location. |
| Weather / speed card | While not navigating: the weather from your main phone, or fetched by the head unit itself when it has internet (SIM or hotspot), with a rain chart for the next 12 hours. Without a recent forecast it shows your speed and GPS status. Tap it to open Trips. |
| Side panel | Swipe or tap the dots to switch between **Music** and **Notifications**. Notifications shows the head unit phone's own notifications from every app, plus the ones RYDNEX LINK sends from your main phone. It returns to Music after 15 seconds. |
| Grid button (bottom left) | App drawer, Trips, Find phone and Settings. Locked while riding. |
| Dock icons | Your favourite apps. Long-press an icon to change the dock. |
| Clock, date and batteries | The head unit's battery, and your main phone's battery once RYDNEX LINK is connected. |
| 🎤 Mic button | Voice commands. |

RYDNEX considers you riding above 15 km/h, and stopped after 20 seconds below 5 km/h. While riding, the app drawer is locked and the search box switches to voice.

**Screen on and off:** turning the screen off always brings RYDNEX back to the map, and turning it on plays the splash animation.

**Music controls:** to show what's playing, RYDNEX needs notification access. Turn it on from **Settings → Setup → Music controls**, or tap the song title once.

## 4. Navigating

1. Search for a place, tap the fuel or star button, or use a voice command. Search results, place details and saved places open in a panel on the left, next to the map.
2. Pick a result and tap **Start**. The route preview shows the time, distance and stops. Tap **+ Add stop** to stop somewhere on the way, then tap **Start**. While you're riding, navigation starts right away without the preview.
3. Turn-by-turn voice guidance starts automatically, so you don't need to tap anything else.
4. While navigating, tap **+ Add stop** at the bottom left, pick a place, check the new route and tap **Continue**.

Routes always avoid toll roads and motorways.

## 5. Voice commands

Tap the 🎤 button, or use your intercom (see [section 8](#8-using-the-intercom-button-for-voice-advanced)), then speak **in English** once the listening screen appears.

| Say | What happens |
| --- | --- |
| "navigate to Garut", "take me to Alun-Alun Bandung" | Searches the place and shows the results |
| "find a gas station", "gas station", "fuel" | Searches nearby gas stations |
| "find a hospital", "pharmacy", "parking", "mosque", "ATM" | Searches nearby places of that type |
| "take me home", "go home" | Navigates to your saved place called **home** |
| "navigate to office" | Navigates to a saved place by its nickname |
| "next song", "previous song" | Skips tracks |
| "pause music", "play music" | Pauses or resumes |
| "open Musicolet", "open apps" | Opens an app or the app drawer |

Short and clear phrases work best. Words like "nearest" and "near me" are fine. Place names that are hard to pronounce in English can be misheard, so save the places you visit often (see [section 6](#6-saved-places)) and call them by an easy nickname.

## 6. Saved places

Bookmarks and Trip planner open in a **floating left panel** over the full map with a quick **`Saved | Trips`** tab switcher:

- **Save where you are:** tap ⭐ → **Save my current location**.
- **Save a place:** tap a place on the map or in the search results, then tap **☆ Save**. Place previews also show distance and compass **Bearing**, plus **`+ Plan`** to start or add to a multi-stop route directly from that spot.
- Give each place a short nickname you can say, such as **home**, **office** or **gym**. Then say "take me home" or "navigate to office".
- **Delete:** open **Saved** (⭐ or the app drawer → **Bookmarks**), tap the place, then **Delete**.

## 7. Connecting your main phone (RYDNEX LINK)

**RYDNEX LINK** is a small companion app for your main phone (Android 12 or newer). It links to RYDNEX over encrypted Bluetooth.

What you get:
- Notifications from the apps you choose, with their real icons, as a 5-second banner at the top plus a list in the Notifications panel. A notification you open or dismiss on the phone disappears from the head unit too.
- An **Incoming call** banner with the caller's name, for phone calls and app calls such as WhatsApp. It disappears when you answer or decline on the phone.
- Weather for your phone's area, with a 12-hour rain chart and a heads-up banner when rain is expected in the next hour.
- **Places from your phone**: in Google Maps, Waze, OsmAnd, OpenStreetMap, HERE WeGo or Organic Maps (or as plain coordinates), tap **Share → RYDNEX LINK**, then **Navigate**, **Show on map** or **Save place**. If the bike is off, the place waits and goes out when RYDNEX connects. While you're navigating, a new route waits for **Go** instead of replacing yours.
- Your main phone's battery level, with a warning at 20% or below.
- **Find phone**: open the app drawer → **Find phone**. Needs **Find phone** switched on in RYDNEX LINK. Your main phone rings at full alarm volume, even on silent, until you tap **Found it** on either screen, or for 60 seconds.

Setup:
1. Install `RYDNEX-LINK-…apk` from [Releases](https://github.com/edgarjuvianno/moto-nav/releases/latest) on your main phone. If Google Play Protect says the app was blocked, see [Installing when Play Protect blocks it](#installing-when-play-protect-blocks-it) below.
2. On the head unit, turn Bluetooth on. In **Settings → Setup**, switch on **Phone link**.
3. On the head unit, open **Settings → Phone link → + Pair a phone**. It shows a 4-digit PIN; pairing stays open for 2 minutes. Location must be on in the head unit's Android settings, otherwise Android hides its pairing prompt and the button stays greyed out.
4. On the main phone, open RYDNEX LINK and tap **Pair with RYDNEX**. Pick RYDNEX, then type the PIN. The first time, Android shows the same 6 digits on both screens: tap **Pair** on both. After 3 wrong PINs pairing closes; tap **+ Pair a phone** again for a new PIN. RYDNEX LINK 1.6.0 or newer is needed to pair.
5. In RYDNEX LINK, allow **Nearby devices** under **Needed** if it's still there. Then switch on the **Features** you want: **Forward notifications & calls**, **Weather on RYDNEX**, **Link status** and **Find phone**. Each one explains what Android will ask before the prompt, and everything off works without it. If Android won't give notification access, the app shows how to allow restricted settings (**App info → ⋮ → Allow restricted settings**).
6. In RYDNEX LINK, open **Notifications** and switch on the apps you want on the bike. Every app starts off. Phone calls always come through.

Android then asks once more on the head unit screen: allow it. This makes the head unit appear to the phone as a connected Bluetooth device (a media-key remote that sends nothing), so Samsung One UI can start Driving mode or Routines tied to it.

From then on the phone connects by itself within seconds of the head unit turning on. RYDNEX remembers every paired phone, but only the one in use connects. In **Settings → Phone link**, tap **Use** next to another phone to switch, **Rename** to change its name, or **Forget** to remove it. A forgotten phone shows **Forgotten** in RYDNEX LINK until you pair it again.

### Installing when Play Protect blocks it

In some countries, Indonesia included, Google Play Protect blocks apps installed from a browser, chat app or file manager when they read notifications, which RYDNEX LINK needs to forward them. Android may also block apps from developers that aren't registered with Google. The app is safe; use one of these:

- **Turn Play Protect off while installing:** open the Play Store, tap your profile picture → **Play Protect** → ⚙️ and turn off **Scan apps with Play Protect**. Install the APK, then turn the setting back on.
- **Install from a computer with ADB:** turn on **Developer options → USB debugging** (or **Wireless debugging**) on the phone, then run `adb install -r RYDNEX-LINK-…apk`. ADB installs aren't blocked.
- If Android says the developer isn't verified, it offers an advanced option to allow apps from unverified developers. Allow it, then install again.

## 8. Using the intercom button for voice (advanced)

Most intercoms have a voice assistant or "redial" action. RYDNEX can turn **redial** into "start listening", so you can give voice commands without touching the screen.

1. In **Settings → Voice**, turn on **Intercom redial starts voice** at the end of the Voice input list. Allow **Call logs**, then choose RYDNEX as the call redirecting app when Android asks.
2. Pair the intercom with the head unit phone.
3. Go back to the map once. RYDNEX adds a "RYDNEX voice" entry as your last dialled number.
4. On the road, use your intercom's **redial** action. For many intercoms that's a double tap on the phone button; check your intercom's manual. Instead of calling, RYDNEX starts listening.

To get the normal redial back, turn **Intercom redial starts voice** off. Your intercom then calls your real last number again.

## 9. Dock and app drawer

- **Open the drawer:** tap the grid button at the bottom left. The header has **Back**, **Trips**, **Find phone** and **Settings**.
- **Add an app to the dock:** in the drawer, long-press the app → **Add to dock**. The dock holds up to 6 apps.
- **Change the dock:** long-press a dock icon to **Replace**, **Move left**, **Move right**, **Remove**, **Add shortcut** or **Reset to default**.

## 10. Trips

### Ride history

RYDNEX records your rides automatically:
- A trip starts above 10 km/h and ends after 5 minutes stopped.
- Trips shorter than 300 m are skipped.

Open Trips by tapping the speed card, or from the menu. Each trip shows its time, distance, duration, average speed and top speed. At the top you'll find totals for today, the last 7 days, this month and all time. Long-press a trip to delete it.

### Rides on your phone

In RYDNEX LINK, tap **Rides on RYDNEX ›** under Trips. You get totals for this week, this month and all time, then your latest rides. Tap a ride to download it over Bluetooth, then see its route on a map, six numbers (distance, moving time, average and top speed, climb, max lean) and a speed or altitude chart. **Save GPX** writes it to Downloads/RYDNEX and **Share** sends it to any app. Downloaded rides are tagged **On phone** and open offline.

Rides recorded before 2.7 only kept a rough route, and say so. New rides keep the full track.

### Find my bike

When you switch off the ignition, RYDNEX sends the parking spot to your phone. RYDNEX LINK shows it on a **Bike** card with **Walk to bike**, which opens walking directions in your maps app. Tap **Note** to add a text note and a photo (for example the level or pillar); they stay on the phone and are removed when you park again. If GPS was lost before the bike stopped, the card says the pin is only where the signal ended, probably indoors. Turn it off with **Remember where I parked** under Features.

### Trip planner

Plan a ride with several stops, save it, and start it whenever you like. Open the menu → **Trip planner** (or switch to **Trips** in the floating **`Saved | Trips`** left panel over the full map). You can also tap **`+ Plan`** on any place preview on the map to plan a route to that spot.

- **New trip:** tap **+ New trip**, pick the destination, then add stops by search, by tapping the map or from your saved places. Drag **≡** to reorder stops. Tap **Save trip**.
- **Ride a trip:** tap the red button on a trip. Tap the trip itself to see its route first, then **Ride**.
- **Edit or delete:** tap a trip, then the pencil or the bin button.

### Maintenance & fuel log

Open **Menu → Maintenance** to track your bike's upkeep:
- **Oil change:** log oil changes with distance or day-based reminders; an engine indicator appears in the status bar when service is due.
- **Fuel economy:** tap **Log Refuel** to record fuel stops and track consumption in `km/L` or `L/100 km`.
- **Service notes:** log parts, repairs and general service entries in the history list.

### Importing a GPX file

RYDNEX opens GPX routes and tracks from planners such as Kurviger, Calimoto and Google My Maps, up to 5 MB.

1. Copy the `.gpx` file to the head unit phone, for example to **Downloads**.
2. In **Trip planner**, tap **Import GPX** and pick the file.
3. Check the trip: its name, length, stops and the line on the map. Tap the pencil to rename it.
4. Tap **Save trip**, or **Ride now** to start right away.

Good to know:
- A track without stops gets silent **via points** about every 15 km, so the route follows the track's roads. They show as small blue dots on the map and are never announced.
- If the trip starts far from you, **Join route** takes you to its nearest point instead of the start.
- Only the first route or track in a file is used.

### Stop types

Each stop shows what it's for: **Fuel**, **Food**, **Coffee**, **Stay**, **Sight**, **Parking**, **Repair** or **Toilet**. RYDNEX sets the type by itself:
- from the GPX file, when the planner marked the stop (for example "Gas Station" or "Scenic Area");
- otherwise from the map: a stop on or next to a fuel station becomes Fuel, a restaurant Food, and so on;
- a stop picked from search gets the type of the place you picked.

The type icon shows in the stop lists and the trip list, and as the stop's pin on the map. Stops without a type keep their number. While navigating, the turn card shows the next stop, for example **Next stop: SPBU Setiabudi · 2.1 km**.

### Sending a trip from your phone

In RYDNEX LINK, tap **Send GPX to RYDNEX**, pick the file, check the map preview and tap **Send to …** with your bike's name. With several head units, pick which bike gets it first. If the bike is off, the trip waits and goes out when RYDNEX connects.

On the head unit the trip is saved as a new trip with a **New** badge, and a banner asks to **Open** it now or **Later**.

## 11. Settings

Open it from the drawer → **Settings**.

<img src="screenshots/settings.jpg" width="600" alt="Settings"/>

The pages are listed on the left:
- **Setup:** what's still needed, and the optional features you can switch on or off.
- **Phone link:** the phone in use with **Find phone**, **Rename** and **Forget**, all paired phones and **+ Pair a phone**. See section 7.
- **Voice:** guidance voices (download, use, **Test**, speed and street names) and voice input: the switch for voice commands, the Whisper models and the intercom button.
- **Ride:** dedicated to root-based features — ignition automation (**Follow the ignition**) and **Hide system pop-ups** — and automatically hidden on non-root builds, since **Trips** and **Maintenance** live directly in the **Menu**. **Hide system pop-ups** stops Android's notification pop-ups over the map; RYDNEX shows them in its own banner instead. Sounds and the notification shade are unchanged.
- **Display:** **Theme**: **Auto** follows the light sensor; you can also force **Light** or **Dark**. Until the light sensor has seen daylight once, for example when it's broken or covered, Auto follows sunrise and sunset at your location instead, and the screen is kept at full brightness during the day. **Falling petals** adds drifting petals over your own splash. **Splash**: tap the Light or Dark picture to pick your own photo, such as your bike; **Preview** checks it and **Use default** goes back.
- **Maps:** the World map, which is always needed, and Indonesia grouped by island. Tap **Download** next to an island, the red update button when an update is ready, or the bin to delete it. Tap an island to pick single parts. **Light map** turns 3D buildings off, and **Auto update** updates maps over Wi-Fi when you're not riding.
- **Storage:** segmented disk-usage overview for **Maps**, **Voices**, **Trips & logs**, **Temp cache** and **Backup**, with **Clear cache**, **Clear log** and **Clear backup** actions.
- **About:** the app version, **Check again** for updates, and device status: battery, temperatures, memory and storage. A tile turns amber when it's hot or low.

A **heat warning** appears when the head unit's battery reaches 43 °C or the CPU 80 °C. Close it with ✕; it also clears itself once the phone cools down. Shade the phone or let it rest if you see it often.

## 12. Ignition automation (root)

If the head unit phone is rooted with Magisk, RYDNEX can follow your ignition, using the bike's USB power as the signal:
- **Ignition on (charger plugged in):** the screen wakes, location turns on and airplane mode turns off.
- **Ignition off (charger unplugged):** the screen turns off right away. After 15 seconds, location turns off and airplane mode turns on to save battery. Bluetooth turns off 10 minutes later, so a connected phone or intercom stays connected for a while.
- **No Bluetooth device:** with the ignition on, Bluetooth turns off after 10 minutes with no phone or intercom connected. It turns back on at the next ignition on.
- **Parked for a while (optional):** turn on **Power off when parked** to power the phone off after the time set under **Off after** (12 to 96 hours, 48 by default). It's off by default, because most phones only show the charging animation when power returns and won't start RYDNEX until you press the power button. Turn it on only if your phone boots by itself on charger, for example after `fastboot oem off-mode-charge 0` on phones that support it.

To use it, turn on **Settings → Ride → Follow the ignition** and grant RYDNEX superuser access in Magisk. To hide Magisk's "granted superuser" toast, open Magisk → Superuser → RYDNEX and turn off notifications.

## 13. Updating

Go to **Settings → About → Check again**. RYDNEX downloads the latest release from GitHub, checks it and installs it:
- With root, the update installs silently and RYDNEX restarts.
- Without root, Android asks you to confirm.

On Wi-Fi, RYDNEX also checks every few hours and shows a banner when a new version is out. Your maps, voices, saved places and splash pictures are kept.

RYDNEX is free. Only download it from this repository's [Releases](https://github.com/edgarjuvianno/moto-nav/releases). If you paid for it, you were overcharged.

## 14. Troubleshooting

| Problem | Try this |
| --- | --- |
| No voice directions | Download a voice in **Settings → Voice** and tap **Use**. Check the media volume and that the intercom is connected. |
| "Download a voice input model in Settings" | Download Whisper Base English in **Settings → Voice**. |
| Voice commands misheard | Speak English, in short phrases, after the listening screen appears. Use saved places for local names. |
| GPS stuck on "searching" | Make sure location is on and the phone can see the sky. The first fix after a long time off can take a minute. |
| Notifications say "Pair your phone in Settings → Phone link", or no weather card | Check **Settings → Setup → Phone link**, then follow [section 7](#7-connecting-your-main-phone-rydnex-link). On the main phone, open RYDNEX LINK and finish its Setup list. |
| Music panel shows nothing | In **Settings → Setup**, switch on **Music controls** and allow RYDNEX. |
| Apps button does nothing | It's locked while riding. Stop first. |
| Ignition automation missing from Settings | The phone isn't rooted, or Magisk denied RYDNEX. |
| Update check says "No published release found" | There's no release on GitHub right now. Try again later. |

Found a bug or have an idea? [Open an issue](https://github.com/edgarjuvianno/moto-nav/issues).
