# Daily Plan (1.12.0): hand-off note

Branch `mcq-books/daily-plan-2026-12-30`, from `mcq-books/exam-banks-2026-12-29` at 7c998bd (1.11.0, DB 12).
User: not a programmer, no terminal; short simple English; every reply says "step k of 6"; commit and push after each step.
Never save any token in the repo, logs or remote URL.

## Agreed design
- Manual study unchanged, but saves right/wrong. Plan is extra. No destructive migration. App ID and signing key unchanged.
- New = never answered in ANY round; book order, then chapter, number. Chapter 999 (From exams) is never New; starred ones join review.
- 100/day: new >= 70, mistakes <= 15, starred ~12, non-starred ~3. Review default 30%, max 49%. Unused places go to new. Extra reviews wait, most important first.
- Starred: 1,3,7,16,35 days; wrong or guessed: 1 day. Non-starred old: 30, 90 days. Leech: wrong 5 times, at most once a week.
- Priority: starred often wrong > other wrong > starred due > non-starred old. Star changes apply at once (compute due dates on the fly).
- Day starts 4 a.m.; today's list is saved. Missed day does not double. Rest/light days, exam date, finish date or number/day.
- Plan books with order (name order default), 1 or 2-3 books with shares, all/odd/even/starred, chapters, finish chapter. Review toggles/shares, mixed/review first/new first. More, fewer, skip book today, rebuild.
- Screens: Today card on Library, plan settings, plan study screen with reason label, stats (forecast, mistakes per book, leeches).
- Old data: no mistake history (say so in the app); seen starred questions enter review gradually.
- Plan data goes into Settings > "Export progress and corrections" (NOT Facts "Backup all"). Old backups must load. Exam results stay separate.
- No early APK.

## Steps
1. [done, green] question_stats table (DB 13), right/wrong/guessed in study screen, backup, version 42, CI.
2. [done] data/plan/Planner.kt + PlannerTest.kt (13 tests). Step 3 must pass lastDay = studyDay(lastSeenAt) for seen questions without a stat.
3. [done, check CI] plan_meta table, data/plan/{PlanRepository,DayList}.kt, plan mode in StudyViewModel/StudyScreen (bookId -1), temporary "Today" button in Library header. Old Facts workflow is skipped on this branch.
   Step 5: stats screen (forecast via forecastFinishDay, mistakes per book, leech list), "no mistake history before 1.12.0" note, gentle start for old data.
4. [done, green] ui/plan/{TodayCard,PlanSettingsScreen}.kt, data/plan/SettingsCodec.kt, plan settings in the progress backup.
5. [done, green] PlanStats.kt, ui/plan/PlanStatsScreen.kt, old-data note, gentle start (oldData gets ~1/3 of starred places).
6. [done] Final checks; build of step 5 code green (67d6072, including the upgrade test from DB 10). Install guide given in chat. Nothing tested on a phone yet: fix what the user reports.

Migration 12->13 is not released yet: later steps may add tables to it.
No Android SDK in the chat workspace: check the build in Actions (API needs the user's token), or ask the user.
Pure Kotlin can be tested with the compiler jars in /opt/gradle/lib (K2JVMCompiler + JUnit).
