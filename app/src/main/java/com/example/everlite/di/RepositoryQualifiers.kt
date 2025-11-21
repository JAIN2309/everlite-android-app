package com.example.everlite.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RoomRepository

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FirebaseRepository
