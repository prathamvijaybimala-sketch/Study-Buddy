package com.studybuddy.app.domain

import java.util.Locale

/**
 * Deterministic daily personal touches (FNV-1a seeded off ISO date).
 * Preserves all warm Hinglish greetings, Saloni nickname roulette, victory copy,
 * and 5-day Pratham reward milestones from the original app.
 */
object DayFlavor {
    private val GREETINGS = listOf("Hiiii", "Hey", "Hello", "Namaste", "Hi")
    private val GREETING_EMOJIS = listOf("👋", "😊", "🙃", "😄", "☺️", "🙂")

    private val MORNING_LINES = listOf(
        "Uth gayi? Chalo ab shuru karte hai ☕",
        "Fresh chai, fresh padhai, let's go 🌤️",
        "Subah ka time golden hai, padhai lock karo 🔒😊",
        "Breakfast ho gaya? Perfect, ab table pe 😄",
        "Din abhi shuru hua hai, aaj ka target bhi 🎯"
    )

    private val AFTERNOON_LINES = listOf(
        "Dopahar ka mood, padhai ka boost ☀️",
        "Lunch done? Chalo, ab focus mode 😊",
        "Thakan aaye toh thodi chai, phir wapas table pe 🫖",
        "Afternoon slump? Chai + 20 min focused = full energy ⚡"
    )

    private val EVENING_LINES = listOf(
        "Library agayi? Ab karenge solid padhai 💪",
        "Sunset + notes = perfect combo 🌇",
        "Shaam ka batch shuru, full concentration on 💯",
        "Evening vibes, ek hi goal, aaj ka target pura ✅"
    )

    private val NIGHT_LINES = listOf(
        "Raat ka focus sabse alag hota hai 🌙 Chalo?",
        "Lights low, goals high, let's go ✨",
        "Aaj ki last session, strong end karte hai 🚀"
    )

    const val MONDAY_LINE = "Naya hafte, nayi energy, Monday ko beat karte hai 💪"
    const val SUNDAY_LINE = "Aaj rest day hai, par thoda revision bhi toh kar lena 😌"

    val DONE_MESSAGES = listOf(
        "You killed it today! 🥳 Proud of you, my Topper 🙂‍↕️",
        "Aaj tune bhut padha hai 😎, you deserve a Thriller movie tonight 😁",
        "Day done, goals done. Chalo ab thoda self-care 🧘‍♀️✨",
        "Health-conscious topper: padhai done, ab walk ya chai? 🚶‍♀️",
        "Yay! Aaj ka target pakka kar diya 💪🎉",
        "Consistency > intensity, and you're consistent, {name} 📈😊",
        "Full marks for effort aaj! Topper behavior 💯",
        "Aaj ka din tere naam, well done health-conscious topper 🏅",
        "All lectures done! Ab ghar jao aur thodi rest karo 😌💤",
        "Solid day, solid topper. Kal phir milte hai, taazgi ke saath 🌅",
        "Aaj ki mehnat ka reward: guilt-free chai break ☕😄",
        "Done. Fully done. Completely done. You're a legend 🥇"
    )

    val MILESTONE_MESSAGES = listOf(
        "Yay! You did {x} days of study 🎉 You've unlocked a reward, for which contact Pratham 😉",
        "{x} din ki streak! 🏆 Reward unlocked, ab baat Pratham se karo 📞😄",
        "{x} days strong, Topper 💪🔥 A reward is waiting, contact: Pratham 😌",
        "{x} days of showing up! 🌟 You earned a reward, Pratham se sampark karo 😁"
    )

    data class TimeGreeting(val text: String, val emoji: String)

    fun hashDay(input: String): Long {
        var h = 2166136261L
        for (ch in input) {
            h = h xor ch.code.toLong()
            h = (h * 16777619L) and 0xFFFFFFFFL
        }
        return h
    }

    private fun <T> pick(list: List<T>, seed: String): T =
        list[(hashDay(seed) % list.size.toLong()).toInt()]

    /** 70% Saloni, 20% Shalu, 10% Meloni when savedName == "saloni". */
    fun nameForDay(savedName: String, dayIso: String): String {
        val trimmed = savedName.trim()
        if (trimmed.lowercase(Locale.US) != "saloni") return trimmed
        val r = (hashDay("$dayIso:nickname") % 100L).toInt()
        return when {
            r < 20 -> "Shalu"
            r < 30 -> "Meloni"
            else -> "Saloni"
        }
    }

    fun openingWord(dayIso: String): String {
        val doy = DateUtils.dayOfYear(dayIso)
        return GREETINGS[doy % GREETINGS.size]
    }

    fun openingEmoji(dayIso: String): String {
        val doy = DateUtils.dayOfYear(dayIso)
        return GREETING_EMOJIS[(doy / 2) % GREETING_EMOJIS.size]
    }

    fun greetingForHour(hour: Int): TimeGreeting = when {
        hour in 5..11 -> TimeGreeting("Good Morning", "🌅")
        hour in 12..15 -> TimeGreeting("Good Afternoon", "🌞")
        hour in 16..18 -> TimeGreeting("Good Evening", "🌇")
        hour >= 19 -> TimeGreeting("Good Night", "🌃")
        else -> TimeGreeting("Still up? It's late", "🌙")
    }

    fun studyLineFor(dayIso: String, hour: Int): String {
        val dow = DateUtils.weekdayOf(dayIso)
        if (dow == 1) return MONDAY_LINE
        if (dow == 0) return SUNDAY_LINE
        val bank = when {
            hour in 5..11 -> MORNING_LINES
            hour in 12..15 -> AFTERNOON_LINES
            hour in 16..18 -> EVENING_LINES
            else -> NIGHT_LINES
        }
        return pick(bank, "$dayIso:study")
    }

    fun doneMessageFor(dayIso: String, name: String): String =
        pick(DONE_MESSAGES, "$dayIso:done").replace("{name}", name)

    fun milestoneMessageFor(streak: Int): String =
        pick(MILESTONE_MESSAGES, "milestone:$streak").replace("{x}", streak.toString())
}
