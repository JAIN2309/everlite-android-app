package com.example.everlite.ui.organizations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.OrganizationRepository
import com.example.everlite.data.model.Organization
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R

/**
 * Defines all possible states for the [OrganizationEditorFragment] UI.
 *
 * Using a 'sealed class' is a best practice for state management in MVVM.
 * It makes the state *explicit* and *type-safe*. The 'when' block
 * in the Fragment can be forced by the compiler to handle *every single one*
 * of these states, preventing bugs.
 */
sealed class OrganizationEditorUiState {

    /**
     * The "waiting" state. The UI should show a loading indicator.
     * We use 'data object' for states that don't hold any data.
     */
    data object Loading : OrganizationEditorUiState()

    /**
     * The "main" state. Data is loaded and ready for the user to view/edit.
     * This 'data class' holds all the data the UI needs to display,
     * including the new 'memberCount' and 'organizationType' fields.
     */
    data class Loaded(
        val id: Long,
        val name: String,
        val description: String,
        val memberCount: Int,   // The number of members
        val organizationType: String, // "public" or "private"
        val isNewOrganization: Boolean, // Flag to tell the UI if this is "Create" or "Edit" mode
        val createdAt: Long?,   // The original creation timestamp
        val updatedAt: Long?    // The last-updated timestamp
    ) : OrganizationEditorUiState()

    /**
     * A "transient" (temporary) state. Emitted *after* a successful save.
     * The UI should react to this by showing a 'Snackbar' and navigating back.
     */
    data class Saved(val message: String) : OrganizationEditorUiState()

    /**
     * A "transient" state. Emitted *after* a successful delete.
     * The UI should react by showing a 'Snackbar' and navigating back.
     */
    data class Deleted(val message: String) : OrganizationEditorUiState()

    /**
     * An "error" state. The UI should show this 'message' in a 'Snackbar' or dialog.
     */
    data class Error(val message: String) : OrganizationEditorUiState()
}

/**
 * The [ViewModel] for the [OrganizationEditorFragment].
 *
 * This class holds and manages all the "business logic" and "state"
 * for the editor screen. It is responsible for:
 * 1. Loading the organization to be edited.
 * 2. Setting up the state for a new organization.
 * 3. Saving changes (either updating or inserting).
 * 4. Deleting the organization.
 *
 * It communicates with the Fragment (the "View") via [uiState].
 */
