package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.OwnerProfileRepository
import com.example.data.PuterBridge
import com.example.data.UserWorkspaceRepository
import com.example.ui.AbhiAiScreen
import com.example.ui.AbhiAiViewModel
import com.example.ui.AuthScreen
import com.example.ui.SplashScreen
import com.example.ui.authStateFlow
import com.example.ui.theme.AbhiAiTheme
import com.example.voice.VoiceEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onDestroy() {
        PuterBridge.detach(this)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            var showSplash by rememberSaveable { mutableStateOf(true) }

            AbhiAiTheme(darkTheme = false) {
                Crossfade(
                    targetState = showSplash,
                    animationSpec = tween(durationMillis = 520),
                    label = "splash_to_auth_or_main"
                ) { isSplash ->
                    if (isSplash) {
                        SplashScreen(
                            onFinished = { showSplash = false },
                            onPlayWelcomeSound = {
                                VoiceEngine.playWelcomeBeep()
                            }
                        )
                    } else {
                        AppContent()
                    }
                }
            }
        }
        PuterBridge.attach(this)
    }
}

@Composable
private fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var skipAutoSignIn by rememberSaveable { mutableStateOf(false) }
    val user = currentUser

    if (user == null) {
        AuthScreen(
            skipAutoSignIn = skipAutoSignIn,
            onAuthSuccess = {
                skipAutoSignIn = false
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val abhiViewModel: AbhiAiViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        AbhiAiViewModel(
                            appContext = app,
                            ownerProfileRepository = OwnerProfileRepository(db, auth),
                            workspaceRepository = UserWorkspaceRepository(db, auth),
                            currentUserId = uid,
                            currentUserName = user.displayName,
                            currentUserEmail = user.email,
                            currentUserPhotoUrl = user.photoUrl?.toString(),
                            isEmailVerified = user.isEmailVerified
                        )
                    }
                }
            )
            val uiState by abhiViewModel.uiState.collectAsStateWithLifecycle()
            AbhiAiTheme(darkTheme = uiState.settings.darkTheme) {
                AbhiAiScreen(
                    viewModel = abhiViewModel,
                    onSignedOutRequested = { skipAutoSignIn = true }
                )
            }
        }
    }
}
