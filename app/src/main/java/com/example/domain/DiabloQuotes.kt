package com.example.domain

import java.util.Calendar

/**
 * 30 original offline lines on focus, building, and discipline.
 * Zero film or celebrity quotes. Rotates once per new chat.
 */
object DiabloQuotes {

    val all: List<String> = listOf(
        "Quiet work compounds louder than noise.",
        "Start before you feel ready; clarity shows up halfway through.",
        "Protect the first hour and the rest of the day follows.",
        "Build what still matters after the novelty wears off.",
        "A finished draft teaches more than ten perfect plans.",
        "Small daily standards beat occasional bursts of effort.",
        "Focus is simply deciding what not to open today.",
        "Consistency turns fragile ideas into durable systems.",
        "Do the hard line first, while your mind is sharp.",
        "Momentum belongs to the person who keeps the promise.",
        "Measure progress by what you shipped, not what you checked.",
        "Discipline is kindness to the person you'll be next week.",
        "Clutter steals attention before you notice it's gone.",
        "Write it down, trim half of it, then act.",
        "Good craft hides the rush.",
        "Keep the loop tight: think clearly, build cleanly, refine.",
        "One steady brick beats a blueprint folded in a drawer.",
        "Calm execution is a quiet superpower.",
        "When the path splits, choose the step that builds skill.",
        "Attention is scarce — spend it where it leaves a mark.",
        "Reduce the friction on what counts; add it to distractions.",
        "Progress looks ordinary on the days that matter most.",
        "Fix the root once instead of patching the symptom twice.",
        "Let the result make the announcement.",
        "Respect the calendar you wrote when you were thinking straight.",
        "Sharp tools and short lists save whole afternoons.",
        "Rest on purpose so the work stays crisp.",
        "A clear question solves half the problem on arrival.",
        "Keep promises small enough to keep, then keep every one.",
        "Show up, stay level, build something worth keeping."
    )

    fun forSeed(seed: Int): String {
        val idx = ((seed % all.size) + all.size) % all.size
        return all[idx]
    }

    fun timeBasedGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String =
        when (hourOfDay) {
            in 5..11 -> "Good morning, sir"
            in 12..16 -> "Good afternoon, sir"
            else -> "Good evening, sir"
        }
}
