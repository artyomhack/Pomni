package com.pomni.app.ui.personalization

import androidx.annotation.DrawableRes
import com.pomni.app.R
import com.pomni.app.data.TopicIconKeys

object TopicIcons {
    @DrawableRes
    fun iconRes(iconKey: String): Int = when (iconKey) {
        TopicIconKeys.WORK -> R.drawable.ic_topic_work
        TopicIconKeys.HOME -> R.drawable.ic_topic_home
        TopicIconKeys.PERSONAL -> R.drawable.ic_topic_personal
        TopicIconKeys.SHOPPING -> R.drawable.ic_topic_shopping
        TopicIconKeys.HEALTH -> R.drawable.ic_topic_health
        TopicIconKeys.STUDY -> R.drawable.ic_topic_study
        TopicIconKeys.SPORT -> R.drawable.ic_topic_sport
        TopicIconKeys.FINANCE -> R.drawable.ic_topic_finance
        TopicIconKeys.TRAVEL -> R.drawable.ic_topic_travel
        else -> R.drawable.ic_topic_other
    }

    val BUILT_IN: List<String> = TopicIconKeys.BUILT_IN
}
