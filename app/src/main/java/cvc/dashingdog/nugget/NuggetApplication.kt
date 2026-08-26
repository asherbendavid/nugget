package cvc.dashingdog.nugget

import android.app.Application
import androidx.datastore.preferences.preferencesDataStore
import cvc.dashingdog.nugget.data.NuggetDataStore
import cvc.dashingdog.nugget.data.NuggetRepository
import cvc.dashingdog.nugget.logic.SystemDateProvider

/**
 * Property delegate ensures exactly one DataStore<Preferences> instance
 * exists for this file for the lifetime of the process — this is the
 * standard/idiomatic way to avoid the "multiple DataStores active for the
 * same file" crash we hit in NuggetRepositoryTest (there, the test had to
 * construct DataStore manually and manage its scope; here, the delegate
 * handles that for us automatically).
 */
private val android.content.Context.dataStore by preferencesDataStore(name = "nugget_state")

class NuggetApplication : Application() {

    lateinit var repository: NuggetRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = NuggetRepository(
            dataStore = NuggetDataStore(dataStore),
            dateProvider = SystemDateProvider()
        )
    }
}