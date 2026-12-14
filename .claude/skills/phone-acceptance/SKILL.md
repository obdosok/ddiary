---
name: phone-acceptance
description: Install a ddiary build on the owner's phone over adb wireless debugging, run an epic's phone acceptance, and collect app logs, crash output, screenshots or a database copy for analysis. Use for epic sign-off, for "install it on my phone", and when debugging a problem the owner sees on the device.
metadata:
   version: 1.0.0
---

# Phone Acceptance (ddiary)

The lead installs builds on the owner's phone and collects diagnostics from it. The phone holds the owner's real diary: health data on it and everything copied from it is private ([AGENTS.md](../../../AGENTS.md#hard-domain--safety-rules-t1d)).

## 1. Hard rules

- **Never lose the owner's data.** Never run `adb uninstall`, `pm clear`, `adb install` without `-r`, or a downgrade without asking the owner first in chat; say that it wipes the diary. If an install fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (signature changed), stop and ask; do not uninstall to get past it.
- **Connection lost: ask, do not fix.** The wireless debugging port changes whenever the phone toggles wireless debugging, changes network or sleeps. When `adb devices` shows no device or `offline`, or `adb connect` fails, ask the owner for the current `IP:port` from *Developer options -> Wireless debugging* and wait. Do not loop `adb connect`, restart the adb server, scan ports or guess.
- **Pairing is the owner's.** `adb pair` needs the one-time pairing code shown on the phone; the owner runs it in their own terminal. The lead only runs `adb connect`.
- **Health data stays local.** Database copies, log files and screenshots go to a local folder outside the repository (the lead's local notes say where), are never committed, uploaded or attached to a PR or issue. Read only what the question needs: schema, counts and aggregates first; ask the owner before reading individual readings.
- **One device.** If `adb devices` lists more than one device, pass `-s <serial>` on every command.

## 2. Connect

```bash
adb connect <IP>:<port>      # IP:port from the owner
adb devices                  # expect "<IP>:<port>  device"
```

`adb` is in the Android SDK `platform-tools`. A pairing (`adb pair <IP>:<pairing-port>` with the code) is needed once per phone, or again after the owner revokes it; the connect port is different from the pairing port.

## 3. Build and install

```bash
./gradlew :app-store:assembleDebug        # JAVA_HOME = the Android Studio JBR
adb install -r app-store/build/outputs/apk/debug/app-store-debug.apk
adb shell monkey -p com.ddiary.store 1    # launch
adb shell dumpsys package com.ddiary.store | grep -E "versionName|lastUpdateTime"
```

If the install fails with `INSTALL_FAILED_USER_RESTRICTED` (Xiaomi, Redmi, POCO and some other vendors), the phone blocks adb installs until the owner enables *Developer options -> Install via USB*. Ask the owner to enable it, or copy the APK to the phone and let the owner install it by hand:

```bash
MSYS_NO_PATHCONV=1 adb push app-store/build/outputs/apk/debug/app-store-debug.apk /sdcard/Download/ddiary-<commit>-debug.apk
```

Gradle needs the SDK: set `ANDROID_HOME` to the Android SDK when the checkout has no `local.properties`.

Install the **debug** APK for acceptance and diagnostics: `run-as` (logs, database) works only on a debuggable build. Install from the commit being accepted (usually `main` after the epic's last merge) and name that commit in the result.

## 4. Run the acceptance

1. Read the epic's **Acceptance scenario** in [docs/epics.md](../../../docs/epics.md) and walk the owner through it step by step; the owner does the taps and says what they see.
2. Take a screenshot only when it adds evidence, and keep it local (Section 1). Bring the app to the front first (`adb shell monkey -p com.ddiary.store 1`): otherwise the shot captures the home screen with other apps' health widgets; delete such a shot at once.

   ```bash
   adb exec-out screencap -p > <local-folder>/<epic>-<step>.png
   ```
3. Check that what the owner reports matches the screen and the database copy (Section 6), including the unit: the EP01 screen takes mg/dL.
4. Check the app log and crash buffer after the run (Section 5).
5. Record the result: the epic's line in `docs/epics.md` and a one-line journal entry (pass or fail, build commit, date). A failure becomes a task file; the epic stays open.

## 5. Logs

- **App log files** (ADR 0008, redacted, rotating): `no_backup/logs/ddiary-YYYYMMDD-NNNN.log` inside the app sandbox.

  ```bash
  adb shell run-as com.ddiary.store ls -l no_backup/logs
  adb exec-out run-as com.ddiary.store cat no_backup/logs/<file> > <local-folder>/<file>
  ```

  Search by `trace_id` to rebuild one error's chain ([ADR 0008](../../../docs/adr/0008-error-logging-foundation.md)).
- **Crashes and system messages:** raw logging is banned in app code, so `logcat` holds mostly the system's view of the app.

  ```bash
  adb logcat -b crash -d                                         # crash buffer
  adb logcat -d --pid=$(adb shell pidof -s com.ddiary.store)     # app process (while running)
  adb logcat -c                                                  # clear before reproducing a bug
  ```

## 6. Database copy

The database uses SQLite's default rollback journal (`journal_mode=delete`, file `ddiary.db-journal`). Copy while the owner is not saving anything, and copy the journal file with it when it exists; if the journal mode ever changes to WAL, copy `ddiary.db-wal` and `ddiary.db-shm` as well.

```bash
for f in ddiary.db ddiary.db-journal; do
  adb exec-out run-as com.ddiary.store cat databases/$f > <local-folder>/$f
done
sqlite3 "file:<local-folder>/ddiary.db?mode=ro" "pragma integrity_check; select count(*) from glucose_reading;"
```

Open the copy read-only, start with `pragma integrity_check`, the table list and counts. Never write to the phone's database.

## 7. Windows pitfalls

- Run binary redirections (`exec-out ... > file`) in Git Bash, not Windows PowerShell 5.1: its `>` re-encodes output and corrupts PNG and SQLite files.
- Git Bash rewrites arguments that start with `/` into Windows paths. Use sandbox-relative paths with `run-as` (as above), or prefix the command with `MSYS_NO_PATHCONV=1` for absolute device paths such as `/sdcard/...`.
