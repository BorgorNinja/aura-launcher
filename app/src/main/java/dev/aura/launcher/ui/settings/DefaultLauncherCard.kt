package dev.aura.launcher.ui.settings

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/** Checks whether Aura is the system's default Home app, and builds the request to change it. */
object DefaultLauncherSupport {

    fun isDefaultHome(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles?.isRoleHeld(RoleManager.ROLE_HOME) == true) return true
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.resolveActivity(
                home,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        }
        // When no default is chosen yet, this resolves to the system resolver, not to Aura.
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /**
     * Uses RoleManager on Android 10 and later. Falls back to the system Home settings
     * where the role request does nothing (older Android, or OEM builds that ignore it).
     */
    fun requestIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles != null &&
                roles.isRoleAvailable(RoleManager.ROLE_HOME) &&
                !roles.isRoleHeld(RoleManager.ROLE_HOME)
            ) {
                return roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return homeSettingsIntent(context)
    }

    /** OEM fallback used when a RoleManager request returns without changing the default. */
    fun homeSettingsIntent(context: Context): Intent {
        val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS)
        val resolves = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.resolveActivity(
                homeSettings,
                PackageManager.ResolveInfoFlags.of(0L)
            ) != null
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(homeSettings, 0) != null
        }
        return if (resolves) homeSettings
        else Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    }
}

/**
 * Shows a prominent prompt while Aura is not the default Home app. Once it is,
 * the card collapses to a single line. Status is re-checked on resume, so it
 * updates after the user returns from the system settings.
 */
@Composable
fun DefaultLauncherCard() {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(DefaultLauncherSupport.isDefaultHome(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefault = DefaultLauncherSupport.isDefaultHome(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefault = DefaultLauncherSupport.isDefaultHome(context)
        // Some OEM RoleManager surfaces close successfully without applying the
        // role. Recheck, then send the user to the explicit Home settings page.
        if (!isDefault) {
            runCatching {
                context.startActivity(DefaultLauncherSupport.homeSettingsIntent(context))
            }
        }
    }

    if (isDefault) {
        Text(
            text = "Aura is your default launcher",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        return
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Make Aura your default launcher", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your home screen and app drawer will open whenever you press Home.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = {
                    runCatching {
                        requestLauncher.launch(DefaultLauncherSupport.requestIntent(context))
                    }
                }
            ) { Text("Set as default") }
        }
    }
}
