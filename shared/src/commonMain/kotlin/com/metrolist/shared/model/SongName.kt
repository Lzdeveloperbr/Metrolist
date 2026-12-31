package com.metrolist.shared.model

/** The title without additions such as "(Ao Vivo)" or "- Remastered", so that two versions of a song count as the same. */
internal fun songName(title: String): String {
    val name =
        title
            .substringBefore(" - ")
            .substringBefore(" (")
            .substringBefore(" [")
            .lowercase()
            .filter(Char::isLetterOrDigit)
    return name.ifEmpty { title }
}
