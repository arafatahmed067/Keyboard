package com.lipi.keyboard

import com.lipi.keyboard.engine.AvroPhoneticEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvroPhoneticEngineTest {

    @Test
    fun basicBanglaWords() {
        assertEquals("আমি", AvroPhoneticEngine.transliterate("ami"))
        assertEquals("বাংলা", AvroPhoneticEngine.transliterate("bangla"))
        assertEquals("আমার", AvroPhoneticEngine.transliterate("amar"))
        assertEquals("ভালোবাসি", AvroPhoneticEngine.transliterate("bhalObasi"))
        assertEquals("ধন্যবাদ", AvroPhoneticEngine.transliterate("dhonyobad"))
    }

    @Test
    fun contextualSuggestions() {
        val bhalo = AvroPhoneticEngine.transliterateWithSuggestions("bhalobashi")
        assertTrue(bhalo.suggestions.contains("ভালোবাসি"))

        val dhonno = AvroPhoneticEngine.transliterateWithSuggestions("dhonnobad")
        assertTrue(dhonno.suggestions.contains("ধন্যবাদ"))
        assertTrue(dhonno.suggestions.contains("dhonnobad"))

        val onchol = AvroPhoneticEngine.transliterateWithSuggestions("onchol")
        assertTrue(onchol.suggestions.contains("অঞ্চল"))

        val bhasha = AvroPhoneticEngine.transliterateWithSuggestions("bhasha")
        assertTrue(bhasha.suggestions.contains("ভাষা"))

        val brishti = AvroPhoneticEngine.transliterateWithSuggestions("brishti")
        assertTrue(brishti.suggestions.contains("বৃষ্টি"))
    }

    @Test
    fun conjunctsAndDiacritics() {
        assertEquals("ক্ষমা", AvroPhoneticEngine.transliterate("kShoma"))
        assertEquals("বিজ্ঞান", AvroPhoneticEngine.transliterate("biggan"))
        assertEquals("শঙ্খা", AvroPhoneticEngine.transliterate("shongkha"))
        assertEquals("ধর্ম", AvroPhoneticEngine.transliterate("dhormo"))
        assertEquals("চাঁদ", AvroPhoneticEngine.transliterate("cha^d"))
        assertEquals("উৎসব", AvroPhoneticEngine.transliterate("ut`sob"))
        assertEquals("২০২৬।", AvroPhoneticEngine.transliterate("2026."))
    }

    @Test
    fun auditedConjunctsAndZwjOrdering() {
        assertEquals("নিশ্চয়", AvroPhoneticEngine.transliterate("nishchoy"))
        assertEquals("শ্ছ", AvroPhoneticEngine.transliterate("shchh"))
        assertEquals("অঞ্চল", AvroPhoneticEngine.transliterate("ongchol"))
        assertEquals("বঞ্চ", AvroPhoneticEngine.transliterate("bongch"))
        assertEquals("বৃষ্টি", AvroPhoneticEngine.transliterate("brriShTi"))
        assertEquals("ষ্ঠ", AvroPhoneticEngine.transliterate("ShTh"))
        assertEquals("ক্ষ্ণ", AvroPhoneticEngine.transliterate("kShN"))
        assertEquals("র\u200D\u09CDয", AvroPhoneticEngine.transliterate("rZ"))
    }

    @Test
    fun backspaceRevertsAndPunctuationPreserved() {
        assertEquals("ধ", AvroPhoneticEngine.transliterate("dh"))
        assertEquals("দ", AvroPhoneticEngine.transliterate("d"))
        assertEquals("ভালবাশ", AvroPhoneticEngine.transliterate("bhalobash"))
        assertEquals("আমি, তুমি?", AvroPhoneticEngine.transliterate("ami, tumi?"))
        assertEquals("১০০৳।", AvroPhoneticEngine.transliterate("100$."))
    }
}
