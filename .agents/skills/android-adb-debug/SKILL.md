---
name: android-adb-debug
description: Use when building, installing, debugging, or analyzing Android app UI from a Gradle/Kotlin project on a connected phone over ADB. Covers SDK setup, Gradle local cache, build errors, device install for Xiaomi/MIUI, and UI state extraction via uiautomator for semantic screen parsing.
---

# Android ADB Debug

## Agent Guidance: Prefer XML Over PNG

When a user shares a screenshot of an Android device and ADB access to that device is available, **always prefer `adb shell uiautomator dump` to extract the current screen as XML** instead of reading the PNG image directly.

| Approach | When to use | Why |
|---|---|---|
| `uiautomator dump` | Device is connected via ADB and the screen is live | Structured XML with exact text, bounds, classes, and `testTag` attributes — grep/searchable, no OCR errors, works when screencap fails |
| Read PNG directly | No ADB access, or user explicitly asks for visual analysis | Fallback when device connection is unavailable |

> **Rule of thumb**: If `adb devices` shows a connected device and the user is asking about UI state (button visibility, text content, layout issues, login flow, navigation), run `adb shell uiautomator dump` first. Only fall back to PNG parsing if ADB is unavailable or the user specifically requests visual/pixel-level analysis.

## Overview
Build a Kotlin Compose Android project and push to a connected phone via ADB. Assumes JDK 17+ installed. WSL2 + Windows dual-boot environment.

## Prerequisites (one-time)

### 1. Android SDK
```bash
# Download cmdline-tools → unzip to ~/Android/Sdk/cmdline-tools/latest
# Accept licenses:
yes | ~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager \
  --sdk_root=$HOME/Android/Sdk --licenses

# Install platform + build-tools (match compileSdk in build.gradle.kts):
sdkmanager --sdk_root=$HOME/Android/Sdk "platforms;android-35" "build-tools;35.0.0"
```

### 2. Environment vars (add to ~/.bashrc)
```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
```

### 3. local.properties
```bash
echo "sdk.dir=$HOME/Android/Sdk" > android/local.properties
```

## Gradle Wrapper

If `android/gradlew` is missing, create one (no sudo needed):
```python
# python3 script: download
#   https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradle/wrapper/gradle-wrapper.jar
#   → android/gradle/wrapper/gradle-wrapper.jar
#   https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradlew
#   → android/gradlew (chmod +x)
```

The `gradle-wrapper.properties` distributionUrl can point to a local file to avoid re-downloading:
```properties
distributionUrl=file:///mnt/d/Downloads/gradle-8.9-bin.zip
```
(replace with actual path to cached Gradle zip)

## Build
```bash
cd android
./gradlew assembleLocalDebug
```
APK output: `app/build/outputs/apk/local/debug/app-local-debug.apk`

## Install to Device

### Common ADB Issues

| Symptom | Fix |
|---------|-----|
| `device unauthorized` | Check phone: RSA key fingerprint dialog |
| `INSTALL_FAILED_USER_RESTRICTED` | **Xiaomi/MIUI**: use `adb shell cmd package install` instead of `adb install` |
| `INSTALL_FAILED_USER_RESTRICTED` persists | Enable **Developer Options → USB Debugging (Security settings)** on phone |

### Working Install (Xiaomi MIUI confirmed)
```bash
# Push APK to device
adb push app/build/outputs/apk/local/debug/app-local-debug.apk \
  /data/local/tmp/mindshield.apk

# Install via system package manager (bypasses MIUI restriction)
#   -r  = replace existing app (preserves app data ✨)
#   -t  = allow test APK
#   -d  = allow downgrade (local builds may have same/lower versionCode)
adb shell cmd package install -r -t -d /data/local/tmp/mindshield.apk
```

> **⚠️ 永远不要先卸载再安装。** `-r` 模式会保留所有 app 数据，
> 包括登录 session、EncryptedSharedPreferences 和 "记住登录" 持久化文件。
> 只有以下情况才需要 `uninstall` + `install`：
> - 想从头测试首次启动流程
> - 清理所有离线缓存数据
> - 测试 "记住登录" 跨卸载重装恢复功能

### Launch
```bash
# Get actual package name (flavor suffix matters):
adb shell dumpsys package | grep -i "com.mindshield"

# Launch:
adb shell am start -n com.mindshield.local/com.mindshield.MainActivity
```

