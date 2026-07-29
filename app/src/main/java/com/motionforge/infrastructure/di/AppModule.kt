package com.motionforge.infrastructure.di

import android.content.Context
import com.motionforge.domain.repository.IExportRepository
import com.motionforge.domain.repository.IMediaRepository
import com.motionforge.domain.repository.IProjectRepository
import com.motionforge.domain.usecase.*
import com.motionforge.infrastructure.MediaRepository
import com.motionforge.infrastructure.ProjectRepository
import com.motionforge.infrastructure.export.ExportRepository
import com.motionforge.infrastructure.ffmpeg.FFmpegWrapper
import com.motionforge.infrastructure.file.ProjectFileSystem
import com.motionforge.infrastructure.file.VersionHistoryManager
import com.motionforge.ui.timeline.TimelineViewModel
import com.motionforge.ui.preview.PreviewViewModel
import com.motionforge.ui.project.ProjectListViewModel

/**
 * Manual Dependency Injection container.
 * Provides singleton instances of all dependencies.
 * No external DI framework — pure Kotlin factory pattern.
 */
object AppModule {

    @Volatile
    private var _context: Context? = null

    // Infrastructure — lazily initialized singletons
    @Volatile
    private var _ffmpegWrapper: FFmpegWrapper? = null

    @Volatile
    private var _projectFileSystem: ProjectFileSystem? = null

    @Volatile
    private var _versionHistoryManager: VersionHistoryManager? = null

    @Volatile
    private var _mediaRepository: IMediaRepository? = null

    @Volatile
    private var _projectRepository: IProjectRepository? = null

    @Volatile
    private var _exportRepository: IExportRepository? = null

    // Use cases — each call returns a fresh instance
    @Volatile
    private var _importMediaUseCase: ImportMediaUseCase? = null

    @Volatile
    private var _saveProjectUseCase: SaveProjectUseCase? = null

    @Volatile
    private var _loadProjectUseCase: LoadProjectUseCase? = null

    @Volatile
    private var _exportVideoUseCase: ExportVideoUseCase? = null

    @Volatile
    private var _addLayerUseCase: AddLayerUseCase? = null

    @Volatile
    private var _deleteLayerUseCase: DeleteLayerUseCase? = null

    @Volatile
    private var _reorderLayerUseCase: ReorderLayerUseCase? = null

    @Volatile
    private var _markerUseCase: MarkerUseCase? = null

    @Volatile
    private var _undoRedoUseCase: UndoRedoUseCase? = null

    // M3: Clip operations
    @Volatile
    private var _clipDragUseCase: ClipDragUseCase? = null

    @Volatile
    private var _clipTrimUseCase: ClipTrimUseCase? = null

    @Volatile
    private var _clipSplitUseCase: ClipSplitUseCase? = null

    @Volatile
    private var _addTrackUseCase: AddTrackUseCase? = null

    @Volatile
    private var _toggleTrackMuteUseCase: ToggleTrackMuteUseCase? = null

    @Volatile
    private var _toggleTrackLockUseCase: ToggleTrackLockUseCase? = null

    fun initialize(context: Context) {
        _context = context.applicationContext
    }

    private fun context(): Context {
        return _context ?: throw IllegalStateException("AppModule not initialized. Call initialize() first.")
    }

    // --- Infrastructure singletons ---

    fun provideFFmpegWrapper(): FFmpegWrapper {
        return _ffmpegWrapper ?: synchronized(this) {
            _ffmpegWrapper ?: FFmpegWrapper(context()).also { _ffmpegWrapper = it }
        }
    }

    fun provideProjectFileSystem(): ProjectFileSystem {
        return _projectFileSystem ?: synchronized(this) {
            _projectFileSystem ?: ProjectFileSystem(context()).also { _projectFileSystem = it }
        }
    }

    fun provideVersionHistoryManager(): VersionHistoryManager {
        return _versionHistoryManager ?: synchronized(this) {
            _versionHistoryManager ?: VersionHistoryManager(context()).also { _versionHistoryManager = it }
        }
    }

    fun provideMediaRepository(): IMediaRepository {
        return _mediaRepository ?: synchronized(this) {
            _mediaRepository ?: MediaRepository(
                context(),
                provideFFmpegWrapper()
            ).also { _mediaRepository = it }
        }
    }

    fun provideProjectRepository(): IProjectRepository {
        return _projectRepository ?: synchronized(this) {
            _projectRepository ?: ProjectRepository(
                provideProjectFileSystem()
            ).also { _projectRepository = it }
        }
    }

    fun provideExportRepository(): IExportRepository {
        return _exportRepository ?: synchronized(this) {
            _exportRepository ?: ExportRepository().also { _exportRepository = it }
        }
    }

    // --- Use case factories ---

    fun provideImportMediaUseCase(): ImportMediaUseCase {
        return _importMediaUseCase ?: synchronized(this) {
            _importMediaUseCase ?: ImportMediaUseCase(provideMediaRepository()).also { _importMediaUseCase = it }
        }
    }

    fun provideSaveProjectUseCase(): SaveProjectUseCase {
        return _saveProjectUseCase ?: synchronized(this) {
            _saveProjectUseCase ?: SaveProjectUseCase(
                provideProjectRepository(),
                provideVersionHistoryManager()
            ).also { _saveProjectUseCase = it }
        }
    }

    fun provideLoadProjectUseCase(): LoadProjectUseCase {
        return _loadProjectUseCase ?: synchronized(this) {
            _loadProjectUseCase ?: LoadProjectUseCase(
                provideProjectRepository(),
                provideMediaRepository()
            ).also { _loadProjectUseCase = it }
        }
    }

    fun provideExportVideoUseCase(): ExportVideoUseCase {
        return _exportVideoUseCase ?: synchronized(this) {
            _exportVideoUseCase ?: ExportVideoUseCase(provideExportRepository()).also { _exportVideoUseCase = it }
        }
    }

    fun provideAddLayerUseCase(): AddLayerUseCase {
        return _addLayerUseCase ?: synchronized(this) {
            _addLayerUseCase ?: AddLayerUseCase().also { _addLayerUseCase = it }
        }
    }

    fun provideDeleteLayerUseCase(): DeleteLayerUseCase {
        return _deleteLayerUseCase ?: synchronized(this) {
            _deleteLayerUseCase ?: DeleteLayerUseCase().also { _deleteLayerUseCase = it }
        }
    }

    fun provideReorderLayerUseCase(): ReorderLayerUseCase {
        return _reorderLayerUseCase ?: synchronized(this) {
            _reorderLayerUseCase ?: ReorderLayerUseCase().also { _reorderLayerUseCase = it }
        }
    }

    fun provideMarkerUseCase(): MarkerUseCase {
        return _markerUseCase ?: synchronized(this) {
            _markerUseCase ?: MarkerUseCase().also { _markerUseCase = it }
        }
    }

    fun provideUndoRedoUseCase(): UndoRedoUseCase {
        return _undoRedoUseCase ?: synchronized(this) {
            _undoRedoUseCase ?: UndoRedoUseCase().also { _undoRedoUseCase = it }
        }
    }

    fun provideClipDragUseCase(): ClipDragUseCase {
        return _clipDragUseCase ?: synchronized(this) {
            _clipDragUseCase ?: ClipDragUseCase().also { _clipDragUseCase = it }
        }
    }

    fun provideClipTrimUseCase(): ClipTrimUseCase {
        return _clipTrimUseCase ?: synchronized(this) {
            _clipTrimUseCase ?: ClipTrimUseCase().also { _clipTrimUseCase = it }
        }
    }

    fun provideClipSplitUseCase(): ClipSplitUseCase {
        return _clipSplitUseCase ?: synchronized(this) {
            _clipSplitUseCase ?: ClipSplitUseCase().also { _clipSplitUseCase = it }
        }
    }

    fun provideAddTrackUseCase(): AddTrackUseCase {
        return _addTrackUseCase ?: synchronized(this) {
            _addTrackUseCase ?: AddTrackUseCase().also { _addTrackUseCase = it }
        }
    }

    fun provideToggleTrackMuteUseCase(): ToggleTrackMuteUseCase {
        return _toggleTrackMuteUseCase ?: synchronized(this) {
            _toggleTrackMuteUseCase ?: ToggleTrackMuteUseCase().also { _toggleTrackMuteUseCase = it }
        }
    }

    fun provideToggleTrackLockUseCase(): ToggleTrackLockUseCase {
        return _toggleTrackLockUseCase ?: synchronized(this) {
            _toggleTrackLockUseCase ?: ToggleTrackLockUseCase().also { _toggleTrackLockUseCase = it }
        }
    }

    // --- ViewModel factories ---

    fun provideTimelineViewModel(): TimelineViewModel {
        return TimelineViewModel(
            saveProjectUseCase = provideSaveProjectUseCase(),
            loadProjectUseCase = provideLoadProjectUseCase(),
            addLayerUseCase = provideAddLayerUseCase(),
            deleteLayerUseCase = provideDeleteLayerUseCase(),
            reorderLayerUseCase = provideReorderLayerUseCase(),
            markerUseCase = provideMarkerUseCase(),
            undoRedoUseCase = provideUndoRedoUseCase(),
            clipDragUseCase = provideClipDragUseCase(),
            clipTrimUseCase = provideClipTrimUseCase(),
            clipSplitUseCase = provideClipSplitUseCase(),
            addTrackUseCase = provideAddTrackUseCase(),
            toggleTrackMuteUseCase = provideToggleTrackMuteUseCase(),
            toggleTrackLockUseCase = provideToggleTrackLockUseCase()
        )
    }

    fun providePreviewViewModel(): PreviewViewModel {
        return PreviewViewModel(
            exportVideoUseCase = provideExportVideoUseCase(),
            loadProjectUseCase = provideLoadProjectUseCase()
        )
    }

    fun provideProjectListViewModel(): ProjectListViewModel {
        return ProjectListViewModel(
            loadProjectUseCase = provideLoadProjectUseCase(),
            projectRepository = provideProjectRepository()
        )
    }

    // Reset all — for testing
    fun reset() {
        synchronized(this) {
            _ffmpegWrapper = null
            _projectFileSystem = null
            _versionHistoryManager = null
            _mediaRepository = null
            _projectRepository = null
            _exportRepository = null
            _importMediaUseCase = null
            _saveProjectUseCase = null
            _loadProjectUseCase = null
            _exportVideoUseCase = null
            _addLayerUseCase = null
            _deleteLayerUseCase = null
            _reorderLayerUseCase = null
            _markerUseCase = null
            _undoRedoUseCase = null
            _clipDragUseCase = null
            _clipTrimUseCase = null
            _clipSplitUseCase = null
            _addTrackUseCase = null
            _toggleTrackMuteUseCase = null
            _toggleTrackLockUseCase = null
        }
    }
}
