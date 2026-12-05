package com.studybuddy.app.domain

data class StudyQuote(val text: String, val author: String = "Unknown")

object StudyQuotes {
    val ALL = listOf(
        StudyQuote("Every late-night study session is an investment in the lives you'll save tomorrow."),
        StudyQuote("You're not just studying - you're preparing to save lives."),
        StudyQuote("Nursing school is temporary, but the lives you'll impact as a nurse are forever."),
        StudyQuote("One more page. One more lesson. You are built for this."),
        StudyQuote("Your hard work will speak for you. Breathe. You got this."),
        StudyQuote("Impossible is just a challenge that hasn't met your preparation yet."),
        StudyQuote("Every seasoned nurse was once exactly where you are. You belong here."),
        StudyQuote("Focus on progress, not perfection."),
        StudyQuote("Keep showing up. Your white coat moment is coming."),
        StudyQuote("What you do today matters forever."),
        StudyQuote("The difficult chapters are the ones that make you the calm one later."),
        StudyQuote("You didn't choose nursing; nursing chose you. Trust the calling."),
        StudyQuote("Courage grows with practice."),
        StudyQuote("You are becoming the nurse someone will need."),
        StudyQuote("Rise. Study. Heal."),
        StudyQuote("Keep steady. Keep going."),
        StudyQuote("Your dreams are worth the work."),
        StudyQuote("You are stronger than every hard day."),
        StudyQuote("Never forget why you started."),
        StudyQuote("You remember more than you think you do."),
        StudyQuote("Small hours, steady days, one exam at a time."),
        StudyQuote("Trust the process - you're closer than it feels.")
    )

    fun forDay(dayIso: String): StudyQuote {
        val doy = DateUtils.dayOfYear(dayIso)
        return ALL[doy % ALL.size]
    }
}
