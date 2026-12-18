package app.mamenglish

import android.app.Application
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import app.mamenglish.widget.startWidgetSync

class MamApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        startWidgetSync(this, container)
    }
}

/** Resolves the DI container inside a `viewModelFactory { initializer { ... } }` block. */
val CreationExtras.container: AppContainer
    get() = (requireNotNull(this[APPLICATION_KEY]) as MamApp).container
