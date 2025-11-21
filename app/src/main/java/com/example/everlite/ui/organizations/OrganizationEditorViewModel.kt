package com.example.everlite.ui.organizations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.OrganizationRepository
import com.example.everlite.data.model.Organization
import com.example.everlite.utils.PdfManager // ✅ Import PdfManager
import com.google.firebase.auth.FirebaseAuth // ✅ Import FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R
import java.text.SimpleDateFormat
import java.util.*

/**
 * Defines all possible states for the [OrganizationEditorFragment] UI.
 */
sealed class OrganizationEditorUiState {
    data object Loading : OrganizationEditorUiState()

    data class Loaded(
        val id: Long,
        val name: String,
        val description: String,
        val memberCount: Int,
        val organizationType: String,
        val isNewOrganization: Boolean,
        val createdAt: Long?,
        val updatedAt: Long?
    ) : OrganizationEditorUiState()

    data class Saved(val message: String) : OrganizationEditorUiState()
    data class Deleted(val message: String) : OrganizationEditorUiState()
    data class Error(val message: String) : OrganizationEditorUiState()

    // ✅ Added Missing State
    data class PdfExported(val message: String) : OrganizationEditorUiState()
}

@HiltViewModel
class OrganizationEditorViewModel @Inject constructor(
    private val organizationRepository: OrganizationRepository,
    private val pdfManager: PdfManager, // ✅ Added PdfManager Injection
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<OrganizationEditorUiState>(OrganizationEditorUiState.Loading)
    val uiState: StateFlow<OrganizationEditorUiState> = _uiState.asStateFlow()
    private var currentOrganization: Organization? = null
    private val ORG_TYPE_PUBLIC = "public"
    private val ORG_TYPE_PRIVATE = "private"

    fun loadOrganization(organizationId: Long) {
        viewModelScope.launch {
            _uiState.value = OrganizationEditorUiState.Loading
            try {
                val organization = organizationRepository.getOrganizationById(organizationId)
                currentOrganization = organization
                _uiState.value = if (organization != null) {
                    OrganizationEditorUiState.Loaded(
                        id = organization.id,
                        name = organization.name,
                        description = organization.description,
                        memberCount = organization.memberCount ?: 0,
                        organizationType = organization.organizationType ?: ORG_TYPE_PUBLIC,
                        isNewOrganization = false,
                        createdAt = organization.createdAt,
                        updatedAt = organization.updatedAt
                    )
                } else {
                    OrganizationEditorUiState.Error("Organization not found")
                }
            } catch (e: Exception) {
                _uiState.value = OrganizationEditorUiState.Error(e.message ?: "Failed to load organization")
            }
        }
    }

    fun createNewOrganization() {
        currentOrganization = null
        _uiState.value = OrganizationEditorUiState.Loaded(
            id = 0, name = "", description = "", memberCount = 0, organizationType = ORG_TYPE_PUBLIC,
            isNewOrganization = true, createdAt = null, updatedAt = null
        )
    }

    suspend fun saveOrganization(
        name: String, description: String, memberCount: Int, organizationType: String
    ): Boolean {
        return try {
            val now = System.currentTimeMillis()
            val organization = currentOrganization?.copy(
                name = name, description = description, memberCount = memberCount,
                organizationType = organizationType, updatedAt = now
            ) ?: Organization(
                name = name, description = description, memberCount = memberCount,
                organizationType = organizationType, createdAt = now, updatedAt = now
            )

            if (currentOrganization == null) {
                organizationRepository.insertOrganization(organization)
                _uiState.value = OrganizationEditorUiState.Saved("🎉 Hurray! Organization created successfully")
            } else {
                organizationRepository.updateOrganization(organization)
                _uiState.value = OrganizationEditorUiState.Saved("✨ Perfect! Organization updated successfully")
            }
            true
        } catch (e: Exception) {
            _uiState.value = OrganizationEditorUiState.Error(e.message ?: "Failed to save organization")
            false
        }
    }

    suspend fun deleteOrganization(): Boolean {
        return try {
            currentOrganization?.let { organizationRepository.deleteOrganization(it) }
            _uiState.value = OrganizationEditorUiState.Deleted("🗑️ Organization deleted successfully")
            true
        } catch (e: Exception) {
            _uiState.value = OrganizationEditorUiState.Error(e.message ?: "Failed to delete organization")
            false
        }
    }

    // ✅ Added Missing Function
    fun downloadOrganizationAsPdf(name: String, description: String, memberCount: Int, type: String) {
        viewModelScope.launch {
            try {
                // 1. Generate Filename
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")
                val safeTitle = if (name.isBlank()) "Untitled_Org" else name.replace(" ", "_")
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "${safeUserName}_${safeTitle}_${timestamp}.pdf"

                // 2. Format Content
                val pdfContent = """
                    Type: ${type.uppercase()}
                    Members: $memberCount
                    
                    Description:
                    $description
                """.trimIndent()

                // 3. Create PDF
                val success = pdfManager.createAndSavePdf(fileName, name, pdfContent, "Organization Profile")

                // 4. Update UI
                if (success) {
                    _uiState.value = OrganizationEditorUiState.PdfExported("📄 Organization saved to Downloads: $fileName")
                } else {
                    _uiState.value = OrganizationEditorUiState.Error("Failed to generate PDF")
                }
            } catch (e: Exception) {
                _uiState.value = OrganizationEditorUiState.Error("Export Error: ${e.message}")
            }
        }
    }
}