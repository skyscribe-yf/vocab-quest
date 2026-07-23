# Daily Goal + Goal-Aware Reminder — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task.
> Steps use checkbox (`- [ ]`) syntax for tracking. Load the relevant Android skills
> before each area: `android-local-persistence-datastore` (SettingsManager),
> `android-workmanager-notifications` + `android-background-work` (worker/scheduler),
> `android-permissions-activity-results` (POST_NOTIFICATIONS), `compose-ui` (ring).

**Goal:** Add a per-user daily practice goal (default 10, selectable 5/10/20) with a
Home progress ring and once-per-day bonus XP, plus a goal-aware daily reminder
notification that only fires when the goal isn't met.

**Architecture:** Pure domain additions (`DailyGoal`, `Xp.DAILY_GOAL_BONUS`), a
DataStore `SettingsManager`, a `@HiltWorker` reminder + scheduler, repository
return-value tweak, and Compose UI. No new dependencies. No Room schema change.
TDD-first on the domain layer.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room, DataStore, WorkManager, JUnit 4.

---

### Task 1: DailyGoal domain (TDD)

**Files:**
- Create: `app/src/test/java/com/vocablearn/domain/DailyGoalTest.kt`
- Create: `app/src/main/java/com/vocablearn/domain/DailyGoal.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.vocablearn.domain

import org.junit.Assert.*
import org.junit.Test

class DailyGoalTest {

    @Test
    fun `progress computes fraction remaining and met`() {
        val p = DailyGoal.progress(done = 3, target = 10)
        assertEquals(3, p.done)
        assertEquals(10, p.target)
        assertEquals(7, p.remaining)
        assertEquals(0.3f, p.fraction, 0.001f)
        assertFalse(p.met)
    }

    @Test
    fun `progress caps fraction at 1 and remaining at 0 when over target`() {
        val p = DailyGoal.progress(done = 15, target = 10)
        assertEquals(0, p.remaining)
        assertEquals(1f, p.fraction, 0.001f)
        assertTrue(p.met)
    }

    @Test
    fun `progress exactly at target is met`() {
        assertTrue(DailyGoal.progress(done = 10, target = 10).met)
    }

    @Test
    fun `progress with zero target is met and fraction is 1`() {
        val p = DailyGoal.progress(done = 0, target = 0)
        assertTrue(p.met)
        assertEquals(1f, p.fraction, 0.001f)
        assertEquals(0, p.remaining)
    }

    @Test
    fun `shouldNotify is false when disabled`() {
        assertFalse(DailyGoal.shouldNotify(enabled = false, done = 0, target = 10))
    }

    @Test
    fun `shouldNotify is false when goal already met`() {
        assertFalse(DailyGoal.shouldNotify(enabled = true, done = 10, target = 10))
    }

    @Test
    fun `shouldNotify is true when enabled and goal unmet`() {
        assertTrue(DailyGoal.shouldNotify(enabled = true, done = 2, target = 10))
    }
}
```

- [ ] **Step 2: Run tests — EXPECT FAILURE (DailyGoal not defined)**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.DailyGoalTest"
```
Expected: FAIL — `DailyGoal` unresolved.

- [ ] **Step 3: Create the domain object**

```kotlin
package com.vocablearn.domain

/** A learner's progress toward today's practice goal. Pure — no Android imports. */
data class DailyGoalProgress(val done: Int, val target: Int) {
    val remaining: Int = (target - done).coerceAtLeast(0)
    val met: Boolean = done >= target
    val fraction: Float = if (target <= 0) 1f else (done.toFloat() / target).coerceIn(0f, 1f)
}

object DailyGoal {
    fun progress(done: Int, target: Int): DailyGoalProgress = DailyGoalProgress(done, target)

