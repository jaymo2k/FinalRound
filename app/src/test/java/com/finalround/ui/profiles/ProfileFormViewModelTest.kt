package com.finalround.ui.profiles

import androidx.lifecycle.SavedStateHandle
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileDraft
import com.finalround.domain.ProfileDraftMapper
import com.finalround.domain.ProfileValidator
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.WinRule
import com.finalround.fakes.FakeProfileRepository
import com.finalround.ui.common.UiEvent
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileFormViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val wingspan = GameProfile(
        id = null,
        name = "Wingspan",
        categories = listOf(ScoringCategory(CategoryId(0), "Birds"), ScoringCategory(CategoryId(0), "Eggs")),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 4,
    )

    private fun vm(repo: FakeProfileRepository, profileId: Long? = null, draft: ProfileDraft? = null) =
        ProfileFormViewModel(SavedStateHandle(ProfileFormViewModel.initialState(profileId, draft)), repo)

    @Test
    fun invalidDraftExposesAllErrorsAndDoesNotSave() = runTest {
        val repo = FakeProfileRepository()
        val draft = ProfileDraft(" ", listOf("A", "a ", ""), RoundMode.ROUND_BASED, "21")
        val vm = vm(repo, draft = draft)

        vm.onSave()

        repo.saveCalls.shouldBeEmpty()
        val state = vm.uiState.value
        state.errors shouldBe ProfileValidator.validate(draft)
        // name + 3 category errors (2 duplicates, 1 empty) + round count
        state.errorCount shouldBe 5
    }

    @Test
    fun validCreateSavesTrimmedProfileAndRequestsClose() = runTest {
        val repo = FakeProfileRepository()
        val vm = vm(repo)
        vm.onNameChange("  Azul ")
        vm.onCategoryNameChange(0, "Tiles")
        vm.onAddCategory()
        vm.onCategoryNameChange(1, "Bonus")
        vm.onMoveCategoryUp(1)

        vm.onSave()

        repo.saveCalls shouldHaveSize 1
        val saved = repo.saveCalls.single()
        saved.id shouldBe null
        saved.name shouldBe "Azul"
        saved.categories.map { it.name } shouldContainExactly listOf("Bonus", "Tiles")
        saved.roundCount shouldBe null
        vm.closeRequests.first() shouldBe repo.profiles.keys.single()
    }

    @Test
    fun editPreFillsAndReplacesExistingProfile() = runTest {
        val repo = FakeProfileRepository()
        val stored = repo.seed(wingspan)
        val vm = vm(repo, profileId = stored.id!!.value)

        vm.uiState.value.draft shouldBe ProfileDraftMapper.toDraft(stored)
        vm.uiState.value.isEditing shouldBe true

        vm.onMoveCategoryDown(0)
        vm.onRoundModeChange(RoundMode.SINGLE_TALLY)
        vm.onSave()

        val saved = repo.saveCalls.single()
        saved.id shouldBe stored.id
        saved.categories.map { it.name } shouldContainExactly listOf("Eggs", "Birds")
        saved.roundMode shouldBe RoundMode.SINGLE_TALLY
        saved.roundCount shouldBe null
    }

    @Test
    fun repositoryFailureEmitsSaveFailedAndRetryResends() = runTest {
        val repo = FakeProfileRepository().apply { failWrites = true }
        val vm = vm(repo, draft = ProfileDraftMapper.toDraft(wingspan))

        vm.onSave()

        val event = vm.events.first().shouldBeInstanceOf<UiEvent.SaveFailed>()
        vm.uiState.value.isSaving shouldBe false
        repo.failWrites = false
        event.retry()
        repo.saveCalls shouldHaveSize 2
        repo.profiles.size shouldBe 1
    }

    @Test
    fun draftSurvivesRecreationFromSavedState() = runTest {
        val repo = FakeProfileRepository()
        val handle = SavedStateHandle()
        ProfileFormViewModel(handle, repo).apply {
            onNameChange("Root")
            onRoundModeChange(RoundMode.ROUND_BASED)
            onRoundCountChange("3")
            onWinRuleChange(WinRule.LOWEST_WINS)
        }

        val restored = ProfileFormViewModel(handle, repo).uiState.value.draft

        restored shouldBe ProfileDraft("Root", listOf(""), RoundMode.ROUND_BASED, "3", WinRule.LOWEST_WINS)
    }

    @Test
    fun winRuleDefaultsToHighest_andIsSavedAndPreFilled() = runTest {
        val repo = FakeProfileRepository()
        val create = vm(repo)
        create.uiState.value.draft.winRule shouldBe WinRule.HIGHEST_WINS
        create.onNameChange("Golf")
        create.onCategoryNameChange(0, "Strokes")
        create.onWinRuleChange(WinRule.LOWEST_WINS)
        create.onSave()

        val saved = repo.saveCalls.single()
        saved.winRule shouldBe WinRule.LOWEST_WINS

        // Editing pre-fills the stored rule, and switching it back is saved too.
        val edit = vm(repo, profileId = repo.profiles.keys.single().value)
        edit.uiState.value.draft.winRule shouldBe WinRule.LOWEST_WINS
        edit.onWinRuleChange(WinRule.HIGHEST_WINS)
        edit.onSave()
        repo.saveCalls.last().winRule shouldBe WinRule.HIGHEST_WINS
    }
}
