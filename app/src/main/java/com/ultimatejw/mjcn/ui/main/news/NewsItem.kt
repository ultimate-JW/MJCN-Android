package com.ultimatejw.mjcn.ui.main.news

import com.ultimatejw.mjcn.domain.model.Info
import com.ultimatejw.mjcn.domain.model.Notice

/** 소식 탭 한 줄: 교내 공지(Notice) 또는 교외 정보(Info). */
sealed class NewsItem {
    abstract val key: String
    abstract val isBookmarked: Boolean

    data class School(val notice: Notice) : NewsItem() {
        override val key get() = "n_${notice.id}"
        override val isBookmarked get() = notice.isBookmarked
    }

    data class Outside(val info: Info) : NewsItem() {
        override val key get() = "i_${info.id}"
        override val isBookmarked get() = info.isBookmarked
    }
}

enum class NewsFilter(val label: String, val countLabel: String) {
    CUSTOM("맞춤", "맞춤 소식"),
    SCHOOL("교내 공지", "교내 공지"),
    OUTSIDE("교외 정보", "교외 정보"),
    DEADLINE("마감 임박", "마감 임박"),
}
