package app.ij.mlwithtensorflowlite;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.util.Size;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CameraActivity extends AppCompatActivity {

    private PreviewView previewView;
    private OverlayView overlayView;
    private ExecutorService analysisExecutor;
    private ImageCapture imageCapture = null;
    private File outputDirectory;
    private ONNXHelper onnxHelper;
    private YuvToRgbConverter yuvConverter;
    private boolean isAnalyzing = false;
    private static final float DETECTION_THRESHOLD = 0.10f;
    private static final String MODEL_NAME = "unet_model_single.onnx";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera);

        previewView = findViewById(R.id.previewView);
        overlayView = findViewById(R.id.overlayView);
        outputDirectory = getOutputDirectory();

        // 1. Initialize your ONNX Helper
        try {
            onnxHelper = new ONNXHelper(this, MODEL_NAME);
            Toast.makeText(this, "ONNX model loaded successfully", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "ONNX model failed to load: " + e.getMessage(), Toast.LENGTH_LONG).show();
            e.printStackTrace();
            finish();
            return;
        }

        // 2. Initialize the YUV to RGB Converter
        yuvConverter = new YuvToRgbConverter(this);

        analysisExecutor = Executors.newSingleThreadExecutor();
        startCamera();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setTargetRotation(previewView.getDisplay().getRotation())
                        .build();

                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new Size(256, 256))
                        .setTargetRotation(previewView.getDisplay().getRotation())
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                imageAnalysis.setAnalyzer(analysisExecutor, imageProxy -> {
                    if (isAnalyzing) {
                        imageProxy.close();
                        return;
                    }
                    isAnalyzing = true;

                    Bitmap bitmap = null;
                    try {
                        bitmap = imageProxyToBitmap(imageProxy);
                    } catch (Exception e) {
                        Log.e("CameraActivity", "Error converting ImageProxy to Bitmap", e);
                    } finally {
                        imageProxy.close();
                    }

                    if (bitmap != null) {
                        runModelInference(bitmap);
                    } else {
                        isAnalyzing = false;
                    }
                });

                CameraSelector cameraSelector = new CameraSelector.Builder()
                        .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                        .build();

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        this,
                        cameraSelector,
                        preview,
                        imageAnalysis,
                        imageCapture
                );

            } catch (ExecutionException | InterruptedException e) {
                Toast.makeText(this, "Error starting camera: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private Bitmap imageProxyToBitmap(ImageProxy imageProxy) {
        Bitmap rgbBitmap = Bitmap.createBitmap(
                imageProxy.getWidth(),
                imageProxy.getHeight(),
                Bitmap.Config.ARGB_8888
        );
        yuvConverter.yuvToRgb(imageProxy, rgbBitmap);
        Bitmap modelInputBitmap = Bitmap.createScaledBitmap(rgbBitmap, 256, 256, true);
        rgbBitmap.recycle();
        return modelInputBitmap;
    }

    private void runModelInference(Bitmap inputBitmap) {
        new Thread(() -> {
            // Show toast on UI thread
            runOnUiThread(() -> {
                Toast.makeText(CameraActivity.this, "Auto-capturing...", Toast.LENGTH_SHORT).show();
            });

            // Use the ONNXHelper for segmentation
            ONNXHelper.SegResult result = onnxHelper.segmentLeaf(inputBitmap);

            runOnUiThread(() -> {
                // Check for null result
                if (result == null) {
                    Log.e("AutoCapture", "ONNX segmentation returned a null result object.");
                    isAnalyzing = false;
                    return;
                }
                if (result.getMaskBitmap() == null) {
                    Log.e("AutoCapture", "ONNX segmentation returned null bitmap.");
                    isAnalyzing = false;
                    return;
                }

                // Update overlay with the mask for user feedback
                overlayView.setMaskBitmap(result.getMaskBitmap());
                overlayView.invalidate();

                // Use the confidence score from the ONNX result
                if (result.getConfidence() > DETECTION_THRESHOLD) {
                    isAnalyzing = true;
                    Toast.makeText(CameraActivity.this, "Leaf detected! Capturing image...", Toast.LENGTH_SHORT).show();
                    takeHighResPicture();
                } else {
                    isAnalyzing = false;
                }
            });
        }).start();
    }

    private void takeHighResPicture() {
        if (imageCapture == null) {
            return;
        }

        File photoFile = new File(outputDirectory, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".jpg");

        ImageCapture.OutputFileOptions outputFileOptions =
                new ImageCapture.OutputFileOptions.Builder(photoFile).build();

        imageCapture.takePicture(
                outputFileOptions,
                ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        Uri savedUri = Uri.fromFile(photoFile);
                        handleAutoCaptureSuccess(savedUri);
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        Toast.makeText(CameraActivity.this, "Photo capture failed: " + exception.getMessage(), Toast.LENGTH_SHORT).show();
                        exception.printStackTrace();
                        isAnalyzing = false;
                    }
                }
        );
    }

    private void handleAutoCaptureSuccess(Uri imageUri) {
        try {
            Bitmap highResBmp = ImageUtils.decodeBitmapFromUri(this, imageUri);
            Toast.makeText(this, "Processing image, please wait...", Toast.LENGTH_SHORT).show();

            // Segment the HIGH-RESolution image with ONNX
            ONNXHelper.SegResult finalResult = onnxHelper.segmentLeaf(highResBmp);

            // Validation logic
            if (finalResult != null && finalResult.getMaskBitmap() != null) {
                Log.d("AutoCapture", "ONNX Segmentation successful on captured image.");
                Toast.makeText(this, "Segmentation successful!", Toast.LENGTH_SHORT).show();

                // Pass to the next activity
                Intent resultIntent = new Intent(this, SegmentationResultActivity.class);
                SegmentationResultHolder.result = finalResult;
                resultIntent.setData(imageUri);
                startActivity(resultIntent);
                finish();
            } else {
                Log.e("AutoCapture", "Segmentation failed on captured image.");
                Toast.makeText(this, "Segmentation failed", Toast.LENGTH_SHORT).show();
                isAnalyzing = false;
            }
        } catch (Exception e) {
            Toast.makeText(this, "Failed to process image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            e.printStackTrace();
            isAnalyzing = false;
        }
    }

    private File getOutputDirectory() {
        File mediaDir = new File(getExternalMediaDirs()[0], getString(R.string.app_name));
        if (!mediaDir.exists() && !mediaDir.mkdirs()) {
            mediaDir = getFilesDir();
        }
        return mediaDir;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (analysisExecutor != null) {
            analysisExecutor.shutdown();
        }
        if (onnxHelper != null) {
            onnxHelper.close();
        }
    }
}