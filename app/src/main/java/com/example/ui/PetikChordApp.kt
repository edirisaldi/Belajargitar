package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.audio.AnalysisMode
import com.example.data.GuitarChordCatalog
import com.example.ui.screens.ChordLibraryScreen
import com.example.ui.screens.DetectorScreen
import com.example.ui.screens.SongAnalyzerScreen
import com.example.ui.screens.TunerSettingsScreen
import com.example.ui.theme.PetikChordTheme

const val ROUTE_DETECTOR = "detector"
const val ROUTE_SONG = "song_analyzer"
const val ROUTE_LIBRARY = "library"
const val ROUTE_TUNER_SETTINGS = "tuner_settings"

private data class NavDestinationItem(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

@Composable
fun PetikChordApp(viewModel: MainViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val checkMicPermission = {
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  }

  LaunchedEffect(Unit) {
    viewModel.onMicPermissionChanged(checkMicPermission())
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          viewModel.onMicPermissionChanged(checkMicPermission())
        }
        Lifecycle.Event.ON_PAUSE -> {
          // Release microphone and pause song playback cleanly when app goes to background
          if (uiState.isListening) {
            viewModel.stopListening()
          }
          if (uiState.songState.isPlaying) {
            viewModel.pauseSongPlayback()
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    viewModel.onMicPermissionChanged(granted)
    if (granted) {
      viewModel.startListening()
    }
  }

  val requestMicAndStart = {
    if (checkMicPermission()) {
      viewModel.onMicPermissionChanged(true)
      viewModel.startListening()
    } else {
      permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_DETECTOR

  LaunchedEffect(currentRoute) {
    when (currentRoute) {
      ROUTE_DETECTOR -> viewModel.setAnalysisMode(AnalysisMode.CHORD_DETECTOR)
      ROUTE_TUNER_SETTINGS -> viewModel.setAnalysisMode(AnalysisMode.TUNER)
      else -> Unit
    }
  }

  val navItems = listOf(
    NavDestinationItem(
      route = ROUTE_DETECTOR,
      labelRes = R.string.nav_detector,
      selectedIcon = Icons.Rounded.GraphicEq,
      unselectedIcon = Icons.Outlined.GraphicEq,
      testTag = "nav_tab_detector",
    ),
    NavDestinationItem(
      route = ROUTE_SONG,
      labelRes = R.string.nav_song,
      selectedIcon = Icons.Rounded.AudioFile,
      unselectedIcon = Icons.Outlined.AudioFile,
      testTag = "nav_tab_song",
    ),
    NavDestinationItem(
      route = ROUTE_LIBRARY,
      labelRes = R.string.nav_library,
      selectedIcon = Icons.Rounded.LibraryMusic,
      unselectedIcon = Icons.Outlined.LibraryMusic,
      testTag = "nav_tab_library",
    ),
    NavDestinationItem(
      route = ROUTE_TUNER_SETTINGS,
      labelRes = R.string.nav_tuner,
      selectedIcon = Icons.Rounded.Tune,
      unselectedIcon = Icons.Outlined.Tune,
      testTag = "nav_tab_tuner",
    ),
  )

  val navigateToTab: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  PetikChordTheme(themeMode = uiState.settings.themeMode) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
          if (!useNavRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
            ) {
              navItems.forEach { item ->
                val selected = currentRoute == item.route
                val label = stringResource(item.labelRes)
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTab(item.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = label,
                    )
                  },
                  label = { Text(text = label) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          if (useNavRail) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surface,
            ) {
              navItems.forEach { item ->
                val selected = currentRoute == item.route
                val label = stringResource(item.labelRes)
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateToTab(item.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = label,
                    )
                  },
                  label = { Text(text = label) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }

          NavHost(
            navController = navController,
            startDestination = ROUTE_DETECTOR,
            modifier = Modifier.weight(1f).fillMaxSize(),
          ) {
            composable(ROUTE_DETECTOR) {
              DetectorScreen(
                state = uiState,
                onRequestMicAndStart = requestMicAndStart,
                onToggleListening = viewModel::toggleListening,
                onClearHistory = viewModel::clearHistory,
                onPlayDetectedChord = viewModel::playChordPreview,
                onSelectHistoryChord = { historyItem ->
                  val voicing = GuitarChordCatalog.getVoicing(
                    historyItem.match.rootIndex,
                    historyItem.match.quality,
                  )
                  viewModel.playChordPreview(voicing)
                },
                onSelectCapo = viewModel::setCapoFret,
                onSelectSimpleChordsOnly = viewModel::setSimpleChordsOnly,
              )
            }
            composable(ROUTE_SONG) {
              SongAnalyzerScreen(
                state = uiState,
                onSelectSongUri = viewModel::analyzeSongUri,
                onTogglePlayback = viewModel::toggleSongPlayback,
                onSeekTo = viewModel::seekSongTo,
                onSkipBy = viewModel::skipSongBy,
                onToggleSpeed = viewModel::toggleSongSpeed,
                onPlayChordPreview = viewModel::playChordPreview,
                onSelectStabilityPreset = viewModel::setSongStabilityPreset,
                onSelectCapo = viewModel::setCapoFret,
                onSelectSimpleChordsOnly = viewModel::setSimpleChordsOnly,
              )
            }
            composable(ROUTE_LIBRARY) {
              ChordLibraryScreen(
                state = uiState,
                onQueryChange = viewModel::updateLibraryQuery,
                onSelectRoot = viewModel::updateLibraryRootFilter,
                onSelectQuality = viewModel::updateLibraryQualityFilter,
                onSelectSimpleChordsOnly = viewModel::setSimpleChordsOnly,
                onPlayChord = viewModel::playChordPreview,
              )
            }
            composable(ROUTE_TUNER_SETTINGS) {
              TunerSettingsScreen(
                state = uiState,
                onRequestMicAndStart = requestMicAndStart,
                onToggleListening = viewModel::toggleListening,
                onPlayReferenceString = viewModel::playTunerReferenceString,
                onA4Change = viewModel::setA4Reference,
                onSensitivityChange = viewModel::setSensitivity,
                onNotationChange = viewModel::setNotation,
                onThemeModeChange = viewModel::setThemeMode,
                onSimpleChordsOnlyChange = viewModel::setSimpleChordsOnly,
              )
            }
          }
        }
      }
    }
  }
}
