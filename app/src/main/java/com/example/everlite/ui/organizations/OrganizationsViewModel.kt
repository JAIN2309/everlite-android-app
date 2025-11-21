package com.example.everlite.ui.organizations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.OrganizationRepository
import com.example.everlite.data.model.Organization
import com.example.everlite.utils.PdfManager
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

data class OrganizationsUiState(
    val organizations: List<Organization> = emptyList(),
    val filteredOrganizations: List<Organization> = emptyList(),
    val currentSearchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null // ✅ Required for PDF toast
)

@HiltViewModel
class OrganizationsViewModel @Inject constructor(
    private val organizationRepository: OrganizationRepository,
    private val pdfManager: PdfManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(OrganizationsUiState())
    val uiState: StateFlow<OrganizationsUiState> = _uiState.asStateFlow()
    private var allOrganizations = emptyList<Organization>()

    init { loadAllOrganizations() }

    // ... (Existing loading/searching logic) ...

    private fun loadAllOrganizations() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                organizationRepository.getAllOrganizations().collectLatest { organizations ->
                    allOrganizations = organizations
                    val isFirstLoad = _uiState.value.isLoading
                    _uiState.update { state ->
                        state.copy(
                            organizations = organizations,
                            filteredOrganizations = if (state.currentSearchQuery.isNotBlank()) {
                                filterOrganizations(organizations, state.currentSearchQuery)
                            } else {
                                organizations
                            },
                            isLoading = false,
                            error = null,
                            isRefreshing = !isFirstLoad
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun searchOrganizations(query: String) {
        _uiState.update { it.copy(filteredOrganizations = filterOrganizations(allOrganizations, query), currentSearchQuery = query) }
    }

    private fun filterOrganizations(organizations: List<Organization>, query: String): List<Organization> {
        if (query.isBlank()) return organizations
        val lowercaseQuery = query.lowercase()
        return organizations.filter {
            it.name.lowercase().contains(lowercaseQuery) || it.description.lowercase().contains(lowercaseQuery)
        }
    }

    suspend fun deleteOrganization(organization: Organization) {
        try {
            organizationRepository.deleteOrganization(organization)
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.message) }
        }
    }

    fun clearError() { _uiState.update { it.copy(error = null) } }
    fun clearSuccessMessage() { _uiState.update { it.copy(successMessage = null) } }

    // ✅ Download Organization PDF
    fun downloadOrganizationPdf(org: Organization) {
        viewModelScope.launch {
            try {
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")
                val safeTitle = org.name.ifBlank { "Untitled_Org" }.replace(" ", "_")
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "${safeUserName}_${safeTitle}_${timestamp}.pdf"

                val pdfContent = """
                    Type: ${org.organizationType?.uppercase() ?: "PUBLIC"}
                    Members: ${org.memberCount ?: 0}
                    
                    Description:
                    ${org.description}
                """.trimIndent()

                val success = pdfManager.createAndSavePdf(fileName, org.name, pdfContent, "Organization Profile")

                if (success) {
                    _uiState.update { it.copy(successMessage = "📄 Saved: $fileName") }
                } else {
                    _uiState.update { it.copy(error = "Failed to generate PDF") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Export Error: ${e.message}") }
            }
        }
    }

    // Required empty CRUD helpers if referenced by Fragment
    suspend fun addNewOrganization(organization: Organization): Long { return 0L }
    suspend fun updateOrganization(organization: Organization) {}
}