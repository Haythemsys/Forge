package com.motionforge.ui.export

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.motionforge.domain.model.ExportSettings
import com.motionforge.domain.model.ExportState
import com.motionforge.domain.model.Project
import com.motionforge.infrastructure.encoder.ExportPipeline
import com.motionforge.infrastructure.export.ExportValidator
import com.motionforge.infrastructure.export.ExportValidator.ValidationResult as ValidatorResult
import com.motionforge.infrastructure.storage.MediaStoreHelper
import com.motionforge.core_engine.gpu.GpuRendererImpl
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.logging.Logger

/**
 * ViewModel for export screen.
 * M6: Hardware Export
 */
class ExportViewModel(application: Application) : AndroidViewModel(application) {

    private val logger = Logger.getLogger(ExportViewModel::class.java.name)

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _settings = MutableStateFlow(ExportSettings())
    val settings: StateFlow<ExportSettings> = _settings.asStateFlow()

    private val _validationResult = MutableStateFlow<ValidatorResult?>(null)
    val validationResult: StateFlow<ValidatorResult?> = _validationResult.asStateFlow()

    private var exportJob: Job? = null
    private var pipeline: ExportPipeline? = null

    init {
        loadSavedSettings()
    }

    fun updateSettings(newSettings: ExportSettings) {
        _settings.value = newSettings
        saveSettings(newSettings)
    }

    fun startExport(project: Project) {
        if (_exportState.value !is ExportState.Idle &&
            _exportState.value !is ExportState.Error &&
            _exportState.value !is ExportState.Cancelled &&
            _exportState.value !is ExportState.Success) {
            logger.warning("Export already in progress")
            return
        }

        val currentSettings = _settings.value
        logger.info("Starting export with settings: ${currentSettings.displayName}")

        val gpuRenderer = GpuRendererImpl.getInstance(getApplication())

        pipeline = ExportPipeline(
            context = getApplication(),
            settings = currentSettings,
            project = project,
            gpuRenderer = gpuRenderer
        )

        exportJob = viewModelScope.launch {
            pipeline!!.execute { state ->
                _exportState.value = state

                // Post-process success
                if (state is ExportState.Success) {
                    viewModelScope.launch {
                        val validator = ExportValidator(getApplication())
                        val result = validator.validate(state.filePath)
                        _validationResult.value = result
                        if (result is ValidatorResult.Valid) {
                            val mediaStore = MediaStoreHelper(getApplication())
                            mediaStore.addToGallery(state.filePath)
                        }
                    }
                }
            }
        }
    }

    fun cancelExport() {
        logger.info("Cancelling export...")
        pipeline?.cancel()
    }

    fun dismissValidation() {
        _validationResult.value = null
    }

    fun resetToIdle() {
        _exportState.value = ExportState.Idle
    }

    private fun saveSettings(settings: ExportSettings) {
        val prefs = getApplication<Application>()
            .getSharedPreferences("export_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("resolution", settings.resolution.ordinal)
            .putInt("frameRate", settings.frameRate.ordinal)
            .putInt("codec", settings.codec.ordinal)
            .putInt("bitrate", settings.bitrate.ordinal)
            .putBoolean("includeAudio", settings.includeAudio)
            .apply()
    }

    private fun loadSavedSettings() {
        val prefs = getApplication<Application>()
            .getSharedPreferences("export_prefs", android.content.Context.MODE_PRIVATE)
        val resolution = ExportSettings.Resolution.entries.getOrNull(prefs.getInt("resolution", 1)) ?: ExportSettings.Resolution.FHD_1080P
        val frameRate = ExportSettings.FrameRate.entries.getOrNull(prefs.getInt("frameRate", 0)) ?: ExportSettings.FrameRate.FPS_30
        val codec = ExportSettings.VideoCodec.entries.getOrNull(prefs.getInt("codec", 0)) ?: ExportSettings.VideoCodec.H264
        val bitrate = ExportSettings.Bitrate.entries.getOrNull(prefs.getInt("bitrate", 1)) ?: ExportSettings.Bitrate.MEDIUM
        val includeAudio = prefs.getBoolean("includeAudio", true)
        _settings.value = ExportSettings(resolution, frameRate, codec, bitrate, includeAudio)
    }

    override fun onCleared() {
        super.onCleared()
        pipeline?.cancel()
    }
}
