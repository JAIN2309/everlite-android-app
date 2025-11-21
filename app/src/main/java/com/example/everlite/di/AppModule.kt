package com.example.everlite.di

import com.example.everlite.data.NoteRepository
import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.TaskRepository
import com.example.everlite.data.OrganizationRepository
import com.example.everlite.data.room.RoomNoteRepository
import com.example.everlite.data.room.RoomNotebookRepository
import com.example.everlite.data.room.RoomTaskRepository
import com.example.everlite.data.room.RoomOrganizationRepository
import com.example.everlite.data.firebase.FirebaseNoteRepository
import com.example.everlite.data.firebase.FirebaseNotebookRepository
import com.example.everlite.data.firebase.FirebaseTaskRepository
import com.example.everlite.data.firebase.FirebaseOrganizationRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    
    @Binds
    @Singleton
    @RoomRepository
    abstract fun bindRoomNoteRepository(
        repo: RoomNoteRepository
    ): NoteRepository
    
    // Default binding (points to Firebase implementation)
    @Binds
    @Singleton
    abstract fun bindNoteRepository(
        firebaseNoteRepository: FirebaseNoteRepository
    ): NoteRepository

    @Binds
    @Singleton
    @RoomRepository
    abstract fun bindRoomNotebookRepository(
        repo: RoomNotebookRepository
    ): NotebookRepository
    
    // Default binding for notebooks (points to Firebase implementation)
    @Binds
    @Singleton
    abstract fun bindNotebookRepository(
        firebaseNotebookRepository: FirebaseNotebookRepository
    ): NotebookRepository

    @Binds
    @Singleton
    @RoomRepository
    abstract fun bindRoomTaskRepository(
        repo: RoomTaskRepository
    ): TaskRepository
    
    // Default binding for tasks (points to Firebase implementation)
    @Binds
    @Singleton
    abstract fun bindTaskRepository(
        firebaseTaskRepository: FirebaseTaskRepository
    ): TaskRepository

    @Binds
    @Singleton
    @RoomRepository
    abstract fun bindRoomOrganizationRepository(
        repo: RoomOrganizationRepository
    ): OrganizationRepository
    
    // Default binding for organizations (points to Firebase implementation)
    @Binds
    @Singleton
    abstract fun bindOrganizationRepository(
        firebaseOrganizationRepository: FirebaseOrganizationRepository
    ): OrganizationRepository
}
