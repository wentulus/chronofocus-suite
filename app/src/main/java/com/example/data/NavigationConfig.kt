package com.example.data

val DEFAULT_MAIN_TABS = listOf("DASHBOARD", "ALARM", "SCHEDULE", "FOCUS", "TOOLS")

enum class ChronosNavItem(
    val id: String,
    val title: String,
    val isContainer: Boolean = false,
    val defaultGroupId: String = "TOOLS"
) {
    DASHBOARD("DASHBOARD", "看板", isContainer = false, defaultGroupId = "TOOLS"),
    ALARM("ALARM", "闹钟", isContainer = false, defaultGroupId = "TOOLS"),
    SCHEDULE("SCHEDULE", "日程", isContainer = false, defaultGroupId = "TOOLS"),
    FOCUS("FOCUS", "专注", isContainer = true, defaultGroupId = "FOCUS"),
    TOOLS("TOOLS", "工具", isContainer = true, defaultGroupId = "TOOLS"),
    POMODORO("POMODORO", "番茄钟", isContainer = false, defaultGroupId = "FOCUS"),
    PLANS("PLANS", "计划任务", isContainer = false, defaultGroupId = "FOCUS"),
    STOPWATCH("STOPWATCH", "秒表", isContainer = false, defaultGroupId = "TOOLS"),
    COUNTDOWN("COUNTDOWN", "倒计时", isContainer = false, defaultGroupId = "TOOLS"),
    METRONOME("METRONOME", "节拍器", isContainer = false, defaultGroupId = "TOOLS"),
    TIMEZONE("TIMEZONE", "时区", isContainer = false, defaultGroupId = "TOOLS"),
    FIXED_CHIME("FIXED_CHIME", "定点报时", isContainer = false, defaultGroupId = "TOOLS"),
    INTERVAL("INTERVAL", "间隔提醒", isContainer = false, defaultGroupId = "TOOLS");

    companion object {
        fun fromId(id: String): ChronosNavItem? = entries.firstOrNull { it.id == id }

        val allIndividualModules: List<ChronosNavItem>
            get() = entries.filter { !it.isContainer }

        fun sanitizeMainTabs(raw: List<String>): List<String> {
            val valid = raw.filter { fromId(it) != null }.distinct().toMutableList()
            if ("TOOLS" !in valid) {
                valid.add("TOOLS")
            }
            if (valid.size < 2) {
                DEFAULT_MAIN_TABS.forEach { fallback ->
                    if (fallback !in valid && valid.size < 2) valid.add(0, fallback)
                }
            }
            return valid
        }

        fun resolveFocusSubTabs(mainTabs: List<String>): List<ChronosNavItem> {
            return listOf(POMODORO, PLANS).filter { it.id !in mainTabs }
        }

        fun resolveToolsSubTabs(mainTabs: List<String>): List<ChronosNavItem> {
            val hasFocusGroup = "FOCUS" in mainTabs
            val defaultToolModules = listOf(STOPWATCH, COUNTDOWN, METRONOME, TIMEZONE, FIXED_CHIME, INTERVAL)
            val demotedMainModules = listOf(DASHBOARD, ALARM, SCHEDULE)
            val focusFallback = if (!hasFocusGroup) listOf(POMODORO, PLANS) else emptyList()
            return (defaultToolModules + focusFallback + demotedMainModules).filter { it.id !in mainTabs }
        }
    }
}
