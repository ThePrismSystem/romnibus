package io.github.theprismsystem.romnibus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import io.github.theprismsystem.romnibus.jobs.JobService
import kotlinx.coroutines.launch

// A stand-in until the Library milestone builds the app shell from DESIGN.md.
@DeviceOnly
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Text(stringResource(R.string.app_name))
            }
        }
    }

    // Picks up work a kill or an earlier session left in the queue.
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { JobService.startIfWork(this@MainActivity) }
    }
}
