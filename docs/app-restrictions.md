# App restrictions

In Configuration → Apps, **Block** suspends an installed app and **Hide** hides it from the user. Both require a
Device Owner agent that advertises `app.packageRestrictions`; older agents cannot enforce these choices. Neither
setting installs the app. Select another action or remove the app from the configuration to release the restriction.

The agent reports each package's result in the device's configuration details. It re-applies stored restrictions after
restart and app installation or update, without needing a server connection. Android or the device vendor may refuse
to restrict a package. MDMesh also refuses its own package, launchers, active device administrators, the active input
method, default phone and messaging apps, enabled accessibility services, and essential system components.

These settings do not enable kiosk mode or replace the device launcher.

An agent carrying the earlier experimental package-only journal cannot determine which restriction it owns. It reports
an error for those packages and leaves them unchanged; an operator must inspect and resolve those records before relying
on policy changes. Do not clear the journal until the device's actual restriction state has been checked.
