package registropro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import registropro.app.ui.App
import registropro.app.ui.AppTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<AppModel>()

    override fun onStart() { super.onStart(); model.onOpen() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { App(model) } }
    }
}
