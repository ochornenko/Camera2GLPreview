package com.media.camera.preview.render;

import android.opengl.GLSurfaceView;

import java.util.concurrent.atomic.AtomicReference;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GLVideoRenderer extends VideoRenderer implements GLSurfaceView.Renderer {

    private final AtomicReference<Frame> mPendingFrame = new AtomicReference<>();
    private GLSurfaceView mGLSurface;

    public GLVideoRenderer() {
        create(Type.GL_YUV420_FILTER.getValue());
    }

    public void init(GLSurfaceView glSurface) {
        mGLSurface = glSurface;
        // Create an OpenGL ES 2 context.
        mGLSurface.setEGLContextClientVersion(2);
        mGLSurface.setRenderer(this);
        mGLSurface.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
    }

    public void onResume() {
        mGLSurface.onResume();
    }

    public void onPause() {
        mGLSurface.onPause();
    }

    @Override
    public void destroyRenderer() {
        // Native GL resources must be released on the GL thread, serialized with render().
        mGLSurface.queueEvent(this::destroy);
    }

    @Override
    public void drawVideoFrame(byte[] data, int width, int height, int rotation, boolean mirror) {
        // Only the latest frame is kept, so frames are dropped if the GL thread falls behind.
        Frame dropped = mPendingFrame.getAndSet(new Frame(data, width, height, rotation, mirror));
        if (dropped != null) {
            recycleFrame(dropped.data);
        }
        requestRender();
    }

    public void setVideoParameters(int params) {
        mGLSurface.queueEvent(() -> setParameters(params));
        requestRender();
    }

    public int getVideoParameters() {
        return getParameters();
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        Frame frame = mPendingFrame.getAndSet(null);
        if (frame != null) {
            draw(frame.data, frame.width, frame.height, frame.rotation, frame.mirror);
            recycleFrame(frame.data);
        }
        render();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        init(null, null, width, height);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {

    }

    private void requestRender() {
        if (mGLSurface != null) {
            mGLSurface.requestRender();
        }
    }

    private static class Frame {
        final byte[] data;
        final int width;
        final int height;
        final int rotation;
        final boolean mirror;

        Frame(byte[] data, int width, int height, int rotation, boolean mirror) {
            this.data = data;
            this.width = width;
            this.height = height;
            this.rotation = rotation;
            this.mirror = mirror;
        }
    }
}
