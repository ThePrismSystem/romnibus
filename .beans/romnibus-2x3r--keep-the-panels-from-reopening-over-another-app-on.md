---
# romnibus-2x3r
title: Keep the panels from reopening over another app on the second screen
status: todo
type: task
priority: normal
created_at: 2026-12-18T01:25:40Z
updated_at: 2026-12-18T01:25:40Z
parent: romnibus-37lo
---

When the panel screen is covered, as by a browser the user opened on the second screen to copy an API key, it clears panelsOn when it stops. The next time the table starts (wake, the folder picker, Settings, Home and back), it places itself, finds no panels and opens them again over that app.

Clearing panelsOn only when the panel screen closes or is destroyed would stop that, but the panel screen is kept out of recents, so a covered one would have no way back. Decide how covered panels come back (an action in the menu, opening Romnibus from the launcher, or showing the panel screen in recents), then change when panelsOn is cleared.

Found by the review of the app shell plan's Task 10 (PanelActivity.onStop with MainActivity.place); the behaviour dates from Task 8.
