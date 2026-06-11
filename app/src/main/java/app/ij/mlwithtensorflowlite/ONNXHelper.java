package app.ij.mlwithtensorflowlite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.OnnxTensor;
import androidx.annotation.NonNull;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Collections;

public class ONNXHelper {
    private OrtSession session;
    private final OrtEnvironment env;
    private static final int INPUT_SIZE = 256;
    private static final float THRESHOLD = 0.25f;

    public static class SegResult implements SegmentationResult {
        public Bitmap maskBitmap;
        public float confidence;

        @Override
        public Bitmap getMaskBitmap() { return maskBitmap; }

        @Override
        public float getConfidence() { return confidence; }
    }

    public ONNXHelper(@NonNull Context context, @NonNull String modelName) throws Exception {
        env = OrtEnvironment.getEnvironment();
        // Load model from assets
        byte[] modelData = loadModelFromAssets(context, modelName);
        if (modelData == null) {
            throw new IOException("Failed to load model from assets");
        }
        session = env.createSession(modelData);
    }

    private byte[] loadModelFromAssets(@NonNull Context context, @NonNull String modelName) throws IOException {
        try (InputStream is = context.getAssets().open(modelName)) {
            int size = is.available();
            byte[] buffer = new byte[size];
            int bytesRead = is.read(buffer);
            if (bytesRead != size) {
                throw new IOException("Failed to read complete model file");
            }
            return buffer;
        }
    }

    public SegResult segmentLeaf(@NonNull Bitmap src) {
        SegResult result = new SegResult();

        try {
            // Preprocess image
            Bitmap resized = Bitmap.createScaledBitmap(src, INPUT_SIZE, INPUT_SIZE, true);
            float[][][][] inputArray = preprocessImage(resized);

            // Create input tensor
            OnnxTensor inputTensor = OnnxTensor.createTensor(env, inputArray);

            // Run inference
            OrtSession.Result outputs = session.run(Collections.singletonMap("input", inputTensor));

            // Get output - handle Optional properly
            OnnxTensor outputTensor = (OnnxTensor) outputs.get("output").orElseThrow(
                    () -> new RuntimeException("Output tensor not found")
            );
            float[][][][] output = (float[][][][]) outputTensor.getValue();

            // Post-process results
            result.maskBitmap = createMaskBitmap(output[0][0]); // [1][1][256][256] -> [256][256]
            result.confidence = calculateConfidence(output[0][0]);

        } catch (Exception e) {
            e.printStackTrace();
            // Return empty result on error
            result.maskBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888);
            result.confidence = 0.0f;
        }

        return result;
    }

    private float[][][][] preprocessImage(@NonNull Bitmap bitmap) {
        float[][][][] input = new float[1][3][INPUT_SIZE][INPUT_SIZE]; // NCHW format

        int[] pixels = new int[INPUT_SIZE * INPUT_SIZE];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        for (int y = 0; y < INPUT_SIZE; y++) {
            for (int x = 0; x < INPUT_SIZE; x++) {
                int pixel = pixels[y * INPUT_SIZE + x];
                // Convert RGB to float and normalize (0-1)
                input[0][0][y][x] = ((pixel >> 16) & 0xFF) / 255.0f; // R
                input[0][1][y][x] = ((pixel >> 8) & 0xFF) / 255.0f;  // G
                input[0][2][y][x] = (pixel & 0xFF) / 255.0f;         // B
            }
        }
        return input;
    }

    private Bitmap createMaskBitmap(@NonNull float[][] mask) {
        Bitmap maskBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888);

        for (int y = 0; y < INPUT_SIZE; y++) {
            for (int x = 0; x < INPUT_SIZE; x++) {
                if (mask[y][x] > THRESHOLD) {
                    maskBitmap.setPixel(x, y, Color.argb(180, 0, 255, 0)); // Green
                } else {
                    maskBitmap.setPixel(x, y, Color.argb(180, 255, 0, 0)); // Red
                }
            }
        }
        return maskBitmap;
    }

    private float calculateConfidence(@NonNull float[][] mask) {
        int positive = 0;
        for (int y = 0; y < INPUT_SIZE; y++) {
            for (int x = 0; x < INPUT_SIZE; x++) {
                if (mask[y][x] > THRESHOLD) {
                    positive++;
                }
            }
        }
        return (float) positive / (INPUT_SIZE * INPUT_SIZE);
    }

    public void close() {
        try {
            if (session != null) {
                session.close();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}