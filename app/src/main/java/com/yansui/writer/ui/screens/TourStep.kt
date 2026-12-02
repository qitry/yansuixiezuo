package com.yansui.writer.ui.screens

/** The parts of the UI a coach-mark step can point at. */
enum class TourTarget {
    HomeQuickActions,
    HomeRecent,
    HomeWorkspace,
    HomeSettings,
    EditorArea,
    EditorToolbar,
    EditorPreview,
}

data class TourStep(
    val title: String,
    val body: String,
    val target: TourTarget? = null,
)
