package com.enoogo.imnotstudying;

import android.annotation.SuppressLint;
import android.content.*;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.util.Size;
import android.view.Surface;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.util.*;
import java.util.function.IntConsumer;

/** One tap owns one short-lived callback thread and one still capture. */
final class CameraCapture {
  private final Context context;
  private final boolean front;
  private final String quality;
  private final int rotation;
  private final IntConsumer callback;
  private final HandlerThread thread = new HandlerThread("INS-photo");
  private Handler worker;
  private CameraDevice camera;
  private CameraCaptureSession session;
  private ImageReader jpeg, meter;
  private CameraCharacteristics info;
  private int orientation;
  private boolean done, requested;

  CameraCapture(Context c, boolean front, String quality, int rotation, IntConsumer callback) {
    this.context = c.getApplicationContext();
    this.front = front;
    this.quality = quality;
    this.rotation = rotation;
    this.callback = callback;
  }

  void start() {
    thread.start();
    worker = new Handler(thread.getLooper());
    worker.post(this::open);
    worker.postDelayed(() -> finish(R.string.camera_timeout), 15000);
  }

  void cancel() {
    worker.post(() -> finish(0));
  }

  @SuppressLint("MissingPermission")
  private void open() {
    if (!AppPrefs.permitted(context)) {
      finish(R.string.camera_retry);
      return;
    }
    try {
      CameraManager manager = context.getSystemService(CameraManager.class);
      int facing =
          front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
      for (String id : manager.getCameraIdList()) {
        info = manager.getCameraCharacteristics(id);
        if (!Objects.equals(facing, info.get(CameraCharacteristics.LENS_FACING))) continue;
        StreamConfigurationMap map =
            info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null) continue;
        Size[] sizes = map.getOutputSizes(ImageFormat.JPEG);
        if (sizes == null || sizes.length == 0) continue;
        Arrays.sort(sizes, Comparator.comparingLong(CameraCapture::area).reversed());
        int choice =
            switch (quality) {
              case "standard" -> 2;
              case "high" -> 1;
              default -> 0;
            };
        Size size = sizes[Math.min(choice, sizes.length - 1)];
        Integer sensor = info.get(CameraCharacteristics.SENSOR_ORIENTATION);
        orientation =
            ((sensor == null ? 0 : sensor) + (front ? 1 : -1) * rotation * 90 + 360) % 360;
        jpeg = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.JPEG, 2);
        jpeg.setOnImageAvailableListener(this::onImage, worker);
        // A short exposure/focus pass without a display surface avoids shooting a dark first frame.
        Size[] yuv = map.getOutputSizes(ImageFormat.YUV_420_888);
        if (yuv != null)
          Arrays.stream(yuv)
              .filter(s -> s.getWidth() <= 640 && s.getHeight() <= 480)
              .max(Comparator.comparingLong(CameraCapture::area))
              .ifPresent(
                  s -> {
                    meter =
                        ImageReader.newInstance(
                            s.getWidth(), s.getHeight(), ImageFormat.YUV_420_888, 2);
                    meter.setOnImageAvailableListener(
                        r -> {
                          if (done) return;
                          try (Image ignored = r.acquireLatestImage()) {
                            /* discard metering frames */
                          }
                        },
                        worker);
                  });
        manager.openCamera(
            id,
            command -> worker.post(command),
            new CameraDevice.StateCallback() {
              @Override
              public void onOpened(CameraDevice device) {
                if (done) {
                  device.close();
                  return;
                }
                camera = device;
                configure();
              }

              @Override
              public void onDisconnected(CameraDevice device) {
                device.close();
                finish(R.string.camera_error);
              }

              @Override
              public void onError(CameraDevice device, int error) {
                Log.w("INS", "Camera device error " + error);
                device.close();
                finish(
                    error == ERROR_CAMERA_IN_USE || error == ERROR_MAX_CAMERAS_IN_USE
                        ? R.string.camera_busy
                        : R.string.camera_error);
              }
            });
        return;
      }
      finish(R.string.no_camera);
    } catch (CameraAccessException | RuntimeException e) {
      fail(e);
    }
  }

  private static long area(Size size) {
    return (long) size.getWidth() * size.getHeight();
  }

  private void configure() {
    try {
      ArrayList<OutputConfiguration> outputs = new ArrayList<>();
      outputs.add(new OutputConfiguration(jpeg.getSurface()));
      if (meter != null) outputs.add(new OutputConfiguration(meter.getSurface()));
      camera.createCaptureSession(
          new SessionConfiguration(
              SessionConfiguration.SESSION_REGULAR,
              outputs,
              command -> worker.post(command),
              new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                  if (done) {
                    s.close();
                    return;
                  }
                  session = s;
                  if (meter == null) capture();
                  else measure();
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                  s.close();
                  if (done) return;
                  if (meter == null) {
                    finish(R.string.camera_error);
                    return;
                  }
                  // Some cameras allow their largest JPEG size only as a single stream.
                  meter.close();
                  meter = null;
                  configure();
                }
              }));
    } catch (CameraAccessException | RuntimeException e) {
      fail(e);
    }
  }

  private CaptureRequest.Builder request(int template, Surface output)
      throws CameraAccessException {
    CaptureRequest.Builder b = camera.createCaptureRequest(template);
    b.addTarget(output);
    int[] modes = info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
    if (modes != null)
      for (int mode : modes) {
        if (mode == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
          b.set(CaptureRequest.CONTROL_AF_MODE, mode);
      }
    return b;
  }

  private void measure() {
    try {
      CaptureRequest.Builder b = request(CameraDevice.TEMPLATE_PREVIEW, meter.getSurface());
      session.setRepeatingRequest(
          b.build(),
          new CameraCaptureSession.CaptureCallback() {
            @Override
            public void onCaptureCompleted(
                CameraCaptureSession s, CaptureRequest req, TotalCaptureResult result) {
              Integer ae = result.get(CaptureResult.CONTROL_AE_STATE);
              Integer af = result.get(CaptureResult.CONTROL_AF_STATE);
              if (!Objects.equals(ae, CaptureResult.CONTROL_AE_STATE_SEARCHING)
                  && !Objects.equals(af, CaptureResult.CONTROL_AF_STATE_PASSIVE_SCAN)) capture();
            }
          },
          worker);
      worker.postDelayed(this::capture, 750);
    } catch (CameraAccessException | RuntimeException e) {
      fail(e);
    }
  }

  private void capture() {
    if (done || requested) return;
    requested = true;
    try {
      if (meter != null) session.stopRepeating();
      CaptureRequest.Builder b = request(CameraDevice.TEMPLATE_STILL_CAPTURE, jpeg.getSurface());
      b.set(CaptureRequest.JPEG_ORIENTATION, orientation);
      b.set(CaptureRequest.JPEG_QUALITY, (byte) 100);
      session.capture(
          b.build(),
          new CameraCaptureSession.CaptureCallback() {
            @Override
            public void onCaptureFailed(
                CameraCaptureSession s, CaptureRequest r, CaptureFailure failure) {
              Log.w("INS", "Capture failed: " + failure.getReason());
              finish(R.string.camera_error);
            }
          },
          worker);
    } catch (CameraAccessException | RuntimeException e) {
      fail(e);
    }
  }

  private void onImage(ImageReader reader) {
    if (done) return;
    try (Image image = reader.acquireNextImage()) {
      if (image == null) return;
      save(image.getPlanes()[0].getBuffer());
    } catch (IOException | RuntimeException e) {
      Log.e("INS", "Could not save JPEG", e);
      finish(R.string.save_error);
      return;
    }
    finish(0);
  }

  private void save(ByteBuffer buffer) throws IOException {
    if (buffer.remaining() < 2) throw new IOException("Empty JPEG");
    ContentResolver resolver = context.getContentResolver();
    ContentValues values = new ContentValues();
    values.put(MediaStore.Images.Media.DISPLAY_NAME, "INS_" + System.currentTimeMillis() + ".jpg");
    values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
    values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/INS");
    values.put(MediaStore.Images.Media.IS_PENDING, 1);
    Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
    if (uri == null) throw new IOException("Could not create image");
    boolean published = false;
    try {
      try (OutputStream out = resolver.openOutputStream(uri, "w")) {
        if (out == null) throw new IOException("Could not open image");
        WritableByteChannel channel = Channels.newChannel(out);
        while (buffer.hasRemaining()) channel.write(buffer);
      }
      values.clear();
      values.put(MediaStore.Images.Media.IS_PENDING, 0);
      if (resolver.update(uri, values, null, null) != 1)
        throw new IOException("Could not publish image");
      published = true;
    } finally {
      if (!published) resolver.delete(uri, null, null);
    }
  }

  private void fail(Exception e) {
    Log.e("INS", "Camera capture failed", e);
    finish(e instanceof SecurityException ? R.string.camera_retry : R.string.camera_error);
  }

  private void finish(int error) {
    if (done) return;
    done = true;
    if (session != null) session.close();
    if (camera != null) camera.close();
    if (jpeg != null) jpeg.close();
    if (meter != null) meter.close();
    thread.quitSafely();
    new Handler(Looper.getMainLooper()).post(() -> callback.accept(error));
  }
}
