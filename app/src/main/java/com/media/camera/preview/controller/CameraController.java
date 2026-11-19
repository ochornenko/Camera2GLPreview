package com.media.camera.preview.controller;

import static androidx.core.content.ContextCompat.checkSelfPermission;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import androidx.annotation.NonNull;
import android.util.Log;
import android.util.Size;
import android.util.SparseIntArray;
import android.view.Display;
import android.view.Surface;

import com.media.camera.preview.capture.PreviewFrameHandler;
import com.media.camera.preview.capture.VideoCapture;
import com.media.camera.preview.render.VideoRenderer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class CameraController implements PreviewFrameHandler {
    private static final String TAG = CameraController.class.getSimpleName();
    private static final int IMAGE_BUFFER_SIZE = 3;

    private static final SparseIntArray ORIENTATIONS = new SparseIntArray();

    static {
        ORIENTATIONS.append(Surface.ROTATION_0, 90);
        ORIENTATIONS.append(Surface.ROTATION_90, 0);
        ORIENTATIONS.append(Surface.ROTATION_180, 270);
        ORIENTATIONS.append(Surface.ROTATION_270, 180);
    }

    private final Context mContext;
    private final VideoRenderer mVideoRenderer;
    private final VideoCapture mVideoCapture;
    private final Semaphore mCameraOpenCloseLock = new Semaphore(1);
    private volatile boolean mOpenPending = false;
    private CameraCaptureSession mCaptureSession;
    private CameraDevice mCameraDevice;
    private String mCameraId;
    private int mFacing = CameraCharacteristics.LENS_FACING_FRONT;
    private Handler mBackgroundHandler;
    private HandlerThread mBackgroundThread;
    private ImageReader mImageReader;
    private Integer mSensorOrientation;
    private List<Size> mOutputSizes = new ArrayList<>();
    private Size mPreviewSize;
    private int mWidth = 0;
    private int mHeight = 0;

    public CameraController(Context context, VideoRenderer videoRenderer) {
        mContext = context;
        mVideoRenderer = videoRenderer;
        mVideoCapture = new VideoCapture(this);
        mVideoRenderer.setFrameBufferPool(mVideoCapture);
    }

    @Override
    public void onPreviewFrame(byte[] data, int width, int height) {
        mVideoRenderer.drawVideoFrame(data, width, height, getOrientation(), isMirrored());
    }

    public List<Size> getOutputSizes() {
        return mOutputSizes;
    }

    public void initialize(int width, int height) {
        mWidth = width;
        mHeight = height;

        closeCamera();
        setupCameraId(mFacing);

        mPreviewSize = getOptimalPreviewSize(width, height);

        openCamera();
    }

    public void destroy() {
        mVideoRenderer.destroyRenderer();
    }

    public void startCamera() {
        startBackgroundThread();
    }

    public void stopCamera() {
        closeCamera();
        stopBackgroundThread();
    }

    public void changeSize(Size size) {
        mPreviewSize = size;

        stopCamera();
        startCamera();
        openCamera();
    }

    public void switchCamera() {
        boolean isFront = mFacing == CameraCharacteristics.LENS_FACING_FRONT;

        stopCamera();
        setupCameraId(isFront ? CameraCharacteristics.LENS_FACING_BACK : CameraCharacteristics.LENS_FACING_FRONT);

        mPreviewSize = getOptimalPreviewSize(mWidth, mHeight);

        startCamera();
        openCamera();
    }

    /**
     * Opens the camera.
     */
    public void openCamera() {
        if (checkSelfPermission(mContext, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        if (mCameraId == null || mPreviewSize == null) {
            Log.e(TAG, "No camera available");
            return;
        }

        mImageReader = ImageReader.newInstance(mPreviewSize.getWidth(), mPreviewSize.getHeight(), ImageFormat.YUV_420_888, IMAGE_BUFFER_SIZE);
        mImageReader.setOnImageAvailableListener(mVideoCapture, mBackgroundHandler);

        Log.i(TAG, "openCamera");

        CameraManager manager = (CameraManager) mContext.getSystemService(Context.CAMERA_SERVICE);
        try {
            if (!mCameraOpenCloseLock.tryAcquire(2500, TimeUnit.MILLISECONDS)) {
                throw new RuntimeException("Time out waiting to lock camera opening.");
            }
            mOpenPending = true;
            manager.openCamera(mCameraId, mStateCallback, mBackgroundHandler);
        } catch (CameraAccessException | IllegalArgumentException | SecurityException e) {
            Log.e(TAG, "Cannot access the camera " + e);
            releaseOpenLock();
        } catch (InterruptedException e) {
            throw new RuntimeException("Interrupted while trying to lock camera opening.", e);
        }
    }

    /**
     * Closes the current {@link CameraDevice}.
     */
    public void closeCamera() {
        try {
            mCameraOpenCloseLock.acquire();
            if (null != mCaptureSession) {
                mCaptureSession.close();
                mCaptureSession = null;
            }
            if (null != mCameraDevice) {
                mCameraDevice.close();
                mCameraDevice = null;
            }
            if (null != mImageReader) {
                mImageReader.close();
                mImageReader = null;
            }
        } catch (InterruptedException e) {
            throw new RuntimeException("Interrupted while trying to lock camera closing.", e);
        } finally {
            mCameraOpenCloseLock.release();
        }

        Log.i(TAG, "closeCamera");
    }

    /**
     * Starts a background thread and its {@link Handler}.
     */
    public void startBackgroundThread() {
        mBackgroundThread = new HandlerThread("CameraBackground");
        mBackgroundThread.start();
        mBackgroundHandler = new Handler(mBackgroundThread.getLooper());
    }

    /**
     * Stops the background thread and its {@link Handler}.
     */
    public void stopBackgroundThread() {
        mBackgroundThread.quitSafely();
        try {
            mBackgroundThread.join();
            mBackgroundThread = null;
            mBackgroundHandler = null;
        } catch (InterruptedException e) {
            Log.e(TAG, "stopBackgroundThread " + e);
        }
    }

    private CaptureRequest createCaptureRequest() {
        if (null == mCameraDevice) return null;
        try {
            CaptureRequest.Builder builder = mCameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            builder.addTarget(mImageReader.getSurface());
            return builder.build();
        } catch (CameraAccessException e) {
            Log.e(TAG, "createCaptureRequest " + e);
            return null;
        }
    }

    /**
     * {@link CameraDevice.StateCallback} is called when {@link CameraDevice} changes its state.
     */
    private final CameraDevice.StateCallback mStateCallback = new CameraDevice.StateCallback() {

        @Override
        public void onOpened(@NonNull CameraDevice cameraDevice) {
            // This method is called when the camera is opened.  We start camera preview here.
            mCameraDevice = cameraDevice;
            releaseOpenLock();
            createCaptureSession();
        }

        @Override
        public void onDisconnected(@NonNull CameraDevice cameraDevice) {
            releaseOpenLock();
            cameraDevice.close();
            mCameraDevice = null;
        }

        @Override
        public void onError(@NonNull CameraDevice cameraDevice, int error) {
            releaseOpenLock();
            cameraDevice.close();
            mCameraDevice = null;
        }
    };

    /**
     * Releases the lock taken in {@link #openCamera()} once; later disconnect or error
     * callbacks for an already opened camera must not release it again.
     */
    private void releaseOpenLock() {
        if (mOpenPending) {
            mOpenPending = false;
            mCameraOpenCloseLock.release();
        }
    }

    private void createCaptureSession() {
        try {
            if (null == mCameraDevice || null == mImageReader) return;
            final Handler handler = mBackgroundHandler;
            SessionConfiguration config = new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,
                    Collections.singletonList(new OutputConfiguration(mImageReader.getSurface())),
                    handler::post, sessionStateCallback);
            mCameraDevice.createCaptureSession(config);
        } catch (CameraAccessException e) {
            Log.e(TAG, "createCaptureSession " + e);
        }
    }

    /**
     * Creates a new {@link CameraCaptureSession} for camera preview.
     */
    private final CameraCaptureSession.StateCallback sessionStateCallback = new CameraCaptureSession.StateCallback() {
        @Override
        public void onConfigured(@NonNull CameraCaptureSession session) {
            mCaptureSession = session;
            try {
                CaptureRequest captureRequest = createCaptureRequest();
                if (captureRequest != null) {
                    session.setRepeatingRequest(captureRequest, null, mBackgroundHandler);
                } else {
                    Log.e(TAG, "captureRequest is null");
                }
            } catch (CameraAccessException e) {
                Log.e(TAG, "onConfigured " + e);
            }
        }

        @Override
        public void onConfigureFailed(@NonNull CameraCaptureSession session) {
            Log.e(TAG, "onConfigureFailed");
        }
    };

    public Size getOptimalPreviewSize(int w, int h) {
        // Output sizes are in sensor orientation, so compare against the view rotated the same way.
        if (mSensorOrientation != null && getOrientation() % 180 != 0) {
            int tmp = w;
            w = h;
            h = tmp;
        }

        // Use a very small tolerance because we want an exact match.
        final double ASPECT_TOLERANCE = 0.1;
        double targetRatio = (double) w / h;
        if (mOutputSizes == null)
            return null;

        Size optimalSize = null;

        // Start with max value and refine as we iterate over available preview sizes. This is the
        // minimum difference between view and camera height.
        double minDiff = Double.MAX_VALUE;

        // Try to find a preview size that matches aspect ratio and the target view size.
        // Iterate over all available sizes and pick the largest size that can fit in the view and
        // still maintain the aspect ratio.
        for (Size size : mOutputSizes) {
            double ratio = (double) size.getWidth() / size.getHeight();
            if (Math.abs(ratio - targetRatio) > ASPECT_TOLERANCE)
                continue;
            if (Math.abs(size.getHeight() - h) < minDiff) {
                optimalSize = size;
                minDiff = Math.abs(size.getHeight() - h);
            }
        }

        // Cannot find preview size that matches the aspect ratio, ignore the requirement
        if (optimalSize == null) {
            for (Size size : mOutputSizes) {
                if (Math.abs(size.getHeight() - h) < minDiff) {
                    optimalSize = size;
                    minDiff = Math.abs(size.getHeight() - h);
                }
            }
        }

        return optimalSize;
    }

    private void setupCameraId(int lensFacing) {
        CameraManager manager = (CameraManager) mContext.getSystemService(Context.CAMERA_SERVICE);
        try {
            String[] cameraIds = manager.getCameraIdList();
            String selectedId = null;
            for (String cameraId : cameraIds) {
                Integer facing = manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == lensFacing) {
                    selectedId = cameraId;
                    break;
                }
            }
            if (selectedId == null && cameraIds.length > 0) {
                selectedId = cameraIds[0];
            }
            if (selectedId == null) {
                mCameraId = null;
                return;
            }

            CameraCharacteristics characteristics = manager.getCameraCharacteristics(selectedId);
            StreamConfigurationMap streamConfigs = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            mOutputSizes = streamConfigs != null
                    ? Arrays.asList(streamConfigs.getOutputSizes(ImageFormat.YUV_420_888))
                    : new ArrayList<>();
            mSensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
            Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
            mFacing = facing != null ? facing : lensFacing;
            mCameraId = selectedId;
        } catch (CameraAccessException e) {
            Log.e(TAG, "Cannot access the camera." + e);
        }
    }

    @SuppressWarnings("deprecation")
    private int getOrientation() {
        Display display = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? mContext.getDisplay()
                : ((Activity) mContext).getWindowManager().getDefaultDisplay();
        int rotation = display.getRotation();
        return (ORIENTATIONS.get(rotation) + mSensorOrientation + 270) % 360;
    }

    private boolean isMirrored() {
        return mFacing == CameraCharacteristics.LENS_FACING_FRONT;
    }
}
