package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.RoleWorkspace
import com.example.data.repository.NammaRepository
import com.example.ui.screens.admin.AdminShell
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.citizen.CitizenShell
import com.example.ui.screens.collector.CollectorShell
import com.example.ui.screens.zonal.ZonalShell
import com.example.ui.theme.NammaNagaraTheme
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.CitizenViewModel
import com.example.viewmodel.CollectorViewModel
import com.example.viewmodel.ZonalViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NammaNagaraRootApp()
        }
    }
}

private class NammaViewModelFactory(
    private val repository: NammaRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(AuthViewModel::class.java) -> AuthViewModel(repository) as T
        modelClass.isAssignableFrom(CollectorViewModel::class.java) -> CollectorViewModel(repository) as T
        modelClass.isAssignableFrom(CitizenViewModel::class.java) -> CitizenViewModel(repository) as T
        modelClass.isAssignableFrom(ZonalViewModel::class.java) -> ZonalViewModel(repository) as T
        modelClass.isAssignableFrom(AdminViewModel::class.java) -> AdminViewModel(repository) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

@Composable
fun NammaNagaraRootApp() {
    val context = LocalContext.current.applicationContext
    val repository = remember(context) { NammaRepository(context) }
    val factory = remember(repository) { NammaViewModelFactory(repository) }

    val authViewModel: AuthViewModel = viewModel(factory = factory)
    val session by authViewModel.sessionState.collectAsStateWithLifecycle()
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    val isDark = when (session.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    NammaNagaraTheme(darkTheme = isDark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (!session.isLoaded) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (!session.isAuthenticated) {
                AuthScreen(
                    session = session,
                    authState = authState,
                    authViewModel = authViewModel
                )
            } else {
                // Strictly isolated 4-role routing based on verified role; keyed by user ID
                key(session.user?.id) {
                    when (RoleWorkspace.fromBackendRole(session.user?.role)) {
                    RoleWorkspace.COLLECTOR -> {
                        val collectorVm: CollectorViewModel = viewModel(
                            key = "collector_${session.user?.id}",
                            factory = factory
                        )
                        CollectorShell(
                            session = session,
                            authState = authState,
                            authViewModel = authViewModel,
                            collectorViewModel = collectorVm
                        )
                    }
                    RoleWorkspace.CITIZEN -> {
                        val citizenVm: CitizenViewModel = viewModel(
                            key = "citizen_${session.user?.id}",
                            factory = factory
                        )
                        CitizenShell(
                            session = session,
                            authState = authState,
                            authViewModel = authViewModel,
                            citizenViewModel = citizenVm
                        )
                    }
                    RoleWorkspace.ZONAL_OFFICE -> {
                        val zonalVm: ZonalViewModel = viewModel(
                            key = "zonal_${session.user?.id}",
                            factory = factory
                        )
                        ZonalShell(
                            session = session,
                            authState = authState,
                            authViewModel = authViewModel,
                            zonalViewModel = zonalVm
                        )
                    }
                    RoleWorkspace.SUPER_ADMIN -> {
                        val adminVm: AdminViewModel = viewModel(
                            key = "admin_${session.user?.id}",
                            factory = factory
                        )
                        AdminShell(
                            session = session,
                            authState = authState,
                            authViewModel = authViewModel,
                            adminViewModel = adminVm
                        )
                    }
                    null -> {
                        AuthScreen(
                            session = session,
                            authState = authState,
                            authViewModel = authViewModel
                        )
                    }
                }
                }
            }
        }
    }
}
