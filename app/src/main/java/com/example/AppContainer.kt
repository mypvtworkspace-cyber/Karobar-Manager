package com.example

import android.content.Context
import com.example.data.ai.FirebaseAiAdvisorRepository
import com.example.data.local.KarobarDatabase
import com.example.data.local.PreferencesDataStoreRepository
import com.example.data.repository.BusinessFirestoreRepository
import com.example.data.repository.MarketplaceAndOwnerRepository
import com.example.data.repository.OperationsSyncRepository
import com.example.domain.repository.BusinessRepository
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OperationsRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.SupportRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: KarobarDatabase by lazy { KarobarDatabase.getInstance(appContext) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesDataStoreRepository(appContext) }

    val firestore: FirebaseFirestore by lazy {
        val dbId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }

    val auth: FirebaseAuth by lazy { Firebase.auth }

    val businessRepository: BusinessRepository by lazy {
        BusinessFirestoreRepository(
            db = firestore,
            auth = auth,
            dao = database.karobarDao(),
            appContext = appContext
        )
    }

    val operationsRepository: OperationsRepository by lazy {
        OperationsSyncRepository(
            dao = database.karobarDao(),
            db = firestore,
            prefsRepo = preferencesRepository,
            auth = auth,
            appContext = appContext
        )
    }

    private val marketplaceAndOwnerImpl: MarketplaceAndOwnerRepository by lazy {
        MarketplaceAndOwnerRepository(
            db = firestore,
            dao = database.karobarDao(),
            auth = auth,
            appContext = appContext
        )
    }

    val marketplaceRepository: MarketplaceRepository get() = marketplaceAndOwnerImpl
    val supportRepository: SupportRepository get() = marketplaceAndOwnerImpl
    val ownerAdminRepository: OwnerAdminRepository get() = marketplaceAndOwnerImpl

    val aiAdvisorRepository: FirebaseAiAdvisorRepository by lazy {
        FirebaseAiAdvisorRepository()
    }

    fun warmUpStorageInBackground() {
        // Accessing database and preferences triggers SQLite/DataStore open off the main thread when called on IO.
        database.openHelper
        preferencesRepository
    }

    companion object {
        @Volatile
        private var SHARED: AppContainer? = null

        fun shared(context: Context): AppContainer =
            SHARED ?: synchronized(this) {
                SHARED ?: AppContainer(context.applicationContext).also { SHARED = it }
            }
    }
}