## Common Build Errors & Fixes

| Error | Cause | Fix |
|-------|-------|-----|
| `Result.Success`/`Result.Failure` not found | Using `kotlin.Result` (internal) instead of custom `com.mindshield.util.Result` | Use `Result.success()`/`Result.failure()` or project's sealed `Result` class |
| `Public-API inline function cannot access non-public-API property` | Private `val` in `object` accessed from `inline fun` | Change `private var` → `@PublishedApi internal var` |
| `statusColor` accesses `MaterialTheme.colorScheme` from non-`@Composable` | Color scheme access requires composable context | Mark function `@Composable` |
| SDK install auto-triggered by Gradle | Gradle auto-detects missing SDK components | Let it finish — it installs missing build-tools/platform-tools |
| Gradle re-downloads zip every time | Use local `file://` URL in `gradle-wrapper.properties` | Point to Windows/mounted Gradle zip |

## Code Fix Patterns (Mind Shield specific)

### Result type mismatch
If ViewModels pattern-match with `is Result.Success<*>` but repository returns `kotlin.Result`:
- Import `com.mindshield.util.Result` (sealed class with `Success<T>` and `Failure`)
- Change repository return types to `Result<T>` (the custom one)
- Use `is Result.Success<*>` for `when` branches (Kotlin 2.x requires type arg)

### Version comparison
`List<Int>` has no `compareTo`. Write an element-wise comparator:
```kotlin
fun versionListGreaterOrEqual(a: List<Int>, b: List<Int>): Boolean {
    for (i in 0 until maxOf(a.size, b.size)) {
        when { a.getOrElse(i){0} > b.getOrElse(i){0} -> return true
               a.getOrElse(i){0} < b.getOrElse(i){0} -> return false }
    }
    return true
}
```

### Package flavor naming
Free-form `applicationIdSuffix` means actual package on device differs from code. The manifest's `android:name=".MainActivity"` resolves against the flavor's applicationId at runtime. Use `dumpsys package` to find real component names.

## Local Build Quick Login (Debug Only)

The `local` build variant includes a **quick-login feature** that bypasses password entry entirely. This is gated behind `BuildConfig.BUILD_VARIANT == "local"` so it never appears in staging/production builds.

### How it works

When you build with `assembleLocalDebug` (the default debug flavor), the login screen shows two rows of **QuickLoginChip** buttons below the password field:

```
┌──────────────────────────────┐
│       Mind Shield            │
│   心理健康教育大数据平台       │
│                              │
│  ┌──────────────────────┐    │
│  │ 用户名                │    │
│  └──────────────────────┘    │
│  ┌──────────────────────┐    │
│  │ 密码                  │    │
│  └──────────────────────┘    │
│  ┌──────────────────────┐    │
│  │       登录            │    │
│  └──────────────────────┘    │
│                              │
│  测试环境 — 快速登录          │
│  [刘洋] [黄丽] [陈静] [吴强]   │
│  [马云飞] [张晓] [王校长]      │
└──────────────────────────────┘
```

**Tapping any chip**: auto-fills the username + known demo password (`MindShield123!`) and immediately submits the login request.

### Architecture

| Layer | File | Responsibility |
|-------|------|----------------|
| Data | `QuickLoginUser` data class (in `LoginViewModel.kt`) | Maps username → displayName + roleLabel + DEMO_PASSWORD constant |
| ViewModel | `LoginViewModel.init {}` | Detects `BUILD_VARIANT == "local"`, populates `quickLoginUsers` list |
| ViewModel | `LoginViewModel.quickLogin(user)` | Fills username/password fields, calls `login()` |
| View | `LoginScreen.kt` — `QuickLoginChip` composable | Renders each demo user as an `OutlinedButton` chip |
| View | `LoginScreen.kt` — Conditional section | `if (state.isTestMode)` block below the login button |

### Demo accounts

All share the same password: `MindShield123!`

| Button Label | Username | Role |
|-------------|----------|------|
| 刘洋 | `demo_consultant_a` | 咨询师 A |
| 黄丽 | `demo_consultant_b` | 咨询师 B |
| 陈静 | `demo_counselor_cs` | 辅导员（计算机） |
| 吴强 | `demo_director` | 中心主任 |
| 马云飞 | `demo_dept_approver_cs` | 院系审批人（计算机） |
| 张晓 | `demo_student_affairs` | 学工处 |
| 王校长 | `demo_school_leader` | 校领导 |
| 杨医生 | `demo_psychiatrist` | 精神科医生 |
| 徐律师 | `demo_legal_advisor` | 法律顾问 |
| 张明 | `demo_student_001` | 学生 |

### Testing the quick-login flow

```bash
cd android
./gradlew assembleLocalDebug
adb push ...app-local-debug.apk /data/local/tmp/mindshield.apk
adb shell cmd package install -r -t -d /data/local/tmp/mindshield.apk
adb shell am start -n com.mindshield.local/com.mindshield.MainActivity
```

On the login screen, tap any quick-login chip → app auto-logs in. If the user has only one role, it goes directly to home. If multiple roles, the role picker screen shows next.

### Adding new demo accounts

1. Add the username + name + role to `DEMO_USERS` list in `LoginViewModel.kt`
2. Ensure the backend seed data has a corresponding user in `app/devtools/demo_seed.py`
3. Rebuild and install

### Important notes

- **Backend must be running.** Quick-login still calls the real `POST /auth/login` API. If the backend is down, the login fails with an error — but the username+password are still auto-filled.
- **Security.** This feature is **only compiled into the `local` flavor** via `BuildConfig.BUILD_VARIANT`. The `campusStaging`, `internetStaging`, and `production` flavors never include it.
- **Gate logic.** `LoginViewModel.init {}` checks:
  ```kotlin
  val isLocalBuild = com.mindshield.BuildConfig.BUILD_VARIANT == "local"
  _uiState.value = _uiState.value.copy(
      isTestMode = isLocalBuild,
      quickLoginUsers = if (isLocalBuild) DEMO_USERS else emptyList(),
  )
  ```

## UI Automation Debug

For automated E2E testing of UI state (login flow, button visibility, navigation), use `uiautomator dump` to capture the current screen as XML instead of screenshots:

```bash
# Capture current screen layout as XML
adb shell uiautomator dump /data/local/tmp/ui.xml
adb shell cat /data/local/tmp/ui.xml | grep -o 'text="[^"]*"' | head -30

# Check for specific elements (e.g., verify quick-login buttons are visible)
adb shell cat /data/local/tmp/ui.xml | grep -o 'class="[^"]*" text="[^"]*"'

# Check login button state (enabled/disabled)
adb shell cat /data/local/tmp/ui.xml | grep -i login
```

This is more reliable than `screencap` for debugging because:
- You see actual button text, state, and content descriptions
- No OCR needed — grep/search the XML directly
- Works even when adb screencap fails on certain devices
- Can verify `testTag` attributes (e.g., `login-button`)

### Launch -> Dump flow

```bash
# Launch app fresh (no cached state)
adb shell am start -n com.mindshield.local/.MainActivity
sleep 3  # wait for splash -> login screen

# Dump login screen UI
adb shell uiautomator dump /data/local/tmp/ui.xml
adb shell cat /data/local/tmp/ui.xml | grep -o 'text="[^"]*"' > /tmp/login_elements.txt
cat /tmp/login_elements.txt

# Verify quick-login buttons are present
if grep -q '刘洋' /tmp/login_elements.txt; then
  echo "✅ Quick-login buttons visible"
else
  echo "❌ Quick-login buttons not found"
fi
```

## Floating Login Card (New)

The login screen is now rendered as a **floating Card overlay** with gradient background:

```
┌────────────────────────────────────┐
│  🌈 渐变背景（TrustPrimary 淡出）     │
│                                    │
│     ┌──────────────────────┐       │
│     │  🛡️                   │       │
│     │  Mind Shield         │       │
│     │  心理健康教育大数据平台  │       │
│     │                      │       │
│     │  ┌────────────────┐   │       │
│     │  │ 用户名          │   │       │
│     │  └────────────────┘   │       │
│     │  ┌────────────────┐   │       │
│     │  │ 密码            │   │       │
│     │  └────────────────┘   │       │
│     │  ☐ 记住登录状态       │       │
│     │  ┌────────────────┐   │       │
│     │  │     登录        │   │       │
│     │  └────────────────┘   │       │
│     │                      │       │
│     │  测试环境 — 快速登录   │       │
│     │  [刘洋] [黄丽] [陈静]  │       │
│     └──────────────────────┘       │
│        ↑ 悬浮 Card（8dp 阴影）      │
└────────────────────────────────────┘
```

**Entry animation:** Card fades in + scales from 85% → 100% over 500ms (FastOutSlowIn easing). Scrim gradient fades in over 300ms.

## Auto-Login Flow

When a user has logged in previously WITH "记住登录状态" checked, the app auto-logs in on subsequent launches:

### Flow
```
App launch → version check
  → hasSavedSession()? OR hasPersistentSession()?
    → YES: initialRoute = SPLASH
      → AnimatedSplashScreen (logo scale-up + fade, 800ms)
        → tryRestoreSession() validates tokens
          → AuthState.Authenticated
            → SplashGate navigates to HOME (skip login entirely)
          → AuthState.Error (backend down + no cached userInfo)
            → SplashGate navigates to LOGIN
          → AuthState.Error (backend down + HAS cached userInfo)
            → Optimistic restore → SplashGate → HOME
    → NO: initialRoute = LOGIN (show floating card)
```

### Key files

| Layer | File | What changed |
|-------|------|-------------|
| Splash | `ui/components/AnimatedSplashScreen.kt` | New — logo animation (scale + alpha) |
| Storage | `auth/PersistentSessionStore.kt` | SessionData now caches userId + username + roleGrants |
| Auth | `auth/AuthRepository.kt` | `tryRestoreSession()` falls back to cached userInfo when backend unreachable |
| Navigation | `ui/navigation/NavGraph.kt` | `SplashGate` shows AnimatedSplashScreen for all states, auto-navigates after animation |
| View | `ui/auth/LoginScreen.kt` | Floating Card with gradient scrim + entry animation |

### Testing auto-login

```bash
# 1. Login with 记住登录状态 checked (backend must be running)
# 2. Force close
adb shell am force-stop com.mindshield.local

# 3. Relaunch — expect quick splash then auto-navigate to home
adb shell am start -n "com.mindshield.local/com.mindshield.MainActivity"
sleep 3
adb shell uiautomator dump /data/local/tmp/ui.xml
adb shell cat /data/local/tmp/ui.xml | grep -o 'text="[^"]*"' | head -10
# Should show home screen content, NOT login screen

# 4. Verify auto-login works across upgrade
./gradlew assembleLocalDebug
adb push ...app-local-debug.apk /data/local/tmp/mindshield.apk
adb shell cmd package install -r -t -d /data/local/tmp/mindshield.apk
adb shell am start -n "com.mindshield.local/com.mindshield.MainActivity"
# Should auto-login without showing login screen
```

### Offline fallback

If the backend is unreachable but a persistent session exists (from a previous "记住登录"):
1. `tryRestoreSession()` catches network exception
2. Loads cached `SessionData` from Downloads (`PersistentSessionStore.loadSession()`)
3. Creates optimistic `AuthState.Authenticated` with cached `userId`, `username`, `roleGrants`
4. SplashGate navigates to Home or RolePicker based on cached grants
5. Next time backend is reachable, the real user info replaces the cache

### Survivability

| Scenario | Data preserved? | Mechanism |
|----------|----------------|-----------|
| App update | ✅ | `-r -t -d` upgrade install |
| App data cleared | ✅ | Downloads file survives `pm clear` |
| App uninstall/reinstall | ✅ | Downloads file persists |
| Logout | ❌ (cleared) | Both SecureTokenStore + PersistentSessionStore cleared |

---

## End-to-End Testing with Docker Backend

### Overview

Mind Shield uses a Docker Compose stack for backend development and testing:

| Service | Port (host) | Description |
|---------|-------------|-------------|
| `db` (PostgreSQL 13) | 5432 | Database with persisted data at `./data/pgdata` |
| `api` (FastAPI) | **8011** | REST API at `/api/v1/`, healthcheck at `/api/v1/health` |

### Architecture

```
┌───────────┐     ADB reverse      ┌──────────────┐     docker network    ┌──────────┐
│  Phone    │ tcp:8000→tcp:8011    │   Docker     │   db:5432↔api:8000    │  PG DB   │
│ (Android) │─────────────────────▶│   Host OS    │──────────────────────▶│ (PG13)   │
│  app      │                      │  api:8011    │                      │ 🗄️       │
└───────────┘                      └──────────────┘                      └──────────┘
```

**Key**: The Android `local` flavor connects to `http://localhost:8000/api/v1/`. ADB reverse forwards phone's `localhost:8000` to host's `localhost:8011` (Docker API).

### Quick Start (Backend)

```bash
cd mind-shield

# Build API image
# (uses Aliyun mirrors for apt/pip — fast in China)
docker compose build api

# Start everything (DB + API)
docker compose up -d

# Check health
docker compose logs api --tail 5
# Expected: "Application startup complete", "200 OK" on /api/v1/health
```

### Database Initialization

On first startup, the `db` service auto-seeds from `scripts/db-init/01-init.sql` (a PostgreSQL 16 `pg_dump` → PG13-compatible dump). This contains:
- All schema tables (55 tables)
- Demo users (32 users, all with known passwords)
- Sample consultation/assessment/crisis data

The API entrypoint checks for existing data via `SELECT COUNT(*) FROM public.user WHERE username LIKE 'demo_%'` and skips seeding if data already exists.

### Connect Phone to Docker Backend

```bash
# 1. Ensure phone connected via USB
adb devices
# Output: f20a77fe	device

# 2. Start Docker backend (if not already running)
docker compose up -d

# 3. ADB reverse: phone's localhost:8000 → host's localhost:8011 (Docker API)
adb reverse tcp:8000 tcp:8011
# Verify:
adb reverse --list
# Expected: 8000 8011

# 4. Build and install Android app
cd android
./gradlew assembleLocalDebug
adb push app/build/outputs/apk/local/debug/app-local-debug.apk \
  /data/local/tmp/mindshield.apk
adb shell cmd package install -r -t -d /data/local/tmp/mindshield.apk
```

### E2E Login Test Script

```bash
#!/usr/bin/env bash
# e2e-test-login.sh — Test login flow from Android phone
set -euo pipefail

PACKAGE="com.mindshield.local"
ACTIVITY="com.mindshield.MainActivity"
APK="android/app/build/outputs/apk/local/debug/app-local-debug.apk"

# 1. Verify backend is up
curl -sf http://localhost:8011/api/v1/health > /dev/null && \
  echo "✓ Backend is up" || { echo "✗ Backend not running"; exit 1; }

# 2. Set up ADB reverse
adb reverse tcp:8000 tcp:8011

# 3. Build & install
(cd android && ./gradlew assembleLocalDebug -q) && echo "✓ Build OK"
adb push "$APK" /data/local/tmp/mindshield.apk
adb shell cmd package install -r -t -d /data/local/tmp/mindshield.apk && echo "✓ Install OK"

# 4. Ensure screen is awake
adb shell input keyevent KEYCODE_WAKEUP
sleep 1
adb shell input swipe 540 2000 540 500  # unlock swipe
sleep 1

# 5. Launch app fresh
adb shell am force-stop "$PACKAGE"
adb shell am start -n "$PACKAGE/$ACTIVITY"
sleep 4

# 6. Verify login screen elements
adb shell uiautomator dump /data/local/tmp/ui.xml
if adb shell cat /data/local/tmp/ui.xml | grep -q '刘洋'; then
  echo "✓ Login screen visible with quick-login chips"
else
  echo "✗ Login screen not detected"
  exit 1
fi

# 7. Tap quick-login (刘洋 = demo_consultant_a)
# Bounds from uiautomator dump: [132,1684] to [356,1816]
# Center: (244, 1750)
adb shell input tap 244 1750
sleep 5

# 8. Check if login succeeded (should navigate past login screen)
adb shell uiautomator dump /data/local/tmp/ui2.xml
if adb shell cat /data/local/tmp/ui2.xml | grep -q '首页\|Home'; then
  echo "✓ Login successful"
else
  echo "✗ Login may have failed"
  adb shell cat /data/local/tmp/ui2.xml | grep -oP 'text="[^"]{1,50}"' | head -20
fi

# 9. Verify backend received the request
docker compose logs api --tail 10 | grep "POST /api/v1/auth/login"
echo "✓ Backend login request received"
```

### Phone Screen State: Troubleshooting