    /** Whether the daily reminder should fire: only when enabled and the goal isn't met. */
    fun shouldNotify(enabled: Boolean, done: Int, target: Int): Boolean =
        enabled && done < target
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.DailyGoalTest"
```
Expected: All 7 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/DailyGoal.kt \
        app/src/test/java/com/vocablearn/domain/DailyGoalTest.kt
git commit -m "feat: add DailyGoal domain with progress + reminder decision (TDD)"
```

---

### Task 2: XP bonus constant

**Files:**
- Modify: `app/src/main/java/com/vocablearn/domain/Sm2.kt`
- Modify: `app/src/test/java/com/vocablearn/domain/XpTest.kt`

- [ ] **Step 1: Add the constant to the `Xp` object**

In `Sm2.kt`, inside `object Xp`, add next to the other bonuses:
```kotlin
const val DAILY_GOAL_BONUS = 20L
```

- [ ] **Step 2: Add a test case to `XpTest.kt`**

```kotlin
    @Test
    fun `daily goal bonus is 20 XP`() {
        assertEquals(20L, Xp.DAILY_GOAL_BONUS)
    }
```

- [ ] **Step 3: Run tests**

```bash
./gradlew :app:testDebugUnitTest --tests "com.vocablearn.domain.XpTest"
```
Expected: All tests PASS.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/domain/Sm2.kt \
        app/src/test/java/com/vocablearn/domain/XpTest.kt
git commit -m "feat: add DAILY_GOAL_BONUS to XP economy"
```

---

### Task 3: SettingsManager (DataStore)

**Files:**
- Create: `app/src/main/java/com/vocablearn/data/SettingsManager.kt`

Mirror the existing `SessionManager` DataStore pattern.

- [ ] **Step 1: Create the manager**

```kotlin
package com.vocablearn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** App/user settings not tied to the forgetting-curve DB — daily goal + reminder prefs. */
class SettingsManager(private val context: Context) {

    private val reminderEnabledKey = booleanPreferencesKey("reminder_enabled")
    private val reminderHourKey = intPreferencesKey("reminder_hour")
    private fun goalKey(userId: Long) = intPreferencesKey("goal_$userId")
    private fun goalBonusDayKey(userId: Long) = intPreferencesKey("goal_bonus_day_$userId")

    val reminderEnabled: Flow<Boolean> = context.settingsStore.data.map { it[reminderEnabledKey] ?: false }
    val reminderHour: Flow<Int> = context.settingsStore.data.map { it[reminderHourKey] ?: DEFAULT_HOUR }

    fun dailyGoal(userId: Long): Flow<Int> =
        context.settingsStore.data.map { it[goalKey(userId)] ?: DEFAULT_GOAL }

    suspend fun dailyGoalNow(userId: Long): Int =
        context.settingsStore.data.first()[goalKey(userId)] ?: DEFAULT_GOAL

    suspend fun reminderEnabledNow(): Boolean =
        context.settingsStore.data.first()[reminderEnabledKey] ?: false

    suspend fun reminderHourNow(): Int =
        context.settingsStore.data.first()[reminderHourKey] ?: DEFAULT_HOUR

    suspend fun setDailyGoal(userId: Long, goal: Int) {
        context.settingsStore.edit { it[goalKey(userId)] = goal }
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[reminderEnabledKey] = enabled }
    }

    suspend fun setReminderHour(hour: Int) {
        context.settingsStore.edit { it[reminderHourKey] = hour }
    }

    /** Returns true and stamps today if the goal bonus has NOT yet been awarded today. */
    suspend fun tryClaimGoalBonus(userId: Long, todayEpochDay: Int): Boolean {
        val already = context.settingsStore.data.first()[goalBonusDayKey(userId)] ?: -1
        if (already == todayEpochDay) return false
        context.settingsStore.edit { it[goalBonusDayKey(userId)] = todayEpochDay }
        return true
    }

    companion object {
        const val DEFAULT_GOAL = 10
        const val DEFAULT_HOUR = 18
        val GOAL_OPTIONS = listOf(5, 10, 20)
    }
}
```

- [ ] **Step 2: Provide it in Hilt**

In `app/src/main/java/com/vocablearn/di/AppModule.kt`, add:
```kotlin
import com.vocablearn.data.SettingsManager
// ...
    @Provides @Singleton
    fun provideSettingsManager(@ApplicationContext context: Context): SettingsManager =
        SettingsManager(context)
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/SettingsManager.kt \
        app/src/main/java/com/vocablearn/di/AppModule.kt
