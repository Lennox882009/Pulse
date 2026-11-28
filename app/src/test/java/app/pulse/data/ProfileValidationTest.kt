package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidationTest {
    @Test
    fun ageAcceptsPlausibleValuesOnly() {
        assertEquals(30, ProfileValidation.age("30"))
        assertEquals(30, ProfileValidation.age(" 30 "))
        assertNull(ProfileValidation.age(""))
        assertNull(ProfileValidation.age("abc"))
        assertNull(ProfileValidation.age("9"))
        assertNull(ProfileValidation.age("101"))
    }

    @Test
    fun heightIsInCentimetres() {
        assertEquals(178, ProfileValidation.heightCm("178"))
        assertNull(ProfileValidation.heightCm("1.78"))
        assertNull(ProfileValidation.heightCm("99"))
        assertNull(ProfileValidation.heightCm("251"))
    }

    @Test
    fun weightAcceptsCommaAndDot() {
        assertEquals(72.5f, ProfileValidation.weightKg("72,5")!!, 0.001f)
        assertEquals(72.5f, ProfileValidation.weightKg("72.5")!!, 0.001f)
        assertNull(ProfileValidation.weightKg("29"))
        assertNull(ProfileValidation.weightKg("301"))
        assertNull(ProfileValidation.weightKg("kg"))
    }

    @Test
    fun optionalFieldsMayBeBlankButNotWrong() {
        assertTrue(ProfileValidation.optionalHeightOk(""))
        assertTrue(ProfileValidation.optionalHeightOk("180"))
        assertFalse(ProfileValidation.optionalHeightOk("18"))
        assertTrue(ProfileValidation.optionalWeightOk("  "))
        assertTrue(ProfileValidation.optionalWeightOk("80"))
        assertFalse(ProfileValidation.optionalWeightOk("8"))
    }
}
