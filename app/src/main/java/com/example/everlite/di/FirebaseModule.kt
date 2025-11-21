package com.example.everlite.di

import com.example.everlite.data.NoteRepository
import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.TaskRepository
import com.example.everlite.data.OrganizationRepository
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
abstract class FirebaseModule {
    
    @Binds
    @Singleton
    @FirebaseRepository
    abstract fun bindFirebaseNoteRepository(
        firebaseNoteRepository: FirebaseNoteRepository
    ): NoteRepository
    
    @Binds
    @Singleton
    @FirebaseRepository
    abstract fun bindFirebaseNotebookRepository(
        firebaseNotebookRepository: FirebaseNotebookRepository
    ): NotebookRepository
    
    @Binds
    @Singleton
    @FirebaseRepository
    abstract fun bindFirebaseTaskRepository(
        firebaseTaskRepository: FirebaseTaskRepository
    ): TaskRepository
    
    @Binds
    @Singleton
    @FirebaseRepository
    abstract fun bindFirebaseOrganizationRepository(
        firebaseOrganizationRepository: FirebaseOrganizationRepository
    ): OrganizationRepository
}