git commit -m "feat: add SettingsManager DataStore for daily goal + reminder prefs"
```

---

### Task 4: ReviewRepository — daily-goal detection

**Files:**
- Modify: `app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt`

- [ ] **Step 1: Inject SettingsManager and extend SessionResult**

Add the constructor dependency:
```kotlin
class ReviewRepository @Inject constructor(
    private val progressDao: ProgressDao,
    private val reviewLogDao: ReviewLogDao,
    private val achievementDao: AchievementDao,
    private val userRepo: UserRepository,
    private val settings: com.vocablearn.data.SettingsManager,
) {
```

Extend the result type:
```kotlin
data class SessionResult(val bonusXp: Long, val unlockedBadge: Badge?, val dailyGoalMet: Boolean = false)
```

- [ ] **Step 2: Award the bonus in `finishSession`**

Update `finishSession` to check the goal after the streak/perfect logic, before returning:
```kotlin
suspend fun finishSession(userId: Long, allCorrect: Boolean): SessionResult {
    var bonus = 0L
    var badge: Badge? = null
    if (allCorrect) {
        bonus += Xp.PERFECT_SESSION
        if (unlockAchievement(userId, Badge.PERFECT_DAY.key)) badge = Badge.PERFECT_DAY
    }
    val streak = userRepo.touchStreak(userId)
    if (streak > 1) bonus += Xp.STREAK_DAY_BONUS
    if (streak >= 30 && unlockAchievement(userId, Badge.UNSTOPPABLE.key) && badge == null) badge = Badge.UNSTOPPABLE
    if (streak >= 7 && unlockAchievement(userId, Badge.ON_FIRE.key) && badge == null) badge = Badge.ON_FIRE
    if (streak >= 3 && unlockAchievement(userId, Badge.HOT_STREAK.key) && badge == null) badge = Badge.HOT_STREAK

    // Daily goal — award once per day when today's practice reaches the target.
    var goalMet = false
    val target = settings.dailyGoalNow(userId)
    if (todayReviews(userId) >= target &&
        settings.tryClaimGoalBonus(userId, UserRepository.todayEpochDay())) {
        bonus += Xp.DAILY_GOAL_BONUS
        goalMet = true
    }

    if (bonus > 0) userRepo.addXp(userId, bonus)
    return SessionResult(bonus, badge, goalMet)
}
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL (ViewModels still compile — `dailyGoalMet` has a default and callers ignore it until Task 8).

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/repository/ReviewRepository.kt
git commit -m "feat: award once-per-day daily goal bonus in finishSession"
```

---

### Task 5: ReminderScheduler + notification channel

**Files:**
- Create: `app/src/main/java/com/vocablearn/data/work/ReminderScheduler.kt`

- [ ] **Step 1: Create the scheduler**

```kotlin
package com.vocablearn.data.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun ensureChannel() {
        val mgr = context.getSystemService(NotificationManager::class.java)
        val existing = mgr.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Daily reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A nudge to hit your daily practice goal."
                }
            )
        }
    }

    /** Enqueue a daily reminder around [hour]:00. Idempotent (UPDATE). */
    fun schedule(hour: Int) {
        ensureChannel()
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes(hour), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
    }

    private fun initialDelayMinutes(hour: Int): Long {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
        }
        return ((next.timeInMillis - now.timeInMillis) / 60_000L).coerceAtLeast(1)
    }

    companion object {
        const val CHANNEL_ID = "daily_reminder"
        const val UNIQUE_NAME = "daily-reminder"
        const val NOTIFICATION_ID = 4201
    }
}
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: FAIL — `ReminderWorker` unresolved (created in Task 6). This is expected;
proceed to Task 6, then re-check.

- [ ] **Step 3: (defer commit until Task 6 compiles)**

---

### Task 6: ReminderWorker (@HiltWorker)

**Files:**
- Create: `app/src/main/java/com/vocablearn/data/work/ReminderWorker.kt`

- [ ] **Step 1: Create the worker**

```kotlin
package com.vocablearn.data.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.vocablearn.MainActivity
import com.vocablearn.R
import com.vocablearn.data.SessionManager
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.DailyGoal
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val sessionManager: SessionManager,
    private val settings: SettingsManager,
    private val reviewRepo: ReviewRepository,
    private val userRepo: UserRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val userId = sessionManager.currentUserId.first() ?: return Result.success()
        val enabled = settings.reminderEnabledNow()
        val target = settings.dailyGoalNow(userId)
        val done = reviewRepo.todayReviews(userId)
        if (!DailyGoal.shouldNotify(enabled, done, target)) return Result.success()

        val remaining = (target - done).coerceAtLeast(1)
        val user = userRepo.get(userId)
        val body = if (user != null && user.streakDays > 0 && user.lastStreakDay < UserRepository.todayEpochDay()) {
            "Keep your ${user.streakDays}-day streak alive! 🔥"
        } else {
            "$remaining ${if (remaining == 1) "word" else "words"} to go to hit today's goal."
        }
        notify("Time to practice! 🦊", body)
        return Result.success()
    }

    private fun notify(title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(applicationContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(ReminderScheduler.NOTIFICATION_ID, notification)
    }
}
```

> Note: `R.mipmap.ic_launcher` is used as a placeholder small icon. ponytail: a
> dedicated monochrome status-bar icon is nicer but not required for v1.

