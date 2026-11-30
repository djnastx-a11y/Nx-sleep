package com.nx.sleep.alarm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nx.sleep.recording.RecordingService
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.components.BreathingOrb
import com.nx.sleep.ui.components.GhostButton
import com.nx.sleep.ui.components.GradientButton
import com.nx.sleep.ui.components.NxBackground
import com.nx.sleep.ui.theme.Nx
import com.nx.sleep.ui.theme.NxTheme
import kotlinx.coroutines.delay

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val reason = intent.getStringExtra("reason") ?: "Heure de réveil"
        setContent {
            NxTheme {
                NxBackground {
                    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
                    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        BreathingOrb(size = 220.dp)
                        Spacer(Modifier.height(20.dp))
                        Text(Fmt.time(now), style = MaterialTheme.typography.displayLarge, color = Nx.Text)
                        Text("Bonjour !", style = MaterialTheme.typography.headlineMedium, color = Nx.Lavender)
                        Spacer(Modifier.height(6.dp))
                        Text(reason, style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(40.dp))
                        GradientButton("Je me lève (terminer la nuit)", {
                            SmartAlarm.dismiss(this@AlarmActivity); RecordingService.stop(this@AlarmActivity); finish()
                        }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        GhostButton("Répéter dans 9 min", { SmartAlarm.snooze(this@AlarmActivity); finish() }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
