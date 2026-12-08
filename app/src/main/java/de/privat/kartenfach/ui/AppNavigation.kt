package de.privat.kartenfach.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.privat.kartenfach.IntentRouter
import de.privat.kartenfach.data.CardViewModel

@Composable
fun KartenfachApp() {
    val nav = rememberNavController()
    val vm: CardViewModel = viewModel()
    val settings by vm.settingsStore.state.collectAsStateWithLifecycle()
    val shared by IntentRouter.sharedImage.collectAsStateWithLifecycle()

    if (!settings.welcomeDone) {
        WelcomeScreen(onStart = { vm.settingsStore.update { it.copy(welcomeDone = true) } })
        return
    }

    // Beim Start still auf GitHub nach einer neuen Version schauen (höchstens alle 6 Stunden)
    val context = androidx.compose.ui.platform.LocalContext.current
    var update by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<de.privat.kartenfach.update.Updater.Release?>(null) }
    LaunchedEffect(Unit) { update = de.privat.kartenfach.update.Updater.autoCheck(context) }
    update?.let { UpdateDialog(release = it, onDismiss = { update = null }) }

    // Bild aus einer anderen App geteilt → direkt neue Karte daraus anlegen
    LaunchedEffect(shared) {
        if (shared != null) nav.navigate("edit/0?provider=-1&share=true")
    }

    NavHost(navController = nav, startDestination = "home") {

        composable("home") {
            HomeScreen(
                vm = vm,
                onAdd = { nav.navigate("providers") },
                onEdit = { id -> nav.navigate("edit/$id") },
                onSettings = { nav.navigate("settings") },
            )
        }

        composable("providers") {
            ProviderPickerScreen(
                vm = vm,
                onPick = { index ->
                    nav.navigate("edit/0?provider=$index") {
                        popUpTo("providers") { inclusive = true }
                    }
                },
                onAppLinkCreated = { nav.popBackStack("home", inclusive = false) },
                onBack = { nav.popBackStack() },
            )
        }

        composable(
            route = "edit/{id}?provider={provider}&share={share}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("provider") { type = NavType.IntType; defaultValue = -1 },
                navArgument("share") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            EditCardScreen(
                vm = vm,
                cardId = entry.arguments?.getLong("id") ?: 0L,
                providerIndex = entry.arguments?.getInt("provider") ?: -1,
                fromShare = entry.arguments?.getBoolean("share") ?: false,
                onDone = { nav.popBackStack("home", inclusive = false) },
                onDeleted = { nav.popBackStack("home", inclusive = false) },
                onBack = { nav.popBackStack() },
            )
        }

        composable("settings") {
            SettingsScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                onArchive = { nav.navigate("archive") },
                onSort = { nav.navigate("sort") },
                onBranchCheck = { nav.navigate("branchcheck") },
                onSendQr = { nav.navigate("qrsend") },
                onReceiveQr = { nav.navigate("qrreceive") },
            )
        }

        composable("branchcheck") {
            BranchCheckScreen(vm = vm, onEdit = { id -> nav.navigate("edit/$id") }, onBack = { nav.popBackStack() })
        }

        composable("qrsend") { QrSendScreen(vm = vm, onBack = { nav.popBackStack() }) }

        composable("qrreceive") { QrReceiveScreen(vm = vm, onDone = { nav.popBackStack() }) }

        composable("archive") { ArchiveScreen(vm = vm, onBack = { nav.popBackStack() }) }

        composable("sort") { SortScreen(vm = vm, onBack = { nav.popBackStack() }) }
    }
}