- [ ] **Step 2: Build to verify compilation (Tasks 5 + 6 together)**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/data/work/ReminderScheduler.kt \
        app/src/main/java/com/vocablearn/data/work/ReminderWorker.kt
git commit -m "feat: add goal-aware ReminderWorker and ReminderScheduler"
```

---

### Task 7: App start — channel + re-enqueue

**Files:**
- Modify: `app/src/main/java/com/vocablearn/VocabQuestApp.kt`

- [ ] **Step 1: Inject scheduler + settings, re-enqueue on start**

```kotlin
    @Inject lateinit var reminderScheduler: com.vocablearn.data.work.ReminderScheduler
    @Inject lateinit var settings: com.vocablearn.data.SettingsManager
```

In `onCreate`, after seeding:
```kotlin
        reminderScheduler.ensureChannel()
        appScope.launch {
            if (settings.reminderEnabledNow()) {
                reminderScheduler.schedule(settings.reminderHourNow())
            }
        }
```

- [ ] **Step 2: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/vocablearn/VocabQuestApp.kt
git commit -m "feat: create reminder channel and re-enqueue on app start"
```

---

### Task 8: Surface goal completion in Review/Learn

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt`

- [ ] **Step 1: Append the goal line in `ReviewViewModel.finishAll`**

Inside the `buildString` block, after the badge line:
```kotlin
            if (result.dailyGoalMet) append("\n🎯 Daily goal complete! +${com.vocablearn.domain.Xp.DAILY_GOAL_BONUS} XP")
```

- [ ] **Step 2: Append the goal line in `LearnViewModel.finishAll`**

Same addition inside its `buildString`:
```kotlin
            if (result.dailyGoalMet) append("\n🎯 Daily goal complete! +${com.vocablearn.domain.Xp.DAILY_GOAL_BONUS} XP")
```

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/review/ReviewViewModel.kt \
        app/src/main/java/com/vocablearn/ui/learn/LearnViewModel.kt
git commit -m "feat: surface daily goal completion on session DONE screens"
```

---

