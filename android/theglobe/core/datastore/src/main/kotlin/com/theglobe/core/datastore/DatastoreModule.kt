package com.theglobe.core.datastore

import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val datastoreModule = module {
    single<SecretVault> { AndroidKeystoreSecretVault(androidContext()) }
    single { SettingsStore(androidContext(), get()) }
}
