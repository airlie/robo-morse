package com.robomorse.core

import kotlin.random.Random

/** What Listen along can play besides single characters. */
enum class ListenKind(val label: String) {
    CHARACTERS("Characters"),
    WORDS("Words"),
    ABBREVIATIONS("Abbreviations"),
    Q_CODES("Q codes"),
    PROSIGNS("Prosigns"),
    JOKES("Jokes"),
}

/**
 * One thing to play: [sound] is what the player keys (prosigns in angle brackets),
 * [shown] what the screen shows, and [spoken] what text-to-speech says as its name.
 */
data class ListenItem(
    val sound: String,
    val shown: String,
    val spoken: String,
    val meaning: String? = null,
    /** Said and shown before the sound: a joke's setup, whose punchline is the sound. */
    val lead: String? = null,
)

object ListenContent {
    /** Prosigns: letters run together with no gap, and what each means. */
    val prosigns: List<Pair<String, String>> = listOf(
        "AR" to "end of message",
        "SK" to "end of contact",
        "BT" to "break, new paragraph",
        "KN" to "go ahead, only the station I'm working",
        "AS" to "wait",
        "KA" to "starting a message",
    )

    val qCodes: List<String> = CopyContent.meanings.keys.filter { it.length == 3 && it[0] == 'Q' }.sorted()

    val abbreviations: List<String> =
        CopyContent.meanings.keys.filter { it !in qCodes && it.length >= 2 }.sorted()

    val words: List<String> = CopyContent.words.filter { it.length >= 2 && it !in CopyContent.meanings }

    /** Letters spaced out so text-to-speech spells them: "TNX" -> "T N X". */
    fun spelled(s: String): String = s.map(ListenDrill::spokenName).joinToString(" ")

    fun random(kind: ListenKind, random: Random): ListenItem = when (kind) {
        ListenKind.CHARACTERS -> error("Characters come from ListenDrill")
        ListenKind.WORDS -> words.random(random).let { ListenItem(it, it, it.lowercase()) }
        ListenKind.ABBREVIATIONS, ListenKind.Q_CODES ->
            (if (kind == ListenKind.Q_CODES) qCodes else abbreviations).random(random).let {
                ListenItem(it, it, "${spelled(it)}. ${CopyContent.meanings[it]}", CopyContent.meanings[it])
            }
        ListenKind.PROSIGNS -> prosigns.random(random).let { (p, meaning) ->
            ListenItem("<$p>", "<$p>", "${spelled(p)}. $meaning", meaning)
        }
        ListenKind.JOKES -> Jokes.all.random(random).let { (setup, punchline) ->
            ListenItem(punchline, punchline, punchline.lowercase(), lead = setup)
        }
    }
}
