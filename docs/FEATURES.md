# Features

Everything SleekTV does, screen by screen. All pictures are screenshots from a Valerion StreamMaster Plus 2
(1920 × 1080, scaled to 4K by the projector).

## Home screen

![Home](screens/home.jpg)

- **The picture.** A full-screen photo, no frames or tiles over it. Three calm, dark pictures (a green forest, a
  dark peak over water, a snowy peak at night) take turns every 10 minutes with a slow 2.4-second cross-fade.
  They were darkened and their bright parts softened so nothing glares in a dark room.
- **The clock.** Hours and minutes in large light digits made of frosted glass: the picture shows through them.
  A thin glowing line between hours and minutes; the minutes slightly quieter.
- **The date** under the clock ("Wednesday 25 November").
- **The weather line**: an icon, the temperature and the sky ("2° Partly cloudy"), and a weather warning in amber
  when one is in force ("⚠ Ice"). It hides if the reading is more than 3 hours old.
- **Your apps** as a list of names, up to 9, in the order you choose. The chosen name grows a little, turns white
  and steps right; a short bright piece lights up on the thin rail beside the list.
- **All apps ›** at the end of the list.
- **Inputs** and **Settings** at the bottom left; the chosen one is underlined.
- The clock, date and weather follow Android's own clock events, so they are right straight after standby, a time
  zone change or midnight.

### The remote on Home
| Key | What it does |
|---|---|
| ▲ ▼ | Move through the list; from the list down to Inputs and Settings; up again to All apps |
| ◀ ▶ | Between Inputs and Settings |
| ▲ on the first app | Chooses the weather line |
| OK | Opens the chosen app, screen or input |
| Hold OK on an app | The app's menu (below) |
| Back | Back to the first app; never closes Home |
| A game controller's A / B | Work as OK / Back |

## Weather line and forecast

![Weather line](screens/weather-line.jpg)
![Forecast](screens/forecast.jpg)

Press ▲ on the first app to choose the weather line, then OK:
- **Now**: temperature, sky, today's high and low, feels like; the weather warning as a sentence
  ("Yellow warning for glazed ice until Thu 14:00").
- **A sentence about the next hours** ("Rain likely until about 19:00. Wind gusts up to 13 m/s.").
- **The next 12 hours**: time, icon (sun or moon by the real sunrise and sunset), temperature, rain chance.
- **10 days**: day, icon, rain chance, low and high, and a bar showing the day's range within the whole week;
  a dot marks where the temperature is right now.