| Symptom | Cause | Fix |
|---------|-------|-----|
| `uiautomator dump` only shows clock/charging/battery | Phone is on lock screen | `adb shell input keyevent KEYCODE_WAKEUP` + swipe to unlock |
| `uiautomator dump` shows `NotificationShade` | Notification drawer is open | `adb shell input keyevent KEYCODE_HOME` then relaunch |
| App shows "Warning: Activity not started" | App already running in foreground | Normal — the intent is delivered to the existing instance |
| Login screen shows wrong autofilled user | Previous login session restored | `adb shell am force-stop com.mindshield.local` then relaunch |
| `adb reverse` fails with `error: no devices` | Phone disconnected | Check USB cable, `adb kill-server && adb start-server && adb devices` |

### Finding UI Element Bounds for Taps

```bash
# Dump UI
adb shell uiautomator dump /data/local/tmp/ui.xml
adb shell cat /data/local/tmp/ui.xml

# Extract bounds for all clickable elements
adb shell cat /data/local/tmp/ui.xml | grep -oP 'bounds="\[[0-9,\]]+\][^>]*text="[^"]+"'

# Parse bounds to get tap coordinates
# bounds="[x1,y1][x2,y2]" → tap center at ((x1+x2)/2, (y1+y2)/2)
# Example: bounds="[132,1684][356,1816]" → tap (244, 1750)
```

### Checking Backend Logs for App Requests

```bash
# Watch real-time API logs
docker compose logs -f api

# Filter to app-specific requests
docker compose logs api | grep -E "(auth/login|auth/me|mobile/home)"

# Check for errors
docker compose logs api | grep -i "error\|exception\|traceback"
```

### Common E2E Issues

| Issue | Root Cause | Resolution |
|-------|-----------|------------|
| Login returns 401 even with correct password | `passlib` + `bcrypt>=5.0` incompatibility | Pin `bcrypt<5.0.0` in `pyproject.toml`, rebuild |
| DB has 0 users after startup | Docker pgdata volume has stale data | Stop compose, clean `data/pgdata/` via `docker run --rm -v $(pwd)/data:/data alpine sh -c 'find /data/pgdata -mindepth 1 -delete'`, restart |
| API logs show "connection is closed" | DB restarted but API connection pool stale | `docker compose restart api` |
| Phone shows "数据加载失败" after login | Mobile home API returns 200 but response format mismatch | Check `GET /api/v1/mobile/home/{role}` response against Android data class; may need backend fix |
| `pg_dump` from PG16 fails on PG13 with `\restrict` | PG16 pg_dump adds `\restrict` meta-commands | Strip with `sed '/^\\restrict\|^\\unrestrict/d'` before restoring on PG13 |

### Demo Accounts for Testing

All demo accounts use password: `MindShield123!`

| Button Label | Username | Role | Quick-Login Bounds (x, y, phone-dep.) |
|-------------|----------|------|--------------------------------------|
| 刘洋 | `demo_consultant_a` | 咨询师 | tap (244, 1750) |
| 黄丽 | `demo_consultant_b` | 咨询师 | tap (492, 1750) |
| 陈静 | `demo_counselor_cs` | 辅导员 | tap (740, 1750) |
| 张明 | `demo_student_001` | 学生 | tap (240, 1906) |
| 马云飞 | `demo_dept_approver_cs` | 院系审批人 | tap (510, 1906) |
| 张晓 | `demo_student_affairs` | 学工处 | tap (785, 1906) |
| 王校长 | `demo_school_leader` | 校领导 | tap (N/A, second row) |
| demo_admin | `demo_admin` | 超级管理员 | no quick-login, manual `admin / admin123` |

**Note**: Bounds vary by phone resolution (tested on 1080x2400). Always verify with `uiautomator dump` first.

### Clean Reset Flow

```bash
# Full stack cleanup and reset
cd mind-shield

# Stop and remove containers + data
docker compose down

# Wipe DB data (root-owned from container)
docker run --rm -v $(pwd)/data:/data alpine sh -c 'find /data/pgdata -mindepth 1 -delete'

# Rebuild API (cache-bust if dependencies changed)
docker compose build --no-cache api

# Start fresh (init SQL runs automatically)
docker compose up -d

# Verify
docker compose logs api --tail 10
curl -sf http://localhost:8011/api/v1/health && echo "API ready"

# Reconnect phone
adb reverse tcp:8000 tcp:8011
adb shell am start -n com.mindshield.local/com.mindshield.MainActivity
```
