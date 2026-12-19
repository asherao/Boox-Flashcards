package app.handwritingflashcards

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import app.handwritingflashcards.ui.App
import app.handwritingflashcards.ui.isOnyxDevice
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let { vm.exportTo(contentResolver, it) }
        }
    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { vm.importFrom(contentResolver, it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Onyx SDK reflects into EPD framework APIs; without this it can
        // silently no-op on Boox firmware.
        if (isOnyxDevice()) try { HiddenApiBypass.addHiddenApiExemptions("L") } catch (e: Throwable) {}
        setContent {
            App(
                vm,
                onExport = { exportLauncher.launch("handwriting-flashcards-${LocalDate.now()}.json") },
                onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshToday()
    }
}
