package com.pomni.app.data

object TopicIconKeys {
    const val WORK = "work"
    const val HOME = "home"
    const val PERSONAL = "personal"
    const val SHOPPING = "shopping"
    const val HEALTH = "health"
    const val STUDY = "study"
    const val SPORT = "sport"
    const val FINANCE = "finance"
    const val TRAVEL = "travel"
    const val OTHER = "other"
    const val CUSTOM = "custom"

    val BUILT_IN: List<String> = listOf(
        WORK,
        HOME,
        PERSONAL,
        SHOPPING,
        HEALTH,
        STUDY,
        SPORT,
        FINANCE,
        TRAVEL,
        OTHER,
    )

    val ALL: List<String> = BUILT_IN + CUSTOM
}

object TopicColorKeys {
    const val BLUE = "blue"
    const val TEAL = "teal"
    const val GREEN = "green"
    const val OLIVE = "olive"
    const val AMBER = "amber"
    const val ORANGE = "orange"
    const val RED = "red"
    const val TAUPE = "taupe"

    val ALL: List<String> = listOf(BLUE, TEAL, GREEN, OLIVE, AMBER, ORANGE, RED, TAUPE)
}

const val TOPIC_NAME_MAX_LENGTH = 50