- **Ten tiles**: wind (speed, gusts, direction arrow), feels like (and why), humidity and dew point,
  precipitation (today's amount and when rain is next likely), UV index, sunrise or sunset and daylight,
  visibility, pressure (and whether it is rising or falling), air quality (European AQI with a colour scale),
  and the moon phase.
- **Data**: [Open-Meteo](https://open-meteo.com) (no account or key), its air-quality service, and official
  warnings from [MeteoAlarm](https://meteoalarm.org). Updated every 30 minutes while Home is on screen, 5 minutes
  after a failure; a warning appears at its own start time and disappears at its end, even between updates.
- Tested with made-up weather (storm, deep frost at night, heat wave, snow, fog, missing data) so that every
  word and number on the screen agrees with the others.

## Now playing

![Now playing](screens/now-playing.jpg)

When any app plays music or video with a media session (Spotify, YouTube Music...), the bottom right shows the
cover, the title, the artist, a progress line that moves every second, and the app's name with a green dot
while it plays. It reads only the media session, never your notifications.

## Hold OK on an app

![Hold OK menu](screens/hold-menu.jpg)

A small menu appears beside the app's name, on a rail of its own; the rest of the list steps back:
- **Move**: arrows appear beside the name; ▲ ▼ move it, OK puts it down.
- **Remove from Home**: it stays in All apps.
- **App info**: Android's page for the app.

## All apps

![All apps](screens/all-apps.jpg)

Every app on the projector, A to Z (never "recent first"). A tick marks the ones on Home. **Hold OK** puts an app
on Home or takes it off (Home holds 9). The list updates by itself when you install or remove an app. The
projector's own tools are hidden.

## Inputs

![Inputs](screens/inputs.jpg)

The HDMI ports in order, with the names you gave them on the projector ("PS5" on HDMI 1). A PlayStation gets its
own mark. **A green dot** means the device on that port is on, **red** that it is there but off (known through
HDMI-CEC); no dot means nothing is known on that port. The dots change live while the screen is open. OK
switches to the input.

## Settings

![Settings](screens/settings.jpg)

- **Close apps**: stops every app you installed that is still running in the background.
- **Clear cache**: empties the cache of every installed app and tells you how much space was freed.
- **Google TV**: opens Google TV's own home screen; the next Home press brings SleekTV back.
- **All settings**: the projector's full settings (picture, sound, laser, network...).

Close apps and Clear cache are done for you by pressing Android Settings' own "Force stop" / "Clear cache"
buttons for each app, behind a picture of Home with a small progress card (an ordinary app is not allowed to do
this itself on this projector, and the built-in cleaner skips the preinstalled apps). The click sounds are
muted during the run; Back stops it. The projector's own parts are never touched.

## Notices

![Notices](screens/notices.jpg)
![A short confirmation](screens/toast.jpg)

- **"PS5 Powered On"** at the top when your console is switched on (it has to stay on for 2 seconds); **OK**
  switches to it, Back or 12 seconds lets it go.
- **Results** at the top right ("Cache cleared · 152 MB freed", "3 Apps closed").
- **Short confirmations** at the top ("Netflix is off Home.").
- All notices are frosted glass: the picture behind shows through, with a small lit piece on the left edge.

## Lights down and screensaver

![Lights down](screens/lights-down.jpg)

After 45 seconds without the remote the list and Now playing fade out, the picture dims and the weather line goes
grey; the clock stays. The first key only brings everything back (it does not also move or open anything).
The **screensaver** looks exactly the same, with the same pictures, clock, date and weather.

## Motion and sound

- **Power-on**: the picture rises from black, then the clock and date, then the list slides in. The first picture
  of the next start is prepared in advance, so it appears at once.
- **Opening an app**: the name lights, the picture leans in a little and goes dark: nothing flashes.
- **Coming back**: the picture settles back from a little nearer, the list slides in.
- **Moving the focus**: 260 ms, eased; a held arrow repeats at a calm, even pace.
- **Sounds**: soft low "thumps" for moving, choosing, opening and going back, played as media (your volume),
  quieter from 22:00 to 07:00.

## The Home button

Valerion's Google TV always opens Google TV's own home on the Home key. SleekTV takes it over without disabling
anything: an accessibility service sees Google TV's home appear (or Android's "Home was pressed" signal),
covers the screen at once with the current picture, and brings SleekTV forward. It never filters keys, so the
Volume keys keep working normally. It also:
- brings SleekTV forward once after power-on and after its own update;
- leaves Google TV's profile picker alone;
- switches itself back on if the projector's Device Assistant stops the app (it holds a permission for that);
- stays out of the way when you open Google TV from Settings on purpose.

## Looking after itself

- **After a projector update** it checks once that its setup is still in place and puts back what it can (the
  Home button service, the screensaver, the private DNS). If a switched-off app came back, it tells you.
- **Pictures** that cannot be drawn are retried; nothing stays frozen.
- **Memory**: about 70–135 MB; whole screens free what they drew when you leave them.
- **Speed**: menus move at 60 frames a second with 0–5 % late frames (measured on the projector).

## Privacy

- No ads, no accounts, no analytics.
- The only internet requests: the weather, air quality and warnings for the place written in the app.
- Now playing reads media sessions only, never notifications.
- The Home button service keeps no record of keys or of which apps you open.
