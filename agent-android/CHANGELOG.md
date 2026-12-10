# Changelog

## Unreleased

- DigiParts 0.6.2-digiparts.8 (610), target SDK 35: record Activity state changes and independently observe Helper listener access; retain the 500-event offline queue and existing communication schedules.
- DND Helper 1.0.6 (7), target SDK 34: report listener/DND transitions and confirmed policy enforcement to the same-signed Agent.

- DigiParts 0.6.2-digiparts.6 (608): defer Block and Hide for missing apps and reapply them after installation.
- Add a temporary DND diagnostic with a notification policy access prompt and Logcat results, controlled by a code switch.
## DigiParts Agent 612 (0.6.4-digiparts.1)

- Integrates official MDMesh 0.6.4. Outside kiosk, Android asks for runtime permissions for apps the agent did not
  install; background location and body sensors require explicit Grant rules. DigiParts functionality is retained.
