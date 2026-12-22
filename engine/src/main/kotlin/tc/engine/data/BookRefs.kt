package tc.engine.data

import kotlinx.serialization.Serializable
import tc.engine.platform.resourceText

/** APP-66: a page of one of the V1.1 books: [book] is the Library's catalog id (`assets/library/catalog.json`), [page] the PDF page (from 1), not the printed folio. */
@Serializable data class BookRef(val book: String, val page: Int) {
    /** "Court p.11", as the rule texts cite the books (titles are not translated). */
    override fun toString() = "${BookRefs.SHORT[book] ?: book} p.$page"
}

@Serializable internal data class BookRefFile(
    val rulesVersion: String, val items: Map<String, BookRef>, val models: Map<String, BookRef>, val abilities: Map<String, BookRef>,
    /** "item:id", "model:id" or "ability:model/name" with no page of its own, and why. */
    val none: Map<String, String> = emptyMap(),
)

/**
 * APP-66: where each weapon, item, rule, model and printed ability is defined in the books (`book-refs.json`, written by `tools/book_refs.py`; page
 * numbers only, no book text). One file of its own because not every weapon, rule or model has an entry in the info files.
 */
object BookRefs {
    /** The Library's books and the short names the citations use. */
    val SHORT: Map<String, String> = linkedMapOf(
        "rulebook" to "Rulebook", "quickstart" to "Quickstart", "new-antioch" to "New Antioch", "prussia" to "Prussia", "trench-pilgrims" to "Trench Pilgrims",
        "sacred-affliction" to "Procession", "sultanate" to "Sultanate", "heretic-legions" to "Heretic Legions", "naval-raiders" to "Naval Raiders",
        "black-grail" to "Black Grail", "court" to "Court", "mercenaries" to "Mercenaries",
    )

    internal val file: BookRefFile by lazy {
        DataReads.readAll("book-refs.json")
        InfoJson.decodeFromString(BookRefFile.serializer(), resourceText("/data/v1.1/book-refs.json") ?: error("missing book-refs.json"))
    }

    /** The page that defines a weapon, a piece of Battlekit or a rule. */
    fun item(id: String): BookRef? = file.items[id]
    /** The page with the model's entry; [key] may carry added pieces ("yuzbasi+mehteran"). */
    fun model(key: String): BookRef? = file.models[key.substringBefore('+')]
    /** The page with an ability printed on a model's entry. */
    fun ability(modelKey: String, name: String): BookRef? = file.abilities["${modelKey.substringBefore('+')}/$name"]
}
