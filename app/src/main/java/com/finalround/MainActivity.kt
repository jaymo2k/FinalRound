package com.finalround

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finalround.ui.nav.FinalRoundNavHost
import com.finalround.ui.nav.ResumeState
import com.finalround.ui.nav.ResumeViewModel
import com.finalround.ui.theme.FinalRoundTheme

/**
 * Single activity hosting [FinalRoundNavHost].
 *
 * On a fresh launch (no saved instance state) it reopens the last open in-progress session
 * on top of the session list (Req 6.3). With saved state (configuration change, or process
 * death with a restorable task) Navigation restores the back stack and no lookup is made.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The factory only runs on first creation; a recreated activity reuses the instance.
        val resumeViewModel: ResumeViewModel by viewModels {
            ResumeViewModel.factory(freshLaunch = savedInstanceState == null)
        }
        enableEdgeToEdge()
        setContent {
            FinalRoundTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val resumeState by resumeViewModel.state.collectAsStateWithLifecycle()
                    // While the lookup runs, show only the blank Surface so the list never flashes.
                    val ready = resumeState as? ResumeState.Ready
                    if (ready != null) {
                        FinalRoundNavHost(
                            resumeSessionId = ready.sessionId,
                            onResumeHandled = resumeViewModel::onResumeHandled,
                        )
                    }
                }
            }
        }
    }
}
