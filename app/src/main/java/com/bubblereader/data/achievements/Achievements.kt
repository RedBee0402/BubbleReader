package com.bubblereader.data.achievements

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.db.DeletedComicEntity
import com.bubblereader.data.db.ReadingEventEntity
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.stats.ReadingStatsCalculator
import com.bubblereader.ui.library.ComicRunGrouper
import com.bubblereader.ui.library.LibraryShelfEntry
import com.bubblereader.ui.library.StoryArcGrouper
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

enum class AchievementTier(val label: String) {
    BRONZE("Бронза"),
    SILVER("Серебро"),
    GOLD("Золото"),
    LEGENDARY("Легенда"),
}

enum class AchievementCategory(val label: String) {
    READING("Чтение"),
    STREAK("Дисциплина"),
    COMPLETION("Завершённые комиксы"),
    STORY("Истории и серии"),
    EXPLORER("Коллекция и исследование"),
}

/** Snapshot of everything achievements can be computed from. Pure data, easy to unit-test. */
data class AchievementInput(
    val totalPages: Int = 0,
    val activeDays: Int = 0,
    val longestStreak: Int = 0,
    val maxPagesInDay: Int = 0,
    val nightPages: Int = 0,
    val morningPages: Int = 0,
    val weekendDays: Int = 0,
    val completedComics: Int = 0,
    val fullyCompletedStories: Int = 0,
    val maxPagesInOneComic: Int = 0,
    val arcComics: Int = 0,
    val verifiedComics: Int = 0,
    val distinctDecades: Int = 0,
    val distinctSeries: Int = 0,
    val rtlComics: Int = 0,
    val ltrComics: Int = 0,
    val distinctModes: Int = 0,
    val favoriteComics: Int = 0,
    val uniqueComicsRead: Int = 0,
    val restoredComics: Int = 0,
    val libraryComics: Int = 0,
)

data class AchievementDef(
    val id: String,
    val title: String,
    val description: String,
    val category: AchievementCategory,
    val tier: AchievementTier,
    val icon: String,
    val target: Int,
    val value: (AchievementInput) -> Int,
)

/**
 * 50 comic-book achievements inspired by classic superhero comics.
 * All progress is computed locally from reading events and the library snapshot.
 */
object Achievements {

    private fun pages(target: Int, id: String, title: String, description: String, tier: AchievementTier, icon: String) =
        AchievementDef(id, title, description, AchievementCategory.READING, tier, icon, target) { it.totalPages }