// '@HiltViewModel' tells Hilt that this is a ViewModel and that Hilt
// should be responsible for creating it and providing its dependencies.
@HiltViewModel
// '@Inject constructor()' tells Hilt *how* to create this ViewModel.
// Hilt will automatically find and "inject" (provide) the 'OrganizationRepository'
// and the 'ApplicationContext'.
class OrganizationEditorViewModel @Inject constructor(
    private val organizationRepository: OrganizationRepository, // The data layer (Firebase, Room, etc.)
    @ApplicationContext private val context: Context // Used for getting string resources
) : ViewModel() {

    // --- UI State Flow ---

    // '_uiState' is the *private*, *mutable* state.
    // Only the ViewModel can change this value.
    // It starts in the 'Loading' state by default.
    private val _uiState = MutableStateFlow<OrganizationEditorUiState>(OrganizationEditorUiState.Loading)

    // 'uiState' is the *public*, *read-only* state (it's a 'StateFlow', not 'Mutable').
    // The Fragment 'collects' (observes) this flow to get UI updates.
    // This is the "single source of truth" for the editor's UI.
    val uiState: StateFlow<OrganizationEditorUiState> = _uiState.asStateFlow()

    // --- Internal State ---

    // This holds the *original* organization that was loaded.
    // We use this to know if we are in "Edit Mode" (not null) or
    // "Create Mode" (null), and to get the original 'id' for updating.
    private var currentOrganization: Organization? = null

    // Constants for organization type (good practice to avoid "magic strings")
    private val ORG_TYPE_PUBLIC = "public"
    private val ORG_TYPE_PRIVATE = "private"

    /**
     * Loads an existing organization from the repository.
     * This is called by the Fragment in "Edit Mode".
     */
    fun loadOrganization(organizationId: Long) {
        // Launch a new coroutine in the 'viewModelScope'.
        // This scope is 'lifecycle-aware' and will be automatically
        // cancelled if the ViewModel is destroyed, preventing leaks.
        viewModelScope.launch {

            // 1. Emit the 'Loading' state to the UI (e.g., show a progress bar)
            _uiState.value = OrganizationEditorUiState.Loading

            // 2. Use a 'try/catch' block for safe error handling.
            try {
                // 'organizationRepository.getOrganizationById(organizationId)' is a 'suspend'
                // function. The coroutine will "pause" here until the
                // repository returns with the data (e.g., from Firebase).
                val organization = organizationRepository.getOrganizationById(organizationId)

                // 3. Store the loaded organization internally.
                currentOrganization = organization

                // 4. Emit the 'Loaded' or 'Error' state based on the result.
                _uiState.value = if (organization != null) {
                    // --- Success ---
                    // Emit the 'Loaded' state with the organization's data.
                    OrganizationEditorUiState.Loaded(
                        id = organization.id,
                        name = organization.name,
                        description = organization.description,
                        // Safely handle nullable data from Firebase
                        // The '?:' (elvis operator) provides a default value.
                        memberCount = organization.memberCount ?: 0,
                        organizationType = organization.organizationType ?: ORG_TYPE_PUBLIC,
                        isNewOrganization = false, // It's not new, we just loaded it.
                        createdAt = organization.createdAt,
                        updatedAt = organization.updatedAt
                    )
                } else {
                    // --- Not Found ---
                    // Emit an 'Error' state if the ID was valid but no org was found.
                    OrganizationEditorUiState.Error("Organization not found")
                }
            } catch (e: Exception) {
                // --- Failure ---
                // Emit an 'Error' state if the 'try' block crashed (e.g., no internet).
                _uiState.value = OrganizationEditorUiState.Error(e.message ?: "Failed to load organization")
            }
        }
    }

    /**
     * Sets the UI state to "Create Mode".
     * This is called by the Fragment when 'organizationId' is 0.
     */
    fun createNewOrganization() {
        // Set the internal state to 'null' to signify "new".
        currentOrganization = null

        // Emit a 'Loaded' state with all the default/empty values.
        _uiState.value = OrganizationEditorUiState.Loaded(
            id = 0, // ID is 0 because it doesn't exist yet
            name = "",
            description = "",
            memberCount = 0, // Default for new org
            organizationType = ORG_TYPE_PUBLIC, // Default for new org
            isNewOrganization = true, // Set the "new" flag to true
            createdAt = null,
            updatedAt = null
        )
    }

    /**
     * Saves the organization (either as a new one or an update).
     * This is a 'suspend' function because the repository calls are.
     *
     * @param name The org title from the 'EditText'.
     * @param description The org description from the 'EditText'.
     * @param memberCount The member count from the 'EditText'.
     * @param organizationType The type from the 'RadioGroup'.
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun saveOrganization(
        name: String,
        description: String,
        memberCount: Int, // ADDED
        organizationType: String // ADDED
    ): Boolean {
        // Use 'try/catch' to handle any potential errors from the repository.
        return try {
            val now = System.currentTimeMillis()

            // --- This is the key "Create vs. Update" logic ---
            //
            // 'currentOrganization?.copy(...)'
            // If 'currentOrganization' is NOT null (Edit Mode),
            // create a *copy* of it, but with the new values.
            //
            // '?: Organization(...)'
            // If 'currentOrganization' IS null (Create Mode),
            // create a brand new 'Organization' object.
            val organization = currentOrganization?.copy(
                name = name,
                description = description,
                memberCount = memberCount, // Set the new field
                organizationType = organizationType, // Set the new field
                updatedAt = now
            ) ?: Organization(
                // Note: 'id' will be set by the *repository*
                name = name,
                description = description,
                memberCount = memberCount, // Set the new field
                organizationType = organizationType, // Set the new field
                createdAt = now,
                updatedAt = now
            )


            val isNewOrganization = currentOrganization == null

            if (isNewOrganization) {
                // --- Create Path ---
                organizationRepository.insertOrganization(organization)
                // Emit the 'Saved' state with a "created" message
                _uiState.value = OrganizationEditorUiState.Saved("🎉 Hurray! Organization created successfully")
            } else {
                // --- Update Path ---
                organizationRepository.updateOrganization(organization)
                // Emit the 'Saved' state with an "updated" message
                _uiState.value = OrganizationEditorUiState.Saved("✨ Perfect! Organization updated successfully")
            }

            true // Return 'true' for success
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = OrganizationEditorUiState.Error(e.message ?: "Failed to save organization")
            false // Return 'false' for failure
        }
    }

    /**
     * Deletes the current organization from the repository.
     *
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun deleteOrganization(): Boolean {
        // Use 'try/catch' to handle any potential errors from the repository.
        return try {
            val organizationToDelete = currentOrganization

            if (organizationToDelete != null) {
                // --- Delete Path ---
                // Only attempt to delete if we are in "Edit Mode"
                // and have a 'currentOrganization' to delete.
                organizationRepository.deleteOrganization(organizationToDelete)

                // Emit the 'Deleted' state.
                _uiState.value = OrganizationEditorUiState.Deleted("🗑️ Organization deleted successfully")
                true // Return 'true' for success
            } else {
                // --- No-Op Path ---
                // We were in "Create Mode" (no org to delete).
                // This is technically a "success" (nothing failed).
                true
            }
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = OrganizationEditorUiState.Error(e.message ?: "Failed to delete organization")
            false
        }
    }
}