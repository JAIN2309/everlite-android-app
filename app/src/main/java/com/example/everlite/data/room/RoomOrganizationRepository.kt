package com.example.everlite.data.room

import com.example.everlite.data.OrganizationRepository
import com.example.everlite.data.local.OrganizationDao
import com.example.everlite.data.local.OrganizationEntity
import com.example.everlite.data.model.Organization
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * A Room-database-backed implementation of the [OrganizationRepository].
 *
 * This class handles all data operations for 'Organizations' that interact
 * with the local device database (SQLite via Room).
 *
 * Its most important job is to act as a "translator" between the
 * 'Organization' data model (used by the UI/ViewModels) and the
 * 'OrganizationEntity' (used by the Room database).
 */
// '@Inject constructor()' tells Hilt (our dependency injector) how to create
// this class. Hilt will see that it needs an 'OrganizationDao' and will
// provide the one we defined in our RoomDatabase/Hilt module.
class RoomOrganizationRepository @Inject constructor(
    private val dao: OrganizationDao // The Data Access Object for the organizations table
) : OrganizationRepository { // Implements the *same* interface as the Firebase one

    // --- Data Mapping Functions ---
    // These private functions translate between the app's "Model"
    // and the database's "Entity". This is a powerful pattern
    // because it means your database schema can be different from
    // what your UI expects, and this class handles the difference.

    /**
     * A private extension function to convert a [OrganizationEntity] (from the database)
     * into a [Organization] (for the app).
     */
    private fun OrganizationEntity.toModel() = Organization(
        id = id,
        name = name,
        description = description,
        memberCount = memberCount, // This is OK (Entity's Int fits Model's Int?)

        // --- This is a key translation ---
        // The database stores 'isPrivate' as a Boolean (true/false),
        // but the app model (and Firebase) stores it as a String ("public"/"private").
        // This function translates the Boolean into the correct String.
        organizationType = if (isPrivate) "private" else "public", // <-- FIX 1

        // This is a default value.
        // If your OrganizationEntity *does* have createdAt/updatedAt fields,
        // you should map them here to get the real values, like this:
        // createdAt = this.createdAt,
        // updatedAt = this.updatedAt
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis()
    )

    /**
     * A private extension function to convert a [Organization] (from the app)
     * into a [OrganizationEntity] (to be saved in the database).
     */
    private fun Organization.toEntity() = OrganizationEntity(
        id = id,
        name = name,
        description = description,

        // --- This is a key safety check ---
        // The app model's 'memberCount' is nullable (Int?), but the
        // database entity's 'memberCount' is likely a non-null 'Int'.
        // The '?: 0' (elvis operator) provides a safe default value.
        memberCount = memberCount ?: 0, // <-- FIX 2 (Handle nullable Int?)

        // --- This is the reverse translation ---
        // We convert the app's 'organizationType' String (which could be null)
        // back into the database's strict 'isPrivate' Boolean.
        isPrivate = (organizationType == "private") // <-- FIX 3 (Convert String? to Boolean)
    )

    // --- Repository Interface Implementation ---

    /**
     * Gets a *real-time, observable* list of all organizations.
     *
     * This is the ideal way to use Room with modern Android architecture.
     * 1. 'dao.getAll()' returns a 'Flow<List<OrganizationEntity>>'. This Flow
     * automatically emits a new list whenever the table changes.
     * 2. '.map { list -> ... }' intercepts this emission and translates the
     * 'List<OrganizationEntity>' into a 'List<Organization>'.
     *
     * The ViewModel can 'collect' this Flow and get effortless, automatic
     * UI updates from the local database.
     */
    override fun getAllOrganizations(): Flow<List<Organization>> {
        return dao.getAll().map { list -> list.map { it.toModel() } }
    }

    /**
     * Gets a single organization by its ID from the Room database.
     * This is a 'suspend' function for a one-shot (non-real-time) operation.
     */
    override suspend fun getOrganizationById(id: Long): Organization? {
        // 1. Get the Entity from the DAO (it's nullable, in case not found)
        // 2. Use the safe-call '?' to only call '.toModel()' if it's not null.
        return dao.getById(id)?.toModel()
    }

    /**
     * Searches the Room database for organizations matching the query.
     */
    override suspend fun searchOrganizations(query: String): List<Organization> {
        // 1. The DAO performs the SQL "LIKE" query.
        // 2. We map the resulting list of Entities to a list of Models.
        return dao.search(query).map { it.toModel() }
    }

    /**
     * Inserts a new organization into the Room database.
     */
    override suspend fun insertOrganization(organization: Organization): Long {
        // 1. Convert the app 'Organization' model into a 'OrganizationEntity'.
        // 2. Pass the entity to the DAO to be inserted.
        return dao.insert(organization.toEntity())
    }

    /**
     * Updates an existing organization in the Room database.
     */
    override suspend fun updateOrganization(organization: Organization) {
        // 1. Convert the app 'Organization' model into a 'OrganizationEntity'.
        // 2. Pass the entity to the DAO to be updated.
        dao.update(organization.toEntity())
    }

    /**
     * Deletes an organization from the Room database using its ID.
     */
    override suspend fun deleteOrganization(organization: Organization) {
        // The DAO is designed to delete by ID, so we just pass the ID.
        dao.deleteById(organization.id)
    }

    /**
     * Deletes ALL organizations from the Room database.
     * This requires 'dao.deleteAll()' to be implemented in your OrganizationDao.
     */
    override suspend fun deleteAllOrganizations() {
        // Implementation depends on DAO having deleteAll method
        // e.g., 'dao.deleteAll()'
    }
}