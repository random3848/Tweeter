package edu.csuci.tweeter.ui.post

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.FirebaseException
import edu.csuci.tweeter.TweeterApplication
import edu.csuci.tweeter.data.AccountRepository
import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.CameraFile
import edu.csuci.tweeter.data.CameraFileStore
import edu.csuci.tweeter.data.PhotoRepository
import edu.csuci.tweeter.data.PhotoUploadException
import edu.csuci.tweeter.data.Post
import edu.csuci.tweeter.data.PostRepository
import edu.csuci.tweeter.data.deleteUnusedPhoto
import edu.csuci.tweeter.location.ExifLocationReader
import edu.csuci.tweeter.location.GeoPoint
import edu.csuci.tweeter.location.LocationFix
import edu.csuci.tweeter.location.LocationSource
import edu.csuci.tweeter.location.PhotoLocator
import edu.csuci.tweeter.ui.camera.ChosenPhoto
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val CAMERA_MESSAGE_KEY = "cameraMessage"

/**
 * Holds the post's photo, taken with the camera or chosen from the camera roll, finds where it
 * was taken, uploads it, shares it as a post, and holds the state the post screen displays.
 *
 * @param photo The post's photo. It isn't replaced while it uploads.
 */
class PostViewModel(
    private val photoRepository: PhotoRepository,
    private val postRepository: PostRepository,
    private val accountRepository: AccountRepository,
    private val photoLocator: PhotoLocator<String>,
    private val photo: ChosenPhoto,
    private val cameraFileStore: CameraFileStore,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    // Looks for the photo's location while it's [LocationStatus.Locating].
    private var locateJob: Job? = null

    // The latest share's status, including a failure of a photo that's no longer the post's.
    private var latestShareStatus by mutableStateOf<ShareStatus>(ShareStatus.Idle)

    /** The logged-in user's ID, or null while nobody is logged in and posting isn't allowed. */
    val loggedInUid: StateFlow<String?> = accountRepository.loggedInUid

    /**
     * How far sharing the post has got. A failure belongs to its photo: it's reported while that
     * photo is the post's, and again if it's chosen again, but not for another photo.
     */
    val shareStatus: ShareStatus
        get() {
            val status = latestShareStatus
            val isFailureOfAnotherPhoto =
                status is ShareStatus.Failed && status.photoUri != photo.uri
            return if (isFailureOfAnotherPhoto) ShareStatus.Idle else status
        }

    private val isUploading: Boolean
        get() = latestShareStatus == ShareStatus.Uploading

    /**
     * How far finding where the post's photo was taken has got: looked for by [locatePhoto], or
     * picked by the user with [pickLocation]. The post can't be shared until it's
     * [LocationStatus.Located].
     */
    var locationStatus by mutableStateOf<LocationStatus>(LocationStatus.AwaitingPermission)
        private set

    /** How far the in-app camera has got taking a picture for the post. */
    var captureStatus by mutableStateOf<CaptureStatus>(CaptureStatus.Idle)
        private set

    /** Whether the in-app camera can take a picture now: none is being taken or shared. */
    val canTakePicture: Boolean
        get() = !isCapturing && !isUploading

    private val isCapturing: Boolean
        get() = captureStatus != CaptureStatus.Idle

    /**
     * What the camera screen tells the user about the last thing they did on it, or null for
     * nothing. It survives Android stopping the app.
     */
    var cameraMessage by mutableStateOf(savedStateHandle.get<CameraMessage>(CAMERA_MESSAGE_KEY))
        private set

    /**
     * The URI of the photo to share: a `content://` URI on the phone, or null until the user
     * takes or chooses one, and again once it is shared.
     */
    val photoUri: String?
        get() = photo.uri

    /** Whether the photo was just taken with the camera, not chosen from the camera roll. */
    val isPhotoFromCamera: Boolean
        get() = photo.isFromCamera

    /**
     * The photo whose location the screen should find next, or null: a new photo, until the
     * screen calls [locationPermissionsRequested]. Finding it takes permissions the screen asks
     * for first; whatever the user answers, it then calls [locatePhoto].
     */
    val photoToLocate: String?
        get() = photo.uri.takeIf { locationStatus == LocationStatus.AwaitingPermission }

    /**
     * Makes the photo at [uri], chosen from the camera roll, the post's photo, to be located
     * afresh unless it already is. Ignored while it uploads.
     */
    fun choosePhoto(uri: String) {
        clearMessage()
        replacePhoto { photo.chooseFromCameraRoll(uri) }
    }

    // Runs [choose], and if it makes another photo the post's, forgets the location of the one it
    // replaced, so that the new one is located instead of taking that one's.
    private fun replacePhoto(choose: () -> Unit) {
        val replacedUri = photo.uri
        choose()
        if (photo.uri != replacedUri) {
            forgetLocation()
        }
    }

    /** Clears the camera screen's message, as the user does something new there. */
    fun clearMessage() {
        changeMessage(null)
    }

    private fun changeMessage(message: CameraMessage?) {
        cameraMessage = message
        savedStateHandle[CAMERA_MESSAGE_KEY] = message
    }

    /** Tells the user that the camera roll, which the screen tried to open, couldn't be opened. */
    fun onCameraRollFailed() {
        changeMessage(CameraMessage.CAMERA_ROLL_FAILED)
    }

    /**
     * Prepares a temporary file off the main thread for the in-app camera to save a picture into.
     * Ignored while a capture or upload is already running.
     */
    fun requestPhotoCapture() {
        if (!canTakePicture) {
            return
        }

        clearMessage()
        val request = CaptureStatus.CreatingFile()
        captureStatus = request
        viewModelScope.launch {
            try {
                captureFileCreated(request, cameraFileStore.create())
            } catch (error: IOException) {
                Log.e("PostViewModel", "Could not create camera photo file", error)
                captureFileNotCreated(request)
            }
        }
    }

    // Hands [file] to the camera screen to take the picture into, or deletes it if [request] was
    // cancelled meanwhile.
    private fun captureFileCreated(request: CaptureStatus.CreatingFile, file: CameraFile) {
        if (captureStatus == request) {
            captureStatus = CaptureStatus.Capturing(file)
        } else {
            cameraFileStore.discard(file.path)
        }
    }

    private fun captureFileNotCreated(request: CaptureStatus.CreatingFile) {
        if (captureStatus == request) {
            failCapture()
        }
    }

    private fun failCapture() {
        captureStatus = CaptureStatus.Idle
        changeMessage(CameraMessage.CAPTURE_FAILED)
    }

    /**
     * Makes [file], which the in-app camera saved a picture into, the post's photo, to be
     * located afresh. It's deleted instead while the photo uploads, and when it's not the file of
     * the running capture, which was cancelled.
     */
    fun onPhotoCaptured(file: CameraFile) {
        if (captureStatus != CaptureStatus.Capturing(file)) {
            cameraFileStore.discard(file.path)
            return
        }

        captureStatus = CaptureStatus.Idle
        replacePhoto { photo.chooseCameraPicture(file) }
    }

    /**
     * Marks the in-app capture into [file] as failed, unless it was cancelled, and deletes the
     * unused file.
     */
    fun onCaptureFailed(file: CameraFile) {
        if (captureStatus == CaptureStatus.Capturing(file)) {
            failCapture()
        }
        cameraFileStore.discard(file.path)
    }

    /**
     * Cancels the in-app capture, for when the camera screen that would take it leaves: deletes
     * its file, or the file still being created once it is, so that the screen shown next doesn't
     * take a picture nobody asked it for. A picture saved into the file afterwards is deleted.
     */
    fun cancelPhotoCapture() {
        (captureStatus as? CaptureStatus.Capturing)?.let { cameraFileStore.discard(it.file.path) }
        if (isCapturing) {
            captureStatus = CaptureStatus.Idle
        }
    }

    /** Forgets the photo, to take another. Ignored while it uploads. */
    fun retakePhoto() {
        if (isUploading) {
            return
        }

        clearMessage()
        forgetPhoto()
    }

    // Leaves no photo chosen and forgets its location, so that the photo chosen next is located
    // afresh, even if it's the same one.
    private fun forgetPhoto() {
        forgetLocation()
        photo.clear()
    }

    private fun forgetLocation() {
        locateJob?.cancel()
        locationStatus = LocationStatus.AwaitingPermission
    }

    override fun onCleared() {
        cancelPhotoCapture()
        super.onCleared()
    }

    /** Stops asking to find [photoToLocate], whose permissions the screen has asked for. */
    fun locationPermissionsRequested() {
        if (locationStatus == LocationStatus.AwaitingPermission) {
            locationStatus = LocationStatus.NeedsPin
        }
    }

    /**
     * Forgets the previous location and looks for where the photo at [photoUri] was taken: where
     * the device is for a photo just taken with the camera, or what the photo's own GPS tags
     * say. Ignored while there's no photo.
     */
    fun locatePhoto() {
        val uri = photo.uri ?: return
        val capturedInApp = photo.isFromCamera
        locateJob?.cancel()
        locationStatus = LocationStatus.Locating
        locateJob = viewModelScope.launch {
            val fix = photoLocator.locate(uri, capturedInApp)
            locationStatus = fix?.let { LocationStatus.Located(it) } ?: LocationStatus.NeedsPin
        }
    }

    /** Sets the post's location to [point], which the user picked on the map. */
    fun pickLocation(point: GeoPoint) {
        locateJob?.cancel()
        locationStatus = LocationStatus.Located(LocationFix(point, LocationSource.MANUAL))
    }

    /** Uploads the photo with [animalType] and [confidence]. */
    fun uploadPhoto(caption: String, animalType: String, confidence: Int?) {
        uploadPhoto(
            caption,
            animalType.takeIf { it.isNotBlank() }?.let { AnimalSuggestion(it, "") },
            confidence
        )
    }

    /**
     * Uploads the photo at [photoUri] without its location tags and shares it as a post where
     * [locationStatus] says it was taken, by the logged-in user, then forgets the photo. Ignored
     * while one runs, while [photoUri] is null, or until the location is known. Fails if nobody
     * is logged in.
     *
     * A blank [animalType] posts a photo of an animal the user doesn't know, which asks others
     * what it is; [confidence], which is about a named animal, is then left out.
     */
    fun uploadPhoto(caption: String, animal: AnimalSuggestion?, confidence: Int?) {
        val uri = photo.uri
        val point = (locationStatus as? LocationStatus.Located)?.fix?.point
        if (isUploading || uri == null || point == null) {
            return
        }

        latestShareStatus = ShareStatus.Uploading
        photo.lock()

        viewModelScope.launch {
            try {
                sharePost(
                    photo = LocationFreePhoto(uri),
                    findAuthorUid = { accountRepository.loggedInUid.value },
                    addPost = { uploadedUrl, authorUid ->
                        postRepository.addPost(
                            newPost(
                                uploadedUrl,
                                point,
                                authorUid,
                                caption,
                                animal,
                                confidence
                            )
                        )
                    }
                )
                forgetSharedPhoto()
            } catch (error: NobodyLoggedInException) {
                Log.e("PostViewModel", "Nobody is logged in, so the post can't be shared", error)
                latestShareStatus = ShareStatus.Failed(uri)
            } catch (error: PhotoUploadException) {
                Log.e("PostViewModel", "Photo upload failed", error)
                latestShareStatus = ShareStatus.Failed(uri)
            } catch (error: FirebaseException) {
                Log.e("PostViewModel", "Could not save the post", error)
                latestShareStatus = ShareStatus.Failed(uri)
            } finally {
                photo.unlock()
            }
        }
    }

    // The photo at [photoUri], which the repository uploads without its location tags.
    private inner class LocationFreePhoto(private val photoUri: String) : PostPhoto {
        override suspend fun upload(): String = photoRepository.uploadPhoto(photoUri)

        override suspend fun delete(photoUrl: String) {
            photoRepository.deleteUnusedPhoto(photoUrl)
        }
    }

    // Forgets the photo, now shared, and tells the user it was.
    private fun forgetSharedPhoto() {
        latestShareStatus = ShareStatus.Idle
        changeMessage(CameraMessage.POST_SHARED)
        forgetPhoto()
    }

    private fun newPost(
        photoUrl: String,
        point: GeoPoint,
        authorUid: String,
        caption: String,
        animal: AnimalSuggestion?,
        confidence: Int?
    ): Post = Post(
        id = UUID.randomUUID().toString(),
        authorUid = authorUid,
        locationName = "",
        latitude = point.latitude,
        longitude = point.longitude,
        imageUri = photoUrl,
        caption = caption,
        likeCount = 0,
        commentCount = 0,
        isLiked = false,
        isBookmarked = false,
        // Firestore replaces this with the time it receives the post.
        timestamp = Instant.now(),
        animalType = animal?.name.orEmpty(),
        confidence = confidence.takeIf { !animal?.name.isNullOrBlank() },
        iconicTaxonName = animal?.iconicTaxonName.orEmpty()
    )

    /** Creates ViewModels using the app's shared repositories. */
    companion object {
        /** Supplies the repositories and helpers it needs from the application container. */
        val factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as TweeterApplication
                val cameraFileStore = application.container.cameraFileStore
                val savedStateHandle = createSavedStateHandle()
                val photo = ChosenPhoto(cameraFileStore, savedStateHandle)
                PostViewModel(
                    photoRepository = application.container.photoRepository,
                    postRepository = application.container.postRepository,
                    accountRepository = application.container.accountRepository,
                    photoLocator = PhotoLocator(
                        readExif = { ExifLocationReader(application).read(Uri.parse(it)) },
                        currentDeviceFix =
                            application.container.deviceLocationProvider::getAndSaveCurrentFix,
                        ioDispatcher = Dispatchers.IO
                    ),
                    photo = photo,
                    cameraFileStore = cameraFileStore,
                    savedStateHandle = savedStateHandle
                )
            }
        }
    }
}
