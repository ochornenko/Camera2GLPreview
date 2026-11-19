package com.media.camera.preview.capture;

/**
 * Takes back frame buffers once the renderer no longer reads them, so they can be reused.
 */
public interface FrameBufferPool {
    void recycle(byte[] buffer);
}