    val all: List<AchievementDef> = listOf(
        // ---------------------------------------------------------------- READING (13)
        pages(1, "first_page", "Первый кадр", "Прочитайте первую страницу любого комикса.", AchievementTier.BRONZE, "🎬"),
        pages(10, "pages_10", "Сквозь панели", "10 прочитанных страниц.", AchievementTier.BRONZE, "📖"),
        pages(50, "pages_50", "Комикс-марафон", "50 прочитанных страниц.", AchievementTier.BRONZE, "📚"),
        pages(100, "pages_100", "Серебряный век", "100 прочитанных страниц.", AchievementTier.SILVER, "🥈"),
        pages(250, "pages_250", "Золотой век", "250 прочитанных страниц.", AchievementTier.GOLD, "🥇"),
        pages(500, "pages_500", "Бронзовый век", "500 прочитанных страниц.", AchievementTier.SILVER, "🥉"),
        pages(1000, "pages_1000", "Бесконечная сага", "1000 прочитанных страниц.", AchievementTier.GOLD, "♾️"),
        pages(2500, "pages_2500", "Мультивселенная", "2500 прочитанных страниц.", AchievementTier.LEGENDARY, "🌌"),
        pages(5000, "pages_5000", "Хранитель времени", "5000 прочитанных страниц.", AchievementTier.LEGENDARY, "⏳"),
        AchievementDef(
            "day_50", "Скоростной рывок", "50 страниц за один день.",
            AchievementCategory.READING, AchievementTier.SILVER, "⚡", 50,
        ) { it.maxPagesInDay },
        AchievementDef(
            "night_reader", "Ночная смена", "Чтение между полуночью и пятью утра.",
            AchievementCategory.READING, AchievementTier.SILVER, "🌙", 1,
        ) { it.nightPages },
        AchievementDef(
            "morning_reader", "Утренний кофе с комиксом", "Чтение с 6 до 9 утра.",
            AchievementCategory.READING, AchievementTier.BRONZE, "☕", 1,
        ) { it.morningPages },
        AchievementDef(
            "weekend_reader", "Выходной супергероя", "Чтение в субботу или воскресенье.",
            AchievementCategory.READING, AchievementTier.BRONZE, "🎉", 1,
        ) { it.weekendDays },

        // ---------------------------------------------------------------- STREAK (7)
        AchievementDef(
            "active_1", "Первый день", "Один активный день чтения.",
            AchievementCategory.STREAK, AchievementTier.BRONZE, "📅", 1,
        ) { it.activeDays },
        AchievementDef(
            "streak_3", "Неделя паутины", "Читайте 3 дня подряд.",
            AchievementCategory.STREAK, AchievementTier.SILVER, "🕸️", 3,
        ) { it.longestStreak },
        AchievementDef(
            "streak_7", "Стойкость Ваканды", "Читайте 7 дней подряд.",
            AchievementCategory.STREAK, AchievementTier.GOLD, "🐾", 7,
        ) { it.longestStreak },
        AchievementDef(
            "streak_14", "Несгибаемый щит", "Читайте 14 дней подряд.",
            AchievementCategory.STREAK, AchievementTier.GOLD, "🛡️", 14,
        ) { it.longestStreak },
        AchievementDef(
            "streak_30", "Сила воли Тони", "Читайте 30 дней подряд.",
            AchievementCategory.STREAK, AchievementTier.LEGENDARY, "🤖", 30,
        ) { it.longestStreak },
        AchievementDef(
            "streak_60", "Легенда Щ.И.Т.а", "Читайте 60 дней подряд.",
            AchievementCategory.STREAK, AchievementTier.LEGENDARY, "🦅", 60,
        ) { it.longestStreak },
        AchievementDef(
            "active_100", "Марафонец", "100 активных дней чтения.",
            AchievementCategory.STREAK, AchievementTier.GOLD, "🏃", 100,
        ) { it.activeDays },

        // ---------------------------------------------------------------- COMPLETION (13)
        AchievementDef(
            "complete_1", "Первый завершённый", "Дочитайте комикс до конца.",
            AchievementCategory.COMPLETION, AchievementTier.BRONZE, "✅", 1,
        ) { it.completedComics },
        AchievementDef(
            "complete_5", "Пятёрка Мстителей", "5 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.SILVER, "🖐️", 5,
        ) { it.completedComics },
        AchievementDef(
            "complete_10", "Десять колец", "10 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.GOLD, "💍", 10,
        ) { it.completedComics },
        AchievementDef(
            "complete_25", "Отряд героев", "25 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.SILVER, "🦸", 25,
        ) { it.completedComics },
        AchievementDef(
            "complete_50", "Совет Мстителей", "50 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.GOLD, "⚔️", 50,
        ) { it.completedComics },
        AchievementDef(
            "complete_100", "Иллюминаты", "100 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.LEGENDARY, "💎", 100,
        ) { it.completedComics },
        AchievementDef(
            "complete_250", "Библиотека Ваканды", "250 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.LEGENDARY, "🏛️", 250,
        ) { it.completedComics },
        AchievementDef(
            "complete_500", "Хранитель мультивселенной", "500 прочитанных комиксов.",
            AchievementCategory.COMPLETION, AchievementTier.LEGENDARY, "🌠", 500,
        ) { it.completedComics },
        AchievementDef(
            "story_complete_1", "Полное собрание", "Полностью прочитайте серию или сюжетную арку (от двух выпусков).",
            AchievementCategory.COMPLETION, AchievementTier.SILVER, "📦", 1,
        ) { it.fullyCompletedStories },
        AchievementDef(
            "story_complete_3", "Трилогия", "3 полностью прочитанные серии или сюжетные арки.",
            AchievementCategory.COMPLETION, AchievementTier.GOLD, "🎞️", 3,
        ) { it.fullyCompletedStories },
        AchievementDef(
            "story_complete_5", "Фаза героя", "5 полностью прочитанных серий или сюжетных арок.",
            AchievementCategory.COMPLETION, AchievementTier.GOLD, "🎭", 5,
        ) { it.fullyCompletedStories },
        AchievementDef(
            "story_complete_10", "Сага бесконечности", "10 полностью прочитанных серий или сюжетных арок.",
            AchievementCategory.COMPLETION, AchievementTier.LEGENDARY, "💫", 10,
        ) { it.fullyCompletedStories },
        AchievementDef(
            "epic_100", "Эпос", "Прочитайте 100 страниц одного комикса.",
            AchievementCategory.COMPLETION, AchievementTier.GOLD, "📜", 100,
        ) { it.maxPagesInOneComic },

        // ---------------------------------------------------------------- STORY (10)
        AchievementDef(
            "arc_1", "Золотая лихорадка", "В библиотеке есть комикс с подтверждённой сюжетной аркой.",
            AchievementCategory.STORY, AchievementTier.BRONZE, "🗺️", 1,
        ) { it.arcComics },
        AchievementDef(
            "arc_5", "Хроникёр", "5 комиксов с сюжетной аркой.",
            AchievementCategory.STORY, AchievementTier.SILVER, "🧭", 5,
        ) { it.arcComics },
        AchievementDef(
            "arc_25", "Историк Марвел", "25 комиксов с сюжетной аркой.",
            AchievementCategory.STORY, AchievementTier.GOLD, "📚", 25,
        ) { it.arcComics },
        AchievementDef(
            "arc_50", "Архивариус", "50 комиксов с сюжетной аркой.",
            AchievementCategory.STORY, AchievementTier.LEGENDARY, "🗄️", 50,
        ) { it.arcComics },
        AchievementDef(
            "verified_10", "Автоорганизатор", "10 комиксов подтверждено по открытым источникам.",
            AchievementCategory.STORY, AchievementTier.SILVER, "🔎", 10,
        ) { it.verifiedComics },
        AchievementDef(
            "decades_3", "Путешественник во времени", "Комиксы из трёх разных десятилетий.",
            AchievementCategory.STORY, AchievementTier.SILVER, "🕰️", 3,
        ) { it.distinctDecades },
        AchievementDef(
            "decades_5", "Коллекционер эпох", "Комиксы из пяти разных десятилетий.",
            AchievementCategory.STORY, AchievementTier.GOLD, "🏺", 5,
        ) { it.distinctDecades },
        AchievementDef(
            "series_3", "Мультивселенский читатель", "3 разные серии на полке.",
            AchievementCategory.STORY, AchievementTier.BRONZE, "🌍", 3,
        ) { it.distinctSeries },
        AchievementDef(
            "series_5", "Кроссовер", "5 разных серий на полке.",
            AchievementCategory.STORY, AchievementTier.SILVER, "🌐", 5,
        ) { it.distinctSeries },
        AchievementDef(
            "series_10", "Вселенная на полке", "10 разных серий на полке.",
            AchievementCategory.STORY, AchievementTier.GOLD, "🪐", 10,
        ) { it.distinctSeries },

        // ---------------------------------------------------------------- EXPLORER (7)
        AchievementDef(
            "rtl_10", "Мангака", "10 комиксов в режиме манги (справа налево).",
            AchievementCategory.EXPLORER, AchievementTier.SILVER, "🎌", 10,
        ) { it.rtlComics },
        AchievementDef(
            "ltr_10", "Западный герой", "10 комиксов западного направления (слева направо).",
            AchievementCategory.EXPLORER, AchievementTier.SILVER, "🤠", 10,
        ) { it.ltrComics },
        AchievementDef(
            "modes_3", "Три измерения", "Комиксы во всех трёх режимах чтения: страницы, вертикально и вебтун.",
            AchievementCategory.EXPLORER, AchievementTier.SILVER, "🔀", 3,
        ) { it.distinctModes },
        AchievementDef(
            "favorites_10", "Хранитель библиотеки", "10 комиксов в избранном.",
            AchievementCategory.EXPLORER, AchievementTier.SILVER, "⭐", 10,
        ) { it.favoriteComics },
        AchievementDef(
            "unique_read_25", "Зал славы", "Страницы из 25 разных комиксов (учитывается и история удалённых).",
            AchievementCategory.EXPLORER, AchievementTier.GOLD, "🏅", 25,
        ) { it.uniqueComicsRead },
        AchievementDef(
            "restore_1", "Воскрешение", "Верните в библиотеку ранее удалённый прочитанный комикс.",
            AchievementCategory.EXPLORER, AchievementTier.SILVER, "♻️", 1,
        ) { it.restoredComics },
        AchievementDef(
            "shelf_50", "Полка героя", "50 комиксов в библиотеке.",
            AchievementCategory.EXPLORER, AchievementTier.SILVER, "🏆", 50,
        ) { it.libraryComics },
    )

