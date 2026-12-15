package com.example

import com.example.audio.MdxOnnxSeparator
import com.example.ui.components.CreditEntry
import com.example.ui.components.CreditsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * The Credits and licenses screen is built from the same model list the picker walks, so a model
 * that can be downloaded cannot ship without a credit line. These tests hold that, and the shape
 * of every row, so the screen cannot quietly lose a developer or a license.
 */
class CreditsCoverageTest {

    @Test
    fun everyModelInThePickerHasACreditLine() {
        val credited = CreditsCatalog.MODEL_ENTRIES.map { it.modelId }.toSet()
        val missing = MdxOnnxSeparator.MODELS.map { it.id }.filterNot { credited.contains(it) }
        assertEquals("models with no credit line", emptyList<String>(), missing)
    }

    @Test
    fun everyRowNamesADeveloperALicenseAndAWebPage() {
        val incomplete = CreditsCatalog.ALL.filter { entry ->
            entry.title.isBlank() ||
                entry.developer.isBlank() ||
                entry.license.isBlank() ||
                !entry.sourceUrl.startsWith("https://")
        }
        assertEquals("rows missing a field", emptyList<CreditEntry>(), incomplete)
    }

    @Test
    fun everyRowStartsWithTheDeveloperAndReadsAsOneSentence() {
        val broken = CreditsCatalog.ALL.filter { entry ->
            val sentence = entry.spokenSummary()
            !sentence.startsWith(entry.developer + ". ") ||
                !sentence.contains(entry.title + ".") ||
                !sentence.endsWith(".")
        }
        assertEquals("rows that do not start with the developer", emptyList<CreditEntry>(), broken)
    }

    @Test
    fun theLargeModelIsCreditedAsApacheTwo() {
        val large = CreditsCatalog.MODEL_ENTRIES.firstOrNull {
            it.modelId == "mel-band-roformer-duality-kara2-student"
        }
        assertNotNull("the large model is not in the credit list", large)
        assertEquals("Apache 2.0", large?.license)
    }

    @Test
    fun aModelWithNoStatedLicenseSaysSoInsteadOfGuessing() {
        val unclear = CreditsCatalog.MODEL_ENTRIES.filter {
            it.license == CreditsCatalog.NO_LICENSE_STATED
        }
        assertEquals("models that state no license", 22, unclear.size)
    }
}
