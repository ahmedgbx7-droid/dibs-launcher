# Dibs Launcher
Small Android launcher (Android 9+) that lets [Dibs](https://github.com/ahmedgbx7-droid/dibs) see and control the phone without VNC.

## Setup
1. Install the APK from the latest Actions run (artifact `dibs-launcher`).
2. Open it: enable the accessibility service, allow screenshots, copy the pairing token.
3. In Dibs, call `launcher` with `{"action":"pair","token":"..."}`.

It listens on 127.0.0.1:8765 only and every request needs the token. Anyone holding the token on the phone can control the screen, so keep it private.

Actions: status, screenshot, read_screen, tap, long_press, swipe, type, back, home, recents, notifications, list_apps, open_app.

## Widgets
A widget is a single HTML file (inline CSS/JS, up to 90 KB, no network). Put `<!-- height:160 -->` on the first line to set its height in dp.
Add it with "+ Add widget" in the app, or from Dibs: `widget_add {name, html}`, `widget_list`, `widget_remove {name}`.
Long-press a widget to remove it. See `examples-clock.html`.