    val byId: Map<String, AchievementDef> = all.associateBy { it.id }

    const val TOTAL_COUNT: Int = 50

    fun rawProgress(def: AchievementDef, input: AchievementInput): Int = def.value(input).coerceAtLeast(0)

    fun progress(def: AchievementDef, input: AchievementInput): Int =
        rawProgress(def, input).coerceAtMost(def.target)

    fun evaluate(input: AchievementInput): List<String> =
        all.filter { rawProgress(it, input) >= it.target }.map { it.id }

    fun evaluate(input: AchievementInput, unlockedIds: Set<String>): List<String> =
        evaluate(input).filterNot { it in unlockedIds }

    /**
     * Builds the achievement snapshot from local reading history (including events of deleted
     * comics), the current library and deletion tombstones.
     */
    fun buildInput(
        events: List<ReadingEventEntity>,
        comics: List<ComicEntity>,
        deletedComics: List<DeletedComicEntity>,
        todayEpochDay: Long = LocalDate.now().toEpochDay(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): AchievementInput {
        val stats = ReadingStatsCalculator.compute(
            events = events,
            comicsById = comics.associateBy { it.id },
            todayEpochDay = todayEpochDay,
            zone = zone,
        )
        var nightPages = 0
        var morningPages = 0
        val eventsByComic = HashMap<Long, Int>()
        events.forEach { event ->
            val hour = Instant.ofEpochMilli(event.timestamp).atZone(zone).hour
            if (hour in 0..4) nightPages++
            if (hour in 6..8) morningPages++
            eventsByComic[event.comicId] = (eventsByComic[event.comicId] ?: 0) + 1
        }
        val weekendDays = stats.dailyCounts.keys.count { day ->
            val dow = LocalDate.ofEpochDay(day).dayOfWeek
            dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY
        }
        val fullyCompletedStories = StoryArcGrouper.organize(comics).count { entry ->
            when (entry) {
                is LibraryShelfEntry.Arc -> entry.totalCount >= 2 && entry.isFullyCompleted
                is LibraryShelfEntry.Run -> entry.totalCount >= 2 && entry.isFullyCompleted
                is LibraryShelfEntry.Single -> false
            }
        }
        val decades = HashSet<Int>()
        comics.forEach { comic ->
            val year = comic.chronologyYear.takeIf { it > 0 } ?: comic.arcStartYear
            if (year > 0) decades.add((year / 10) * 10)
        }
        val series = HashSet<String>()
        comics.forEach { comic ->
            val name = comic.seriesName.ifBlank {
                ComicRunGrouper.parseTitle(comic.title)?.seriesTitle?.takeIf { it.isNotBlank() } ?: comic.title
            }
            if (name.isNotBlank()) series.add(name.trim().lowercase(Locale.ROOT))
        }
        return AchievementInput(
            totalPages = stats.totalPages,
            activeDays = stats.activeDays,
            longestStreak = stats.longestStreak,
            maxPagesInDay = stats.dailyCounts.values.maxOrNull() ?: 0,
            nightPages = nightPages,
            morningPages = morningPages,
            weekendDays = weekendDays,
            completedComics = comics.count { it.isCompleted },
            fullyCompletedStories = fullyCompletedStories,
            maxPagesInOneComic = eventsByComic.values.maxOrNull() ?: 0,
            arcComics = comics.count { it.storyArc.isNotBlank() },
            verifiedComics = comics.count { it.metadataStatus == MetadataStatus.VERIFIED },
            distinctDecades = decades.size,
            distinctSeries = series.size,
            rtlComics = comics.count { it.readingDirection == com.bubblereader.data.model.ReadingDirection.RTL },
            ltrComics = comics.count { it.readingDirection == com.bubblereader.data.model.ReadingDirection.LTR },
            distinctModes = comics.map { it.readingMode }.distinct().size,
            favoriteComics = comics.count { it.isFavorite },
            uniqueComicsRead = events.map { it.comicId }.distinct().size,
            restoredComics = deletedComics.sumOf { it.restoreCount },
            libraryComics = comics.size,
        )
    }
}
