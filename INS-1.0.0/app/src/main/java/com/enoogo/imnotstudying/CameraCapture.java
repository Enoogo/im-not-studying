package com.enoogo.imnotstudying;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.*;

final class CameraCapture {
    static void take(Context context) { new Worker(context.getApplicationContext()).start(); }

    private static final class Worker extends Thread {
        private final Context context;
        private CameraDevice camera;
        Worker(Context c) { context = c; }

        @Override public void run() {
            ImageReader reader = null;
            try {
                CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                String cameraId = findCamera(manager);
                if (cameraId == null) return;
                CameraCharacteristics characteristics = manager.getCameraCharacteristics(cameraId);
                android.hardware.camera2.params.StreamConfigurationMap map =
                        characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                Size[] sizes = map == null ? null : map.getOutputSizes(ImageFormat.JPEG);
                if (sizes == null || sizes.length == 0) return;
                Arrays.sort(sizes, (a, b) -> Long.compare((long)b.getWidth()*b.getHeight(), (long)a.getWidth()*a.getHeight()));
                String quality = AppPrefs.get(context).getString("quality", "max");
                int index = "high".equals(quality) ? Math.min(1, sizes.length - 1)
                        : "standard".equals(quality) ? Math.min(2, sizes.length - 1) : 0;
                Size size = sizes[index];
                reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.JPEG, 2);
                final ImageReader imageReader = reader;
                reader.setOnImageAvailableListener(r -> {
                    try (Image image = r.acquireLatestImage()) {
                        if (image != null) save(image);
                    } catch (Exception ignored) {}
                }, new Handler(Looper.getMainLooper()));
                final Object opened = new Object();
                manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                    @Override public void onOpened(CameraDevice device) {
                        camera = device;
                        try {
                            device.createCaptureSession(Collections.singletonList(imageReader.getSurface()),
                                    new CameraCaptureSession.StateCallback() {
                                @Override public void onConfigured(CameraCaptureSession session) {
                                    try {
                                        CaptureRequest.Builder builder =
                                                device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                        builder.addTarget(imageReader.getSurface());
                                        builder.set(CaptureRequest.CONTROL_AF_MODE,
                                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                        session.capture(builder.build(), new CameraCaptureSession.CaptureCallback() {},
                                                new Handler(Looper.getMainLooper()));
                                    } catch (Exception ignored) { closeCamera(); }
                                }
                                @Override public void onConfigureFailed(CameraCaptureSession session) { closeCamera(); }
                            }, new Handler(Looper.getMainLooper()));
                        } catch (Exception ignored) { closeCamera(); }
                        synchronized (opened) { opened.notifyAll(); }
                    }
                    @Override public void onDisconnected(CameraDevice device) { device.close(); }
                    @Override public void onError(CameraDevice device, int error) { device.close(); }
                }, new Handler(Looper.getMainLooper()));
                synchronized (opened) { if (camera == null) opened.wait(2500); }
                Thread.sleep(1200);
            } catch (Exception ignored) {
            } finally {
                closeCamera();
                if (reader != null) reader.close();
            }
        }

        private String findCamera(CameraManager manager) throws Exception {
            boolean front = AppPrefs.get(context).getBoolean("front_camera", false);
            for (String id : manager.getCameraIdList()) {
                Integer facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                if (facing != null && ((front && facing == CameraCharacteristics.LENS_FACING_FRONT)
                        || (!front && facing == CameraCharacteristics.LENS_FACING_BACK))) return id;
            }
            return null;
        }

        private void closeCamera() {
            if (camera != null) { try { camera.close(); } catch (Exception ignored) {} camera = null; }
        }

        private void save(Image image) throws Exception {
            byte[] bytes = new byte[image.getPlanes()[0].getBuffer().remaining()];
            image.getPlanes()[0].getBuffer().get(bytes);
            String name = "INS_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/INS");
            Uri uri = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri != null) try (OutputStream output = context.getContentResolver().openOutputStream(uri)) {
                if (output != null) output.write(bytes);
            }
        }
    }
}