### Task 9: DailyGoalRing + Home wiring

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/components/CommonComponents.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt`

- [ ] **Step 1: Add `DailyGoalRing` to CommonComponents.kt**

```kotlin
@Composable
fun DailyGoalRing(done: Int, target: Int, modifier: Modifier = Modifier) {
    val progress = com.vocablearn.domain.DailyGoal.progress(done, target)
    val fraction by animateFloatAsState(progress.fraction, tween(600), label = "goal")
    Box(modifier.size(88.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(88.dp)) {
            val stroke = 10.dp.toPx()
            drawArc(
                color = RewardPalette.grape.copy(alpha = 0.18f),
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
            drawArc(
                color = if (progress.met) RewardPalette.grass else RewardPalette.gold,
                startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (progress.met) "✅" else "🎯", style = MaterialTheme.typography.titleMedium)
            Text("$done / $target", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}
```

Add imports as needed (`androidx.compose.foundation.Canvas`,
`androidx.compose.ui.graphics.StrokeCap`, `androidx.compose.ui.graphics.drawscope.Stroke`,
`androidx.compose.foundation.layout.size`).

- [ ] **Step 2: Extend HomeUiState + load**

In `HomeViewModel.kt`, add to `HomeUiState`:
```kotlin
    val dailyDone: Int = 0,
    val dailyGoal: Int = SettingsManager.DEFAULT_GOAL,
```

Inject `SettingsManager` into `HomeViewModel`, and in `load` set:
```kotlin
                    dailyDone = reviewRepo.todayReviews(userId),
                    dailyGoal = settings.dailyGoalNow(userId),
```
(add `import com.vocablearn.data.SettingsManager`).

- [ ] **Step 3: Place the ring in the "Today" card**

In `HomeScreen.kt`, inside the Today `Card`'s `Column`, wrap the header + ring in a Row:
```kotlin
Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text("Today", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    com.vocablearn.ui.components.DailyGoalRing(done = state.dailyDone, target = state.dailyGoal)
}
```
(remove the standalone "Today" `Text` that this replaces).

- [ ] **Step 4: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/components/CommonComponents.kt \
        app/src/main/java/com/vocablearn/ui/home/HomeViewModel.kt \
        app/src/main/java/com/vocablearn/ui/home/HomeScreen.kt
git commit -m "feat: add daily goal progress ring to Home"
```

---

### Task 10: Profile — goal picker + reminder settings + permission

**Files:**
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileViewModel.kt`
- Modify: `app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt`

- [ ] **Step 1: Add settings state + actions to ProfileViewModel**

Inject `SettingsManager` + `ReminderScheduler`. Add to `ProfileUiState`:
```kotlin
    val dailyGoal: Int = SettingsManager.DEFAULT_GOAL,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = SettingsManager.DEFAULT_HOUR,
```

In `load`, collect goal/reminder flows into state, e.g.:
```kotlin
        viewModelScope.launch {
            settings.dailyGoal(userId).collect { _state.value = _state.value.copy(dailyGoal = it) }
        }
        viewModelScope.launch {
            settings.reminderEnabled.collect { _state.value = _state.value.copy(reminderEnabled = it) }
        }
        viewModelScope.launch {
            settings.reminderHour.collect { _state.value = _state.value.copy(reminderHour = it) }
        }
```

Add actions:
```kotlin
    fun setGoal(userId: Long, goal: Int) = viewModelScope.launch { settings.setDailyGoal(userId, goal) }

    fun setReminderEnabled(enabled: Boolean, hour: Int) = viewModelScope.launch {
        settings.setReminderEnabled(enabled)
        if (enabled) scheduler.schedule(hour) else scheduler.cancel()
    }

    fun setReminderHour(hour: Int, enabled: Boolean) = viewModelScope.launch {
        settings.setReminderHour(hour)
        if (enabled) scheduler.schedule(hour)
    }
```

- [ ] **Step 2: Add UI on ProfileScreen**

Add a "Daily goal" segmented row (`SettingsManager.GOAL_OPTIONS` → `FilterChip`s calling
`viewModel.setGoal`), and a "Daily reminder" `Switch` + hour picker. Gate enabling on
`POST_NOTIFICATIONS` (API 33+):
```kotlin
val context = LocalContext.current
val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
) { granted ->
    if (granted) viewModel.setReminderEnabled(true, state.reminderHour)
    // denied: leave switch off (state stays false)
}
// Switch onCheckedChange:
onCheckedChange = { want ->
    if (!want) { viewModel.setReminderEnabled(false, state.reminderHour); return@Switch }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        viewModel.setReminderEnabled(true, state.reminderHour)
    }
}
```

Hour picker: a simple set of chips (e.g. 16 / 18 / 20) or a small stepper calling
`viewModel.setReminderHour(hour, state.reminderEnabled)`. Keep it minimal.

- [ ] **Step 3: Build to verify compilation**

```bash
./gradlew :app:compileDebugKotlin
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/vocablearn/ui/profile/ProfileViewModel.kt \
        app/src/main/java/com/vocablearn/ui/profile/ProfileScreen.kt
git commit -m "feat: add daily goal picker + reminder settings to Profile"
```

---

### Task 11: Final verification

- [ ] **Step 1: Run all unit tests**

```bash
./gradlew :app:testDebugUnitTest
```
Expected: All tests PASS (Sm2Test, XpTest incl. DAILY_GOAL_BONUS, NextStepRecommenderTest, DailyGoalTest).

- [ ] **Step 2: Full debug build**

```bash
./gradlew :app:assembleDebug
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Manual smoke (device/emulator, optional but recommended)**

```bash
./gradlew :app:installDebug
```
Verify: ring updates as you review; hitting the target shows the "🎯 Daily goal
complete!" line and awards +20 XP once; enabling the reminder prompts for the
notification permission and schedules the job; the reminder does not fire once the
goal is met.

- [ ] **Step 4: Final commit (if anything remains)**

```bash
git status
git add -A
git commit -m "feat: complete daily goal + goal-aware reminder"
```

---

### File checklist

- `domain/DailyGoal.kt` (NEW)
- `domain/Sm2.kt` (MODIFIED — `Xp.DAILY_GOAL_BONUS`)
- `data/SettingsManager.kt` (NEW)
- `data/work/ReminderScheduler.kt` (NEW)
- `data/work/ReminderWorker.kt` (NEW)
- `data/repository/ReviewRepository.kt` (MODIFIED)
- `di/AppModule.kt` (MODIFIED)
- `VocabQuestApp.kt` (MODIFIED)
- `ui/components/CommonComponents.kt` (MODIFIED — `DailyGoalRing`)
- `ui/home/HomeViewModel.kt` / `HomeScreen.kt` (MODIFIED)
- `ui/profile/ProfileViewModel.kt` / `ProfileScreen.kt` (MODIFIED)
- `ui/review/ReviewViewModel.kt` / `ui/learn/LearnViewModel.kt` (MODIFIED)
- `app/src/test/java/com/vocablearn/domain/DailyGoalTest.kt` (NEW)
- `app/src/test/java/com/vocablearn/domain/XpTest.kt` (MODIFIED)
