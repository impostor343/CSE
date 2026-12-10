# Bytewise — Native Kotlin & Jetpack Compose CSE Roadmap

Bytewise is a native Android application built with Kotlin, Jetpack Compose, and Material Design 3 using an Architectural Minimalist UI/UX system. It organizes a complete 1,179-session Computer Science & Engineering curriculum across 42 modules, 344 topics, 25 multi-version projects, 2,547 practice questions, and a curated learning library with offline PDF support.

## Highlights
- **Architectural Minimalist UI**: Light ("Architectural Porcelain") and OLED Dark ("True Sleek Obsidian") themes, 8 curated accent presets, 6 locally bundled Google Font presets, font scaling, compact density, reduced motion, hairline borders, and a floating bottom navigation dock (adapting to `NavigationRail` on tablets/foldables).
- **Offline Two-Way Luma Sync (`io.github.impostor343.luma`)**: Preserves the exact package ID (`io.github.impostor343.cseroadmap`), signature permissions, `BytewiseSyncProvider` (`content://io.github.impostor343.cseroadmap.lumasync`), and v1 + v2 bidirectional event sync for completions, reopens, date-wise plans, notes, and structured reviews with echo-loop prevention.
- **Learning Liberty**: Put any session, module, or topic **On Hold** (with optional reason) or **Skip** it so "Next Up" flows around paused work while remaining accessible anytime.
- **Manual Date-Wise Planner + AI JSON Compatibility**: Build date-wise schedules directly inside the app (start date, sessions/day pace, skip weekends, drag/move dates, shift schedule, day focus notes) or use the AI Prompt Builder, Reply Parser, and `.json` Import/Export.
- **Study Accelerators & Native Widgets**: Built-in Focus Study Timer, Spaced-Repetition Revision Radar (`+3/+7/+21/+45d`), Surprise Me Quick Recall Drill, Study Velocity & Completion Forecast, Daily Reminders, `cse-roadmap-backup` JSON export/restore, and 3 home-screen widgets (`NextSessionWidget`, `ProgressWidget`, `TodayPlanWidget`).
