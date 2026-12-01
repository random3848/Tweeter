package edu.csuci.tweeter.ui.post

import edu.csuci.tweeter.data.CameraFile

/** How far the in-app camera has got taking a picture for the post. */
sealed interface CaptureStatus {
    /** Not taking a picture. */
    data object Idle : CaptureStatus

    /**
     * Creating the file the picture goes into, off the main thread. Each request is a new
     * instance, equal only to itself, so that a file created for a request cancelled meanwhile
     * isn't taken for the request after it.
     */
    class CreatingFile : CaptureStatus

    /**
     * Waiting for the camera screen to take the picture and say how it went.
     *
     * @property file The file the picture goes into.
     */
    data class Capturing(val file: CameraFile) : CaptureStatus
}
