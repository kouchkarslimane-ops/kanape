package fr.perso.kanape

import java.io.IOException

object M3uParser {
    private val attrRe = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")
    private const val NO_GROUP = "Sans catégorie"

    fun parse(lines: Sequence<String>): Library {
        val live = ArrayList<Entry>()
        val movies = ArrayList<Entry>()
        val series = ArrayList<Entry>()

        var name: String? = null
        var logo: String? = null
        var group = NO_GROUP

        for (raw in lines) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRe.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    val lastQuote = line.lastIndexOf('"')
                    val comma = line.indexOf(',', if (lastQuote >= 0) lastQuote else 0)
                    name = if (comma >= 0) line.substring(comma + 1).trim() else attrs["tvg-name"]
                    logo = attrs["tvg-logo"]?.ifBlank { null }
                    group = attrs["group-title"].orEmpty().ifBlank { NO_GROUP }
                }
                line.startsWith("#EXTGRP", ignoreCase = true) -> {
                    group = line.substringAfter(':').trim().ifBlank { NO_GROUP }
                }
                line.isEmpty() || line.startsWith("#") -> Unit
                else -> {
                    val kind = when {
                        line.contains("/movie/") -> Kind.MOVIE
                        line.contains("/series/") -> Kind.SERIES
                        else -> Kind.LIVE
                    }
                    val entry = Entry(line, name?.ifBlank { null } ?: line.substringAfterLast('/'), logo, group, kind, line)
                    when (kind) {
                        Kind.LIVE -> live += entry
                        Kind.MOVIE -> movies += entry
                        Kind.SERIES -> series += entry
                    }
                    name = null
                    logo = null
                    group = NO_GROUP
                }
            }
        }

        if (live.isEmpty() && movies.isEmpty() && series.isEmpty()) {
            throw IOException("Playlist vide ou invalide")
        }
        fun cats(list: List<Entry>) = list.map { it.categoryId }.distinct().map { Category(it, it) }
        val l = live.distinctBy { it.key }
        val m = movies.distinctBy { it.key }
        val s = series.distinctBy { it.key }
        return Library(l, m, s, cats(l), cats(m), cats(s))
    }
}
