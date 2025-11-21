package com.example.everlite.data

import com.example.everlite.data.model.Organization
import kotlinx.coroutines.flow.Flow

/**
 * Defines a "contract" for an Organization data source.
 *
 * This 'interface' is the core of the **Repository Pattern**. It lists
 * all the data operations that the app can perform related to 'Organizations'
 * (e.g., get all, insert, delete).
 *
 * It does *not* know *how* these operations are done. The "how" is defined
 * in the classes that 'implement' this interface, such as:
 * - 'FirebaseOrganizationRepository' (handles the "how" for Firebase)
 * - 'RoomOrganizationRepository' (handles the "how" for the local database)
 *
 * The ViewModel will ask for an 'OrganizationRepository', and Hilt will
 * provide one of these implementations.
 */
interface OrganizationRepository {

    /**
     * Gets a real-time, observable list of all organizations.
     *
     * This function returns a [Flow]. A 'Flow' is a modern Kotlin feature
     * that "emits" data over time. The UI can "collect" this Flow
     * and will automatically receive a new list of organizations whenever
     * the underlying data (in Firebase or Room) changes.
     *
     * This is perfect for showing a live, up-to-date list.
     */
    fun getAllOrganizations(): Flow<List<Organization>>

    /**
     * Gets a *single* organization by its ID.
     *
     * This is a 'suspend' function (not a Flow) because it's a one-shot
     * operation. The UI calls it, it "suspends" (pauses) while fetching
     * the data, and then it returns the 'Organization' (or 'null' if not found)
     * just one time.
     */
    suspend fun getOrganizationById(id: Long): Organization?

    /**
     * Performs a one-shot search for organizations matching a query.
     * Like 'getOrganizationById', this is a 'suspend' function
     * that returns a 'List' once.
     */
    suspend fun searchOrganizations(query: String): List<Organization>

    /**
     * Inserts a new organization into the data source.
     *
     * @param organization The 'Organization' object to be saved.
     * @return The unique ID (Long) of the newly created organization.
     */
    suspend fun insertOrganization(organization: Organization): Long

    /**
     * Updates an existing organization in the data source.
     *
     * @param organization The 'Organization' object with its updated information.
     */
    suspend fun updateOrganization(organization: Organization)

    /**
     * Deletes a specific organization from the data source.
     *
     * @param organization The 'Organization' object to be deleted.
     */
    suspend fun deleteOrganization(organization: Organization)

    /**
     * Deletes ALL organizations from the data source.
     * This is a destructive operation.
     */
    suspend fun deleteAllOrganizations()
}