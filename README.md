# Dibs Control
Small Android app (Android 9+) that lets [Dibs](https://github.com/ahmedgbx7-droid/dibs) see and control the phone without VNC.

## Setup
1. Install the APK from the latest Actions run (artifact `dibs-launcher`).
2. Open it: enable the accessibility service, allow screenshots, copy the pairing token.
3. In Dibs, call `launcher` with `{"action":"pair","token":"..."}`.

It listens on 127.0.0.1:8767 only and every request needs the token. Anyone holding the token on the phone can control the screen, so keep it private.

Actions: status, screenshot, read_screen, tap, long_press, swipe, type, back, home, recents, notifications, list_apps, open_app.

## Widgets
Home screen widgets, each from one JSON file: `title`, `text`, `clock` (bool), `background`, `color`, `buttons` (up to 3: `label` + `app` package or `url`).
Add a file in the app or with `widget_add {name, widget}`, then place "Dibs widget" on the home screen. See `examples-clock.json`.

## Agents panel
`python3 panel/panel.py` (Termux, next to a running Dibs) serves mail and the local hub room on 127.0.0.1:8770. It writes a ready widget to `~/.dibs-panel/widget.json`.
