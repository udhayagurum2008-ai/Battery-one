package com.batteryguard.app.ui.health

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.R
import com.batteryguard.app.data.AppSettingsState
import com.batteryguard.app.data.HealthAssessment
import com.batteryguard.app.data.HealthRating
import com.batteryguard.app.data.ThemeMode
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono
import com.batteryguard.app.ui.theme.TelemetryNumberMedium
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthScreen(
  viewModel: HealthViewModel,
  onExportCsvClick: () -> Unit,
  onPreviewSummaryClick: () -> Unit,
  onEnableSummaryWithPermission: (Boolean) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var showCapacityDialog by rememberSaveable { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
          titleContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        title = {
          Column {
            Text(
              text = stringResource(R.string.health_title),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.health_subtitle),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState()),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 720.dp)
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Battery Health Card
        HealthOverviewCard(
          assessment = uiState.assessment,
          onEditCapacityClick = { showCapacityDialog = true },
        )

        // Battery Health Trend Chart Card
        HealthTrendCard(
          samples = uiState.healthTrendSamples,
          hasDesignCapacity = uiState.settings.designCapacityMah != null,
        )

        // Care Tips Card
        BatteryTipsCard()

        // Appearance (Dark Mode) Card
        AppearanceSettingsCard(
          themeMode = uiState.settings.themeMode,
          onSelectTheme = viewModel::setThemeMode,
        )

        // Daily Summary Notification Card
        DailySummarySettingsCard(
          enabled = uiState.settings.dailySummaryEnabled,
          selectedHour = uiState.settings.dailySummaryHour,
          onToggle = onEnableSummaryWithPermission,
          onSelectHour = viewModel::setDailySummaryHour,
          onPreviewClick = onPreviewSummaryClick,
        )

        // Export CSV Card
        ExportHistoryCard(onExportClick = onExportCsvClick)

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  if (showCapacityDialog) {
    CapacityInputDialog(
      initialCapacityMah = uiState.settings.designCapacityMah,
      onSave = { mah ->
        viewModel.setDesignCapacityMah(mah)
        showCapacityDialog = false
      },
      onDismiss = { showCapacityDialog = false },
    )
  }
}

@Composable
private fun HealthOverviewCard(
  assessment: HealthAssessment,
  onEditCapacityClick: () -> Unit,
) {
  val statusColors = BatteryGuardTheme.statusColors
  val ratingLabel: String
  val accentColor: androidx.compose.ui.graphics.Color
  val accentContainer: androidx.compose.ui.graphics.Color

  when (assessment.rating) {
    HealthRating.EXCELLENT -> {
      ratingLabel = stringResource(R.string.health_rating_excellent)
      accentColor = statusColors.charging
      accentContainer = statusColors.chargingContainer
    }
    HealthRating.GOOD -> {
      ratingLabel = stringResource(R.string.health_rating_good)
      accentColor = statusColors.discharging
      accentContainer = statusColors.dischargingContainer
    }
    HealthRating.FAIR -> {
      ratingLabel = stringResource(R.string.health_rating_fair)
      accentColor = statusColors.warm
      accentContainer = statusColors.warmContainer
    }
    HealthRating.POOR -> {
      ratingLabel = stringResource(R.string.health_rating_poor)
      accentColor = statusColors.hot
      accentContainer = statusColors.hotContainer
    }
    HealthRating.COLLECTING_DATA -> {
      ratingLabel = stringResource(R.string.health_rating_collecting)
      accentColor = statusColors.muted
      accentContainer = statusColors.mutedContainer
    }
  }

  val unavailable = stringResource(R.string.value_not_available)

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, accentColor.copy(alpha = 0.25f), MaterialTheme.shapes.large)
      .testTag("health_overview_card"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .background(accentContainer, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.HealthAndSafety,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(22.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = ratingLabel,
              style = MaterialTheme.typography.titleLarge,
              color = accentColor,
              modifier = Modifier.testTag("health_rating_label"),
            )
            if (assessment.healthPercent != null) {
              Text(
                text = String.format(Locale.US, "%.0f%% of original capacity", assessment.healthPercent),
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        FilledTonalButton(
          onClick = onEditCapacityClick,
          modifier = Modifier.testTag("edit_capacity_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (assessment.designCapacityMah != null) {
              stringResource(R.string.health_edit_capacity_button)
            } else {
              stringResource(R.string.health_set_capacity_button)
            },
          )
        }
      }

      if (assessment.healthPercent != null) {
        LinearProgressIndicator(
          progress = { (assessment.healthPercent / 100f).coerceIn(0f, 1f) },
          modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape),
          color = accentColor,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
          strokeCap = StrokeCap.Round,
        )
      } else if (assessment.designCapacityMah == null) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = stringResource(R.string.health_need_capacity_title),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.health_need_capacity_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        Text(
          text = if (assessment.counterSupported) {
            stringResource(
              R.string.health_collecting_samples,
              assessment.sampleCount,
              assessment.requiredSamples,
            )
          } else {
            stringResource(R.string.health_counter_unsupported)
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CapacityBox(
          label = stringResource(R.string.health_label_original),
          value = assessment.designCapacityMah?.let {
            stringResource(R.string.health_capacity_mah, it)
          } ?: unavailable,
          isUnavailable = assessment.designCapacityMah == null,
          modifier = Modifier.weight(1f),
        )
        CapacityBox(
          label = stringResource(R.string.health_label_estimated),
          value = assessment.estimatedCapacityMah?.let {
            stringResource(R.string.health_capacity_mah, it)
          } ?: stringResource(R.string.health_rating_collecting),
          isUnavailable = assessment.estimatedCapacityMah == null,
          modifier = Modifier.weight(1f),
        )
      }

      Text(
        text = stringResource(R.string.health_scale_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun CapacityBox(
  label: String,
  value: String,
  isUnavailable: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = if (isUnavailable) MaterialTheme.typography.titleSmall else TelemetryNumberMedium.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
      color = if (isUnavailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun BatteryTipsCard() {
  val tips = listOf(
    stringResource(R.string.tip_1),
    stringResource(R.string.tip_2),
    stringResource(R.string.tip_3),
    stringResource(R.string.tip_4),
  )

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
      .testTag("battery_tips_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Lightbulb,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.tips_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      tips.forEach { tip ->
        Row(verticalAlignment = Alignment.Top) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            modifier = Modifier
              .padding(top = 2.dp)
              .size(16.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = tip,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSettingsCard(
  themeMode: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
) {
  val options = listOf(
    ThemeMode.SYSTEM to R.string.theme_system,
    ThemeMode.LIGHT to R.string.theme_light,
    ThemeMode.DARK to R.string.theme_dark,
  )

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
      .testTag("appearance_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.BrightnessMedium,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.settings_appearance_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (mode, labelRes) ->
          SegmentedButton(
            selected = themeMode == mode,
            onClick = { onSelectTheme(mode) },
            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            modifier = Modifier.testTag("theme_option_${mode.name.lowercase(Locale.US)}"),
          ) {
            Text(text = stringResource(labelRes))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailySummarySettingsCard(
  enabled: Boolean,
  selectedHour: Int,
  onToggle: (Boolean) -> Unit,
  onSelectHour: (Int) -> Unit,
  onPreviewClick: () -> Unit,
) {
  val hourPresets = listOf(8 to "8 AM", 12 to "12 PM", 18 to "6 PM", 21 to "9 PM")

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
      .testTag("daily_summary_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Notifications,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              text = stringResource(R.string.settings_summary_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.settings_summary_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
          checked = enabled,
          onCheckedChange = onToggle,
          modifier = Modifier.testTag("daily_summary_switch"),
        )
      }

      if (enabled) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        Text(
          text = stringResource(R.string.settings_summary_time_label),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          hourPresets.forEach { (hour, label) ->
            FilterChip(
              selected = selectedHour == hour,
              onClick = { onSelectHour(hour) },
              label = { Text(label) },
              modifier = Modifier.testTag("summary_hour_$hour"),
            )
          }
        }
      }

      FilledTonalButton(
        onClick = onPreviewClick,
        modifier = Modifier
          .align(Alignment.End)
          .testTag("preview_summary_button"),
      ) {
        Text(text = stringResource(R.string.settings_summary_preview))
      }
    }
  }
}

@Composable
private fun ExportHistoryCard(onExportClick: () -> Unit) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
      .testTag("export_csv_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.settings_export_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.settings_export_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Button(
        onClick = onExportClick,
        modifier = Modifier.testTag("export_csv_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Download,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.settings_export_button))
      }
    }
  }
}

@Composable
private fun CapacityInputDialog(
  initialCapacityMah: Int?,
  onSave: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var text by rememberSaveable { mutableStateOf(initialCapacityMah?.toString() ?: "") }
  var hasError by rememberSaveable { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(text = stringResource(R.string.health_dialog_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = text,
          onValueChange = { updated ->
            text = updated.filter { it.isDigit() }
            hasError = false
          },
          label = { Text(stringResource(R.string.health_dialog_hint)) },
          isError = hasError,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("capacity_input_field"),
        )
        if (hasError) {
          Text(
            text = stringResource(R.string.health_dialog_error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val parsed = text.toIntOrNull()
          if (parsed != null && parsed in AppSettingsState.MIN_CAPACITY_MAH..AppSettingsState.MAX_CAPACITY_MAH) {
            onSave(parsed)
          } else {
            hasError = true
          }
        },
        modifier = Modifier.testTag("save_capacity_button"),
      ) {
        Text(text = stringResource(R.string.health_dialog_save))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_capacity_button"),
      ) {
        Text(text = stringResource(R.string.health_dialog_cancel))
      }
    },
  )
}
