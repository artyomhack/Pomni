package com.pomni.app.data

object DefaultTopics {
    data class DefaultTopic(
        val name: String,
        val iconKey: String,
        val colorKey: String,
    )

    val ALL: List<DefaultTopic> = listOf(
        DefaultTopic("Работа", TopicIconKeys.WORK, TopicColorKeys.BLUE),
        DefaultTopic("Дом", TopicIconKeys.HOME, TopicColorKeys.GREEN),
        DefaultTopic("Личное", TopicIconKeys.PERSONAL, TopicColorKeys.AMBER),
    )

    val NAMES: List<String> = ALL.map { it.name }
}
