## v0.3.0 (2026-12-31)

### Feat

- **location**: ask for all-the-time location so rides get a route with the app closed

### Fix

- **trip**: take ride distance and speed from the bike, and recompute past rides
- **app**: regain background location for the ride service whenever the app opens

## v0.2.0 (2026-12-30)

### Feat

- **trip**: end trips after 5 min engine-off or End ride, and drop trips under 200 m

### Fix

- **home**: show distance since the last fill as trip A

## v0.1.0 (2026-12-27)

### Feat

- **ui**: simple turn-arrow icons and the RaidOS logo
- **sync**: Google Drive sync of rides, garage and contacts across phones
- **actions**: voice commands and launcher shortcuts for SOS, parking, fuel, last ride, service and ride
- **map**: zoom, recentre and north buttons on the OSM map
- **nav**: OSM navigation with Photon search, Valhalla routes and own guidance
- **nav**: Google Maps in-app navigation with keys entered in Settings
- contacts list, fuel gauge, trip meters, map icons and contrast
- **history**: ride detail with charts and GPX export; history filters; settings restyle
- **setup**: five-step first-run setup with bike name, readings and intercom
- **ride**: home tab, live ride screen with eco and power, bike-off summary
- **ui**: futuristic light and dark theme; garage redesign with separate fuel log
- **garage**: Raider 125 service schedule, spending timeline and document cards
- **garage**: fuel log, service schedule, expenses and document reminders
- **map**: show rides and the parking spot on an OSM map
- **safety**: save parking spots, add riding DND and an SOS countdown
- **cluster**: show Google Maps directions and incoming calls on the bike
- **bike**: connect to the SmartXonnect cluster and drive trips from the link
- **ride**: record GPS rides through a foreground ride service
- **data**: add Room database and ride telemetry storage
- **trip**: add trip lifecycle state machine
- scaffold RaidOS Android project

### Fix

- **sync**: declare ACCESS_NETWORK_STATE for the metered-network check
- **ride**: Home tab after search, crashes on leaving the map and on Bluetooth loss; bike and helmet status; cluster test
- **sos**: send the SOS text reliably and match the app design
- **setup**: resume at the last step and keep unchanged contacts; clearer fuel hint
- **garage**: edit entries, keep service amount, show odometer hint; add parking back button and DND label
- quiet cancelled pairing, add SOS shortcut icon, restyle SOS cancel
- **data**: keep ride data when a raw file is damaged

### Refactor

- **setup**: share the contacts list between setup and Settings
