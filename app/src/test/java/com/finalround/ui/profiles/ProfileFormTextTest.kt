package com.finalround.ui.profiles

import com.finalround.domain.CategoryError
import com.finalround.domain.CountError
import com.finalround.domain.NameError
import com.finalround.domain.ProfileValidationResult
import com.finalround.domain.RoundCountError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileFormTextTest {

    private val valid = ProfileValidationResult(null, null, emptyMap(), null)

    @Test
    fun firstInvalidField_followsOnScreenOrder() {
        val all = ProfileValidationResult(
            nameError = NameError.EMPTY,
            categoryCountError = null,
            categoryErrors = mapOf(3 to CategoryError.DUPLICATE, 1 to CategoryError.EMPTY),
            roundCountError = RoundCountError.MISSING,
        )
        assertEquals(ProfileFormField.Name, ProfileFormText.firstInvalidField(all))
        assertEquals(
            ProfileFormField.Category(1),
            ProfileFormText.firstInvalidField(all.copy(nameError = null)),
        )
        assertEquals(
            ProfileFormField.RoundCount,
            ProfileFormText.firstInvalidField(all.copy(nameError = null, categoryErrors = emptyMap())),
        )
        assertNull(ProfileFormText.firstInvalidField(valid))
    }

    @Test
    fun firstInvalidField_noCategoriesTargetsAddButton() {
        val errors = valid.copy(categoryCountError = CountError.TOO_FEW)
        assertEquals(ProfileFormField.AddCategory, ProfileFormText.firstInvalidField(errors))
    }

    @Test
    fun errorAnnouncement_countsErrors() {
        assertEquals("Fix 1 error to save", ProfileFormText.errorAnnouncement(1))
        assertEquals("Fix 3 errors to save", ProfileFormText.errorAnnouncement(3))
    }

    @Test
    fun reorderLabels_nameTheCategory() {
        assertEquals("Move Green Card points up", ProfileFormText.moveUp("Green Card points"))
        assertEquals("Move Green Card points down", ProfileFormText.moveDown("Green Card points"))
        assertEquals("category 2", ProfileFormText.categorySpokenName(1, "   "))
        assertEquals("Wonders", ProfileFormText.categorySpokenName(0, " Wonders "))
    }
}
