package org.stypox.dicio.skills.telephone

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/**
 * These tests are written from real failures on a real phone:
 * "I asked it to call Mom and it offered me several Moms", and "there is exactly one Dodo in
 * the phone and it still gave me options".
 *
 * Both were the matcher, not the microphone. Every case below runs in a second, without a
 * phone or an emulator.
 */
class ContactMatchingTest : StringSpec({

    // A phone book shaped like a real one: short nicknames, near-misses, shared first names.
    val phoneBook = listOf(
        "Mom", "Mohan Lal", "Monu", "Moma Aunty",
        "Dodo", "Dodol Sweets", "Dolly",
        "Saloni", "Salon Lakme",
        "Rakesh Sharma", "Rakesh Gupta",
        "Aheli Das",
    )

    fun best(spoken: String): String? {
        val ranked = ContactMatching.rank(spoken, phoneBook) { it }
        return if (ContactMatching.isClearWinner(ranked)) ranked.first().value else null
    }

    fun options(spoken: String): List<String> =
        ContactMatching.rank(spoken, phoneBook) { it }.map { it.value }

    "the exact name wins outright, even when similar names exist" {
        best("Mom") shouldBe "Mom"
        best("Dodo") shouldBe "Dodo"
        best("Saloni") shouldBe "Saloni"
    }

    "a name that only shares letters is not treated as equal" {
        // The old rule scored Mom, Mohan and Monu identically, which forced the chooser.
        val ranked = ContactMatching.rank("Mom", phoneBook) { it }
        ranked.first().value shouldBe "Mom"
        ranked.first().score shouldBe ContactMatching.EXACT
        ContactMatching.isClearWinner(ranked) shouldBe true
    }

    "a longer name containing the spoken one does not block the exact match" {
        best("Dodo") shouldBe "Dodo"      // not Dodol Sweets
        best("Salon") shouldBe "Salon Lakme"
    }

    "first name alone is enough when it is unambiguous" {
        best("Aheli") shouldBe "Aheli Das"
        best("Mohan") shouldBe "Mohan Lal"
    }

    "surname alone works" {
        best("Sharma") shouldBe "Rakesh Sharma"
    }

    "honorifics that were said but never saved" {
        best("Sharma ji") shouldBe "Rakesh Sharma"
    }

    "one misheard letter still finds the person" {
        best("Dodu") shouldBe "Dodo"
        best("Saloni") shouldBe "Saloni"
        best("Aeli") shouldBe "Aheli Das"
    }

    "two real people with the same first name are a genuine tie, so ask" {
        best("Rakesh") shouldBe null
        val choices = options("Rakesh")
        choices.size shouldBe 2
        choices.toSet() shouldBe setOf("Rakesh Sharma", "Rakesh Gupta")
    }

    "a name nobody has is not forced onto someone" {
        options("Ferdinand") shouldBe emptyList()
        options("") shouldBe emptyList()
    }

    "case and accents are ignored" {
        best("MOM") shouldBe "Mom"
        best("sáloni") shouldBe "Saloni"
    }
})
