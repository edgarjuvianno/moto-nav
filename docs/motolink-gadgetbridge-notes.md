# Moto Link: notes distilled from Gadgetbridge

> **License:** Gadgetbridge is AGPL-3.0. These notes describe its *patterns*. Do not copy code verbatim into Moto Nav / Moto Link; re-implement from the description.
>
> Source checkout: `~/Documents/Gadgetbridge` (read 2026-12-01). Path prefix `GB/` = `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/`; `Manifest` = `app/src/main/AndroidManifest.xml`.
> Items marked **[Android]** are platform facts not taken from GB; verify them on the target devices.

Roles in Moto Link (reverse of GB's usual setup): **head unit = GATT server + advertiser**,
**phone = GATT client + CDM companion + NotificationListener**. GB's client queue/reconnect logic
maps to the phone, and its server bits (`BtLEServerAction`, `PebbleGATTServer`) map to the head unit.

---

## 1. CompanionDeviceManager (phone)

**Do**
- Build the request with one `BluetoothLeDeviceFilter` (a `ScanFilter` inside) and `setSingleDevice(true)` (`GB/util/CompanionDeviceUtil.java:90-104`). Call `associate()` **from an Activity**. GB has a FIXME because bonding sometimes runs with the app context, where CDM can't show its UI (`GB/util/BondingUtil.java:384-387`).
- Handle both callback styles. `onDeviceFound(IntentSender)`, which launches the chooser, is deprecated in API 33 but still works. `onAssociationCreated(AssociationInfo)` arrives on API 33+ (`CompanionDeviceUtil.java:118-137`). The activity result carries `EXTRA_DEVICE` as either a `BluetoothDevice` or a `ScanResult` (`BondingUtil.java:272-281`). Map the result codes CANCELED / USER_REJECTED / DISCOVERY_TIMEOUT to user messages (`BondingUtil.java:257-269`).
- After association: `startObservingDevicePresence(mac)` (API 31+, `CompanionDeviceUtil.java:145-182`), then bond only if the device is not yet bonded. If it is already bonded, no bond broadcast arrives, so continue right away (`BondingUtil.java:283-291`).
- If the device is **already associated**, CDM never calls back. Skip `associate()` and go straight to bonding or connecting (`BondingUtil.java:309-316`).
- List associations with `getMyAssociations()` on API 33+ and `getAssociations()` below that. Compare MACs upper-case (`CompanionDeviceUtil.java:46-69`).
- Implement a `CompanionDeviceService` for all three API generations (`GB/service/GBCompanionDeviceService.java`): `onDeviceAppeared(String)` below API 33 (`:51-59`), `onDeviceAppeared(AssociationInfo)` on 33-35 (`:68-81`), and `onDevicePresenceEvent` on 36+, handling BLE_APPEARED / BT_CONNECTED / SELF_MANAGED_APPEARED (`:91-132`). Keep the overridden `onDeviceDisappeared` no-ops, because the super methods are abstract on older APIs (`:61-66,83-89`). The only job of `onDeviceAppeared` is "trigger connect if waiting for reconnect" (`GB/externalevents/BluetoothConnectReceiver.java:79-111`). While the system is bound to this service, the process gets higher priority (class javadoc `:38-46`).
- Manifest: the service needs `exported=true`, `permission=BIND_COMPANION_DEVICE_SERVICE` and the `android.companion.CompanionDeviceService` intent filter (`Manifest:753-762`). Also declare `REQUEST_COMPANION_RUN_IN_BACKGROUND` and `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE` (`Manifest:87-88`) and `uses-feature android.software.companion_device_setup` (`Manifest:160-161`).
- Unpair: `stopObservingDevicePresence`, then on API 36+ `CDM.removeBond(associationId)` followed by `disassociate(id)`. Older APIs fall back to reflective `removeBond` and then `disassociate` (`BondingUtil.java:430-559`).
- A CDM association also unlocks `NotificationListenerService.getNotificationChannels()`. Without it you get a SecurityException (`GB/externalevents/NotificationListener.java:1312-1324`).
- **[Android]** An association exempts the app from the Android 12+ restriction on starting a foreground service from the background, and `REQUEST_COMPANION_RUN_IN_BACKGROUND` adds an exemption from battery optimizations. This is the main reason to use CDM at all.

**Avoid**
- **[Android, critical for Moto Link]** Filtering by MAC address at association time. The head unit is an Android phone, and its advertisements use a **resolvable private address** that rotates about every 15 minutes. GB can filter by MAC because watches use static addresses. For Moto Link, filter the CDM `ScanFilter` by the **service UUID** plus an optional name. After bonding, use the bonded device's identity address, which resolves through the IRK. Check that presence observation and `connectGatt` still work after the RPA rotates.
- Treating the hardware type DUAL as LE. Choose the filter from the transport you will actually use (`BondingUtil.java:323-344`).
- The deprecated MAC-string `startObservingDevicePresence` is superseded by `startObservingDevicePresence(ObservingDevicePresenceRequest)` on API 36. GB still uses the string form, wrapped in try/catch.

## 2. Bonding

**Do**
- `device.createBond()` is asynchronous. Listen for `ACTION_BOND_STATE_CHANGED`, filter on EXTRA_DEVICE's address, and read `EXTRA_BOND_STATE` and `EXTRA_PREVIOUS_BOND_STATE` (`BondingUtil.java:98-165`). On `BOND_NONE` read the hidden extra `android.bluetooth.device.extra.REASON` for logs (`GB/service/devices/pebble/ble/PebblePairingFlowV2.java:206-209`).
- If `createBond()` returns false, check `getBondState()`. It may already be BONDED, in which case just connect, or still BONDING (`BondingUtil.java:218-251`). If the state is BOND_BONDING when you start, don't start again (`:379-382`).
- Bond with a timeout of 60 s, waiting on a latch on a background thread and never on a GATT callback thread. Then continue on the main thread whatever the result (`PebblePairingFlowV2.java:189-255`).
- After BONDED, wait about 1 s (`DELAY_AFTER_BONDING`), then disconnect and reconnect so the link comes up encrypted with the new keys (`BondingUtil.java:69,172-182`). The alternative is "connect-first pairing": keep the existing link and don't bounce it in the middle of pairing (`:133-137`).
- Stuck bond: use the hidden `cancelBondProcess` via reflection as a last resort (`BondingUtil.java:350-356`).
- Treat GATT statuses INSUFFICIENT_AUTHENTICATION (5), INSUFFICIENT_ENCRYPTION (0x0f) and INSUFFICIENT_AUTHORIZATION (8) as a **bonding problem**. Do a full disconnect and close, don't immediately retry `gatt.connect()` (`GB/service/btle/BtLEQueue.java:449-463`). In Moto Link this is the signal that the bond was lost on one side: ask the user to re-pair from Moto Nav.

**Avoid**
- `Thread.sleep(1000)` after removeBond (GB TODO at `BondingUtil.java:463,522,542`). Wait for the broadcast instead.
- **[Android]** Relying on "Just Works" when you need MITM protection. For the head unit, use `PERMISSION_READ_ENCRYPTED` / `PERMISSION_WRITE_ENCRYPTED` on characteristics. The phone's first access then triggers pairing. `_ENCRYPTED_MITM` requires a display or keyboard on both sides (numeric comparison). Both are phones, so MITM is possible and recommended. The 2-minute window in Moto Nav should also gate *who* can pair.

## 3. GATT client robustness (phone)

**Do**
- **One operation in flight per connection.** Android's BluetoothGatt silently fails or returns false when a second request arrives before the previous callback. GB runs one dispatch thread per device that takes transactions from a `LinkedBlockingDeque`. It starts each action, waits on a `CountDownLatch` until the matching callback (same characteristic UUID) fires, and aborts the rest of the transaction on a non-success status (`BtLEQueue.java:106-234, 992-1013`). It has `add` (tail) and `insert` (head) (`:543-581`).
- Clear the queue and release every waiting latch on disconnect (`BtLEQueue.java:425-440`). Without this the dispatch thread hangs forever.
- Deliver GATT callbacks on a dedicated `HandlerThread` with `connectGatt(ctx, false, cb, TRANSPORT_LE, phyMask, handler)` (`BtLEQueue.java:268-278, 381-384`). Some devices misbehave with this overload, so GB keeps a legacy fallback (issue #5414, `:252-253`).
- Wrap the callback so an exception never kills the binder thread (`GB/service/btle/NoThrowBluetoothGattCallback.java:32-56`).
- Ignore callbacks from a stale `BluetoothGatt` instance with an `if (gatt != mGatt) return` check (`BtLEQueue.java:588-594`).
- **autoConnect=false** plus your own timeout plus your own reconnect. GB's comment reads "connectGatt with true doesn't really work ;( too often connection problems" (`BtLEQueue.java:380`). The connect timeout is 5 s, or 45 s in low-power mode, after which GB treats it as status 0x93 (`:353-359`).
- After STATE_CONNECTED, **delay service discovery** by 300 ms, or 1000 ms when bonded on API 35+, and post it on the main thread ("appears to fix Samsung connection problems") (`BtLEQueue.java:671-689`; `GB/service/btle/AbstractBTLEDeviceSupport.java:60-80`). The reason: STATE_CONNECTED arrives before encryption and the Service Changed indication have completed. If `getServices()` is already populated (cached for a bonded device), skip discovery (`BtLEQueue.java:680-683`).
- Release the "connected" latch only on a successful `onServicesDiscovered`. Queued work waits for it (`BtLEQueue.java:116-129, 712-725`).
- **close() vs disconnect():** for teardown GB always calls `disconnect()` then `close()`, and nulls the reference under a lock (`BtLEQueue.java:399-423`). It reuses `gatt.connect()` on the *same* object only for a clean, non-error disconnect when auto-reconnect is on (`:475-489`).
- **133 / GATT_ERROR (0x85), 0x81 internal error, 0x93 timeout and auth errors:** do a full `close()`, then a *delayed* reconnect "to give the Bluetooth stack some time to settle down" (`BtLEQueue.java:447-513`).
- **MTU:** request it once, after discovery. If an MTU above 23 has already been negotiated, re-request the current value instead of a bigger one, which avoids GATT_INVALID_PDU (`GB/service/btle/actions/RequestMtuAction.java:56-76`). Store the MTU only when `onMtuChanged` reports GATT_SUCCESS (`GB/service/btle/AbstractBTLESingleDeviceSupport.java:465-468`). The maximum write payload is `min(512, mtu-3)` (`AbstractBTLEDeviceSupport.java:92-99`). `onMtuChanged` must release the action latch (`BtLEQueue.java:766-769`).
- **Connection priority:** `requestConnectionPriority` is fire-and-forget, with no callback to wait for (`GB/service/btle/actions/RequestConnectionPriorityAction.java:37-45`). For Moto Link, use HIGH briefly for bursts such as icons and BALANCED otherwise.
- On API 33+ use the value-passing APIs (`writeCharacteristic(c, value, type)`, which returns a status int, and `writeDescriptor(d, value)`) and catch SecurityException (`GB/service/btle/actions/WriteAction.java:78-103`; `NotifyAction.java:56-100`). Before 33, clone `characteristic.getValue()` immediately, because the object is shared and mutable (`BtLEQueue.java:1022-1044`).
- Enable notifications in two steps: `setCharacteristicNotification(c, true)`, then write the CCCD (0x2902) with ENABLE_NOTIFICATION or ENABLE_INDICATION depending on the characteristic's properties, and wait for `onDescriptorWrite` (`NotifyAction.java:103-142`).
- Call `adapter.cancelDiscovery()` before connecting (`BtLEQueue.java:361`).

**Avoid**
- GB's client latch has **no timeout** (`BtLEQueue.java:208`) and relies on a disconnect to release it. Moto Link should time out each operation after about 10 s and then do a full disconnect.
- `gatt.refresh()` via reflection. GB never uses it. Bonded devices keep a GATT cache, so changing the head unit's service table needs a Service Changed indication. **[Android]** Android's GATT server provides that automatically. Handle `onServiceChanged` (API 31) on the phone by re-running discovery (`BtLEQueue.java:973-990`).
- Writes without response on the hot path. GB notes that skipping the wait for write-no-response "leads to timing issues" (`WriteAction.java:61`).

**Reconnect backoff (GB's policy).** States are CONNECTED, WAITING_FOR_RECONNECT and NOT_CONNECTED. GB uses three triggers:
1. **Immediate trigger:** `ACTION_ACL_CONNECTED` (registered dynamically, `GB/service/DeviceCommunicationService.java:404-405`) or a CDM presence event. Either one calls `connect()` if the device is in WAITING_FOR_RECONNECT (`BluetoothConnectReceiver.java:47-111`).
2. **Timer:** an `AlarmManager.setAndAllowWhileIdle(RTC_WAKEUP)` broadcast, which works under Doze. The delay starts at the coordinator's value (default 2 s, `GB/devices/AbstractDeviceCoordinator.java:1614-1617`) and doubles up to 64 s. It resets once all devices are initialized (`GB/service/receivers/AutoConnectIntervalReceiver.java:65-127`).
3. **Adapter state:** STATE_ON triggers connect and STATE_OFF triggers disconnect (`GB/externalevents/BluetoothStateChangeReceiver.java:57-79`).

## 4. GATT server side (head unit)

**Do**
- Gate notifications on `onNotificationSent`: send one notification, wait for the callback, then send the next. GB's note: not waiting "can overflow the BLE stack and silently drop packets" (`GB/service/btle/actions/NotifyCharacteristicChangedAction.java:50-57`). Wait at most 30 s. A timeout counts as a dead link and triggers the disconnect handling (`BtLEQueue.java:73, 143-160`).
- On API 33+, use `notifyCharacteristicChanged(device, char, confirm, value)`, which returns a status code. Before 33, call `setValue` and then the boolean variant (`NotifyCharacteristicChangedAction.java:61-81`). `confirm=true` sends an indication, which the client acknowledges at the ATT level. Use it for messages that must not be lost, such as call start/end and dismissals.
- For every write request with `responseNeeded`, call `sendResponse(device, requestId, status, offset, value)`. Send GATT_FAILURE when the handler rejected the write (`BtLEQueue.java:1104-1127, 1146-1169`). For a CCCD write, echo the value back (`GB/service/devices/pebble/ble/PebbleGATTServer.java:139-155`).
- Reject other peers: every server callback first checks that the device matches the expected MAC (`BtLEQueue.java:597-605`; `PebbleGATTServer.java:96-98`).
- Add services **one at a time**, and add the next one only from `onServiceAdded` (`PebbleGATTServer.java:157-165`). Don't advertise until the last `onServiceAdded` succeeds.
- Track the MTU per device from the server's `onMtuChanged` and size notifications at mtu-3 (`PebbleGATTServer.java:167-175`).
- Teardown order: `cancelConnection(device)`, then `clearServices()`, then `close()` (`PebbleGATTServer.java:194-200`; `BtLEQueue.java:411-417`).
- Route server callbacks to a single handler thread and copy `value` arrays before posting them.

**Avoid**
- GB adds several services in a loop without waiting for `onServiceAdded` (`BtLEQueue.java:374-376`). That works in GB only because each device uses one service. Don't copy it.
- Notifying a device that hasn't written its CCCD. Track subscription state per device and characteristic.

## 5. Keeping the phone-side service alive

**Do**
- Run one long-lived service with `foregroundServiceType="connectedDevice"` (`Manifest:740-741`) and declare `FOREGROUND_SERVICE` plus `FOREGROUND_SERVICE_CONNECTED_DEVICE` (`Manifest:83-84`). **[Android 14+]** A connectedDevice FGS requires a granted Bluetooth runtime permission when it starts. GB skips `startForeground` while BLUETOOTH_SCAN is denied (`DeviceCommunicationService.java:898-908`) and calls it again once permissions are granted (`:359-362`). Moto Link should do the same check with BLUETOOTH_CONNECT.
- Return `START_STICKY`. A null intent means the system restarted the service, so reconnect. To avoid crash loops, skip that reconnect if the previous process crashed or if a restart-reconnect ran in the last 10 min (`DeviceCommunicationService.java:160, 476-497, 721-726`).
- Log `ApplicationExitInfo` in `onCreate`. When the system kills the process, nothing gets logged, so this is the only record of why (`DeviceCommunicationService.java:446-472`).
- Start the service with `startService()` inside a try/catch for `IllegalStateException`, which is the background-start restriction (`GB/impl/GBDeviceService.java:110-120`).
- Restart after boot and after an app update: register a receiver for `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` (`Manifest:779-788`; `GB/externalevents/AutoStartReceiver.kt`). **[Android 15]** A BOOT_COMPLETED receiver may still start a *connectedDevice* FGS. It may not start dataSync, mediaPlayback and similar types.
- Ask for the battery-optimization exemption with `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and check it with `isIgnoringBatteryOptimizations` (`GB/util/PermissionsUtils.java:89-92, 120-131`). The CDM association covers most of the same ground.

**Avoid**
- dataSync or specialUse FGS types for the link, because of the Android 15 time limits. GB's NotificationListener overrides `onTimeout` just for logging (`NotificationListener.java:1376-1389`).
- The NotificationListener starting the main service for every notification. GB returns early when the service isn't running, because a listener can't be disabled at runtime without losing its grant (`NotificationListener.java:1145-1158`).

## 6. NotificationListener (phone)

**Do**
- Run the filters in GB's order (`NotificationListener.java:362-650`):
  1. Work profile or other user (`:386-390, 1160-1168`).
  2. Media-session notifications, which carry `EXTRA_MEDIA_SESSION`. Route them to a MediaController and **don't** forward them (`:394-403, 960-988`). Music updates are debounced 100 ms (`:990-1006`).
  3. System packages (android, systemui, dialer) (`:1170-1200`).
  4. The per-app allow list (`:1202-1212`).
  5. Ranking (`:405-432`): `isSuspended()` (Digital Wellbeing), `IMPORTANCE_NONE`, and the DND `matchesInterruptionFilter`.
  6. LocalOnly notifications, with a per-app override (`:1277-1287`).
  7. Low priority, judged by channel importance, which needs CDM (`:1305-1338`).
  8. Ongoing or foreground-service notifications (`:1353`) and WhatsApp `CATEGORY_PROGRESS` (`:1340-1345`).
  9. Group summaries without wearable actions, except a small allow-list. Telegram posts both a summary and a child, so forwarding summaries creates duplicates (`:553-560`).
  10. The app's own package (`:535-540`).
- Dedupe and rate-limit per package in two ways (`:445-485, 636-647`):
  - Repeat prevention: drop a notification when `notification.when` ≤ the last `when` sent for that package. Don't record a `when` of 0 or one more than 30 s in the future; Outlook posts future reminders (issue #4327).
  - Burst prevention: a configurable minimum gap between notifications per package. Moto Link should dedupe on `(key, when, title, text)` instead of just the package, so that different chats from the same app still come through.
- App label: `pm.getApplicationLabel(getApplicationInfo(pkg,0))`, with a fallback that searches launcher activities across all profiles (`GB/util/NotificationUtils.java:198-230`). Needs `QUERY_ALL_PACKAGES` or `<queries>` (`Manifest:117-118`).
- Icon: take `notification.getSmallIcon()` with its resId and resPackage, falling back to `notification.icon` and the source package (`NotificationListener.java:931-958`). Render it via `createPackageContext(pkg,0).getResources()` and fall back to the app launcher icon (`GB/service/devices/qhybrid/adapter/fossil_hr/FossilHRWatchAdapter.java:1366-1374`). Moto Link should send the **app launcher icon**, rasterized small (for example 48 px, 1-bit or PNG), and cached per package on the head unit by `(pkg, versionCode)`. That avoids resending icons.
- IDs: GB assigns its own int id from an AtomicInteger seeded with epoch seconds, so IDs don't collide across restarts (`GB/model/NotificationSpec.kt:57,108`). It keeps bounded maps from id to postTime (128) and id to package (64) (`NotificationListener.java:115-117, 631-632`).
  - Dismiss from the device: look up the postTime by id, scan `getActiveNotifications()` for it, then call `cancelNotification(sbn.getKey())` (`:246-260`).
  - Removal on the phone: in `onNotificationRemoved`, compare the active notifications with the tracked IDs and send a delete for each one that is gone (`:1056-1093`). Moto Link should map `id ↔ sbn.getKey()` directly; matching on postTime is fragile.
- Calls (`:681-791, 1249-1253`). GB treats as VoIP any notification with `CATEGORY_CALL` that is ongoing, plus Telegram's non-ongoing ones.
  - Dialer packages are excluded because cellular calls go through telephony (`:129-136, 683-687`). Firefox recording notifications are excluded because they carry CATEGORY_CALL (issue #5113, `:689-697`).
  - Exactly one action means "call started" if the previous state was INCOMING, and otherwise an outgoing call or duplicate (`:703-716`). Microsoft Teams bursts are dropped within 1 s (`:726-739`).
  - Caller is taken from `EXTRA_PEOPLE`, then `EXTRA_PEOPLE_LIST[0].getName()`, then the title for WhatsApp and Signal, otherwise the text (`:741-773`).
  - Call end: the removed notification has CATEGORY_CALL and the same postTime as the active call (`:1046-1053`).
- **For Moto Link** (GB has none of this): read `Notification.EXTRA_CALL_TYPE` (API 31; CallStyle: 1=incoming, 2=ongoing, 3=screening) and `EXTRA_CALL_PERSON`. Fall back to GB's CATEGORY_CALL heuristics. Drop GB's dialer exclusion, because Moto Link wants cellular calls through the same path.
- Actions sent back to the phone (open, reply) use `PendingIntent.send(ActivityOptions...setPendingIntentBackgroundActivityStartMode(ALLOWED))` on API 34+ (`NotificationListener.java:302-314`).
- Rebinding: GB toggles the listener component disabled and then enabled (`GB/service/NotificationCollectorMonitorService.java:83-110`). **[Android]** Prefer `NotificationListenerService.requestRebind(component)` from `onListenerDisconnected()`.

**Avoid**
- Static mutable lists shared across instances (`notificationStack`, `notificationsActive`, `:156-157`).
- Stripping Unicode carelessly. GB removes control and format chars but keeps whitespace, because Telegram inserts many of them (`:793-797`).

## 7. Other things that bit GB

- Samsung needs service discovery delayed and posted on the main thread (`BtLEQueue.java:671`). Android 15 changed the timing for bonded devices (`AbstractBTLEDeviceSupport.java:60-80`).
- Some stacks report AUTHORIZATION instead of TIMEOUT during connection setup. Treat both as an unhealthy disconnect (`BtLEQueue.java:456-457`).
- `BtLEQueue` uses a different thread for each queue instance and recreates the queue only on dispose. Never reuse a disposed queue (`BtLEQueue.java:326-338, 520-538`).
- GB registers its Bluetooth system-broadcast receivers with `ContextCompat.registerReceiver(..., RECEIVER_EXPORTED)` (`DeviceCommunicationService.java:405-413`). **[Android 14+]** Dynamic receivers must declare an exported flag; system broadcasts are delivered either way, so use `RECEIVER_NOT_EXPORTED` for app-internal actions such as the reconnect alarm.

---

## Reuse from MotoChronos (`android/app/src/main/java/app/organicmaps/moto/MotoChronos.java`)

**Keep**
- Open or close the server on adapter STATE_ON/OFF, with a 1.5 s settle delay (`:163-173`).
- Advertise only while no peer is connected (`:180-197, 372-406`).
- The notify queue gated on `onNotificationSent`, reset on disconnect, with the API 33 branch (`:572-629`).
- Copy incoming values before posting to the handler (`:212-213`).
- Funnel all callbacks through the main handler (`mHandler`).

**Fix, guided by GB**
- **Any device can connect, and `mDevice` is overwritten** (`:180-183`). Allow only the bonded phone and call `cancelConnection` for anything else outside the pairing window.
- Characteristics use plain `PERMISSION_READ`/`WRITE` (`:329-335`). Switch to `_ENCRYPTED` (or `_ENCRYPTED_MITM`).
- No timeout on `onNotificationSent`, so the queue stalls if it never arrives. A failed notify retries every 100 ms forever (`:618-623`). Add the 30 s timeout and a retry cap.
- Subscription state is not tracked. The CCCD read always returns "disabled" (`:254-262`). Keep CCCD state per device and send only to subscribed devices.
- MTU is ignored (`:239-242`), and Chronos packets are split into 20-byte fragments. Use mtu-3 framing.
- Advertising starts after a fixed 500 ms delay instead of on `onServiceAdded` (`:338-340`).
- Read requests ignore `offset` (`:245-252`). Long reads need slicing by offset.

## Suggested minimal design for Moto Link

- **`motolink-protocol` (pure Java, shared):**
  - Message codec: `[type u8][seq u16][len u16][payload]`, fragmented into mtu-3 chunks with first/continue flags.
  - `ProtocolVersion`, and constants for UUIDs and limits.
  - Separate characteristics: `CMD` (phone→head unit, write with response), `EVT` (head unit→phone, indicate for control, notify for bulk) and `ICON` (bulk notify).
- **Head unit (Moto Nav):** `MotoLinkServer` replaces `MotoChronos`.
  - Owns `BluetoothGattServer`, the advertiser (service UUID in the scan response), the allow-listed bonded MAC, the pairing-window state, per-device MTU and CCCD state, and a `ServerQueue`. The queue sends one notify or indicate at a time with a 30 s timeout that leads to `cancelConnection`.
  - Services are added sequentially, and advertising starts only after the last `onServiceAdded`.
- **Phone (Moto Link app):**
  - `PairingActivity`: CDM `associate()` with a service-UUID filter, then `createBond`, waiting on the broadcast with a 60 s timeout. Then `startObservingDevicePresence`.
  - `LinkService` (FGS `connectedDevice`, START_STICKY) owns `GattClient`.
  - `GattClient`: a single HandlerThread for callbacks, `connectGatt(autoConnect=false, TRANSPORT_LE, handler)`. The connect timeout is 10 s. Discovery is delayed 300 ms (1 s when bonded). Then `requestMtu(517)`, then subscribe to the CCCDs. Its `OpQueue` runs one operation at a time with a per-op timeout of about 10 s; a timeout leads to close().
  - `MotoLinkCompanionService` (CDM): `onDeviceAppeared` or `onDevicePresenceEvent` starts `LinkService` and triggers a connect.
  - `MotoLinkNotificationListener`: GB's filter order, `EXTRA_CALL_TYPE` call detection, an `id ↔ key` map, dedupe on `(key, when, text-hash)`, and icons cached by package.
  - Small receivers: Boot / MY_PACKAGE_REPLACED, adapter state, ACL_CONNECTED.
- **Reconnect policy (phone):**
  - On any disconnect, `close()` and go to WAITING. Clean, non-error disconnects may first try `gatt.connect()` once.
  - Triggers are a CDM presence event, ACL_CONNECTED, adapter ON, or an `AlarmManager.setAndAllowWhileIdle` backoff of 2→4→…→64 s, capped. Reset it on a successful connect.
  - After 133/auth errors, wait at least 2 s. Two auth errors in a row put the link into "re-pair needed".
- **Permissions (phone):**
  - Runtime: BLUETOOTH_CONNECT and BLUETOOTH_SCAN (`neverForLocation`), POST_NOTIFICATIONS, and notification-listener access.
  - Manifest: FOREGROUND_SERVICE_CONNECTED_DEVICE, REQUEST_COMPANION_RUN_IN_BACKGROUND, REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE, RECEIVE_BOOT_COMPLETED, SCHEDULE_EXACT_ALARM (optional).
  - `<queries>` or QUERY_ALL_PACKAGES, for app labels.
