# Study Buddy

An offline-first, native Android study planner and spaced-repetition companion for NORCET / nursing exam preparation — rebuilt from scratch in **Kotlin, Jetpack Compose, Material 3, and native SQLite** to replace the legacy Capacitor/React prototype (`Norcet-Tracker`).

## Key Improvements Over Legacy `Norcet-Tracker`

- **True Native Speed (Zero WebView Tax):** Built directly with Jetpack Compose + Material 3 + `LazyColumn` virtualization for instant cold starts and smooth scrolling across 1,000+ lectures and multi-month calendars.
- **Row-Level SQLite Persistence:** Every checkbox tap executes a single-row SQLite `INSERT OR REPLACE` (`study_buddy.db`) instead of serializing entire JSON blobs into IndexedDB.
- **Fixed Schedule Bugs:**
  - Eliminated the permanent `backlogAnchor` compacting-queue trap: triggering **Catch me up** or **Shift schedule** cleanly excludes lectures watched *before* the new start date while keeping lectures watched *on/after* the start date pinned to their fixed days.
  - Fixed the daily morning streak reset: active streaks persist through the day (`N-day streak · watch 1 today`) until midnight instead of dropping to 0 every morning.
  - Fixed `remainingSec` in Plan Preview so "Watch time left" accurately subtracts watched lectures.
  - Added `ON_RESUME` midnight rollover refresh and native Android predictive Back gesture handling.
  - Clarified **Syllabus (Mark Done)** with explicit `watched in-app` vs `pre-done` badges and reliable Up/Down chapter reordering.
- **Legacy Backup & Curriculum Compatibility:** Directly imports your existing curriculum JSON files *and* legacy `Norcet-Tracker` v1 backup JSON files via Android's native file picker and Share Sheet (no base64 WebView hacks).

## Features Included

1. **Import (`ImportScreen`)**: Choose JSON file, paste raw JSON, or load the built-in NORCET demo curriculum; name-derived stable lecture IDs preserve progress across re-imports; missing durations default to 40 minutes.
2. **Today (`TodayScreen`)**: Personal greeting with Saloni/Shalu/Meloni daily nickname roulette, editable name, time-of-day Hinglish study lines, fixed streak badge, daily quote, pace indicator, collapsible soft `Today: Xh` week-scoped hours control + `Skip Day`, flat lecture checklist, animated victory card, collapsible `Watched today`, backlog & revision banners, and 5-day streak reward popups.
3. **Backlog (`BacklogScreen`)**: Park missed lectures on the next off day without moving the rest of the plan, return parked lectures, or shift the remaining schedule cleanly.
4. **Revision (`RevisionScreen`)**: Decoupled spaced-repetition queue (`[3, 14, 30]` looping indefinitely on the final interval), `Reviewed / Skip +1d / Drop`, customizable intervals, and **Questions by topic (MCQs)**.
5. **Timeline (`TimelineScreen`)**: Virtualized multi-month Sun–Sat calendar color-coded by subject and status (`completed`, `today`, `missed`, `rest/buffer`, `leave`, `off`), auto-scrolled to the current month, with interactive day-detail bottom sheets.
6. **Syllabus (`SyllabusScreen`)**: Manage pre-completed chapters/lectures (excluded from packing so finish dates shrink), distinguish in-app vs pre-done completion, and reorder chapters per subject.
7. **Plan & Pacing (`PlanScreen`, password-locked)**: Live finish-date preview, daily hours, playback speed, start date, study weekdays, subject ordering & include/exclude, per-subject buffers with auto-suggest + buffer mode toggle, Plan Lock settings, and interactive Leave Manager (tap dates or add ranges).
8. **Data & Backup (`DataScreen`)**: One-tap Share JSON or Save File export, schema-validated restore with diff preview, and Danger Zone reset / lock removal.

## Build & Test

Requires **JDK 17** and **Gradle 8.11.1** (or Android Studio Ladybug+):

```bash
gradle testDebugUnitTest --stacktrace
gradle assembleDebug --stacktrace
```

## Architecture

```
app/src/main/java/com/studybuddy/app/
  domain/
    Models.kt             # Curriculum, PlanConfig, LectureProgress, RevisionItem, ScheduleDay
    DurationUtils.kt      # Defensive HH:MM:SS / MM:SS / labelled parser + 40m default
    DateUtils.kt          # java.time.LocalDate helpers (0=Sun..6=Sat legacy compatible)
    IdGenerator.kt        # Deterministic name-derived slug IDs
    CurriculumParser.kt   # JSON curriculum parser with warnings & O(1) lecture index
    BufferAdvisor.kt      # Effective-hours buffer auto-suggestion (<20h:3d, <50h:4d, 50h+:5d)
    ScheduleEngine.kt     # Pure fixed-calendar bin-packer, buffers, off-day parking, soft dayHours
    RevisionEngine.kt     # Decoupled spaced-repetition queue & active topic MCQ tracking
    StatsCalculator.kt    # Plan stats, pace delta, unified missedLectures, day visual statuses
    StreakCalculator.kt   # Fixed streak engine (preserves morning streak, skips rest/off/leave)
    DayFlavor.kt          # Nickname roulette, Hinglish lines, victory copy, 5-day milestones
    StudyQuotes.kt        # 22 daily nursing study quotes
    MonthGridBuilder.kt   # Per-month Sun..Sat alignment across year boundaries
    PlanLock.kt           # Salted SHA-256 friction lock (legacy hash compatible)
    SubjectColors.kt      # Deterministic FNV-1a subject HSL palette
  data/
    BackupCodec.kt        # JSON export/import with validation & v1 compatibility
    StudyBuddyDatabase.kt # Native row-level SQLiteOpenHelper
    StudyBuddyRepository.kt
  ui/
    StudyBuddyViewModel.kt
    theme/Theme.kt        # Dark & Light Material 3 palettes
    components/CommonComponents.kt
    screens/              # Import, Today, Backlog, Revision, Timeline, Syllabus, Plan, Data
  MainActivity.kt         # Edge-to-edge host, ON_RESUME rollover, BackHandler, SAF & Share
```

## Planned Phase 2 Enhancements

- Daily study reminders & due-revision notifications via `WorkManager`
- Home-screen Glance widget showing today's remaining lectures & streak
- Subject & chapter drag-and-drop gestures in Compose
- Optional exam-date countdown & daily target reverse-calculator
