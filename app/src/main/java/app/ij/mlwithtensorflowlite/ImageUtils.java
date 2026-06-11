package app.ij.mlwithtensorflowlite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.IOException;
import java.io.InputStream;

public class ImageUtils {
    public static Bitmap decodeBitmapFromUri(Context ctx, Uri uri, int reqWidth, int reqHeight) throws Exception {
        InputStream is = null;
        try {
            // First, get the dimensions of the bitmap without loading it into memory
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            is = ctx.getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(is, null, options);
            is.close();

            // Calculate inSampleSize
            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight);

            // Decode bitmap with inSampleSize set
            options.inJustDecodeBounds = false;
            is = ctx.getContentResolver().openInputStream(uri);
            Bitmap bitmap = BitmapFactory.decodeStream(is, null, options);
            is.close();

            // Then, get EXIF orientation and apply rotation
            is = ctx.getContentResolver().openInputStream(uri);
            ExifInterface exif = new ExifInterface(is);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

            // Determine the rotation angle
            int rotationAngle = 0;
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    rotationAngle = 90;
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    rotationAngle = 180;
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    rotationAngle = 270;
                    break;
                default:
                    break;
            }

            // Apply rotation if needed
            if (rotationAngle != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(rotationAngle);
                bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            }

            // Scale to the exact required size for the model
            bitmap = Bitmap.createScaledBitmap(bitmap, reqWidth, reqHeight, true);

            return bitmap;
        } finally {
            if (is != null) {
                try {
                    is.close();
                } catch (IOException e) {
                    // Ignore
                }
            }
        }
    }

    public static int calculateInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        // Raw height and width of image
        final int height = options.outHeight;
        final int width = options.outWidth;
        int inSampleSize = 1;

        if (height > reqHeight || width > reqWidth) {
            final int halfHeight = height / 2;
            final int halfWidth = width / 2;

            // Calculate the largest inSampleSize value that is a power of 2 and keeps both
            // height and width larger than the requested height and width.
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }

        return inSampleSize;
    }

    // Keep the original method for backward compatibility
    public static Bitmap decodeBitmapFromUri(Context ctx, Uri uri) throws Exception {
        return decodeBitmapFromUri(ctx, uri, 224, 224); // Default to 224x224 for model input
    }

    // Additional utility method for direct bitmap processing
    public static Bitmap prepareImageForModel(Bitmap originalBitmap, int reqWidth, int reqHeight) {
        // Handle rotation if needed (you might need EXIF data from original source)
        Bitmap rotatedBitmap = originalBitmap;

        // Scale to the required size
        return Bitmap.createScaledBitmap(rotatedBitmap, reqWidth, reqHeight, true);
    }

    // Utility method to convert bitmap to float array for model input
    public static float[] bitmapToFloatArray(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        float[] floatValues = new float[width * height * 3];

        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);

        int pixel = 0;
        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                final int val = pixels[pixel++];
                // Extract RGB values and normalize to [0, 1]
                floatValues[i * width * 3 + j * 3 + 0] = ((val >> 16) & 0xFF) / 255.0f; // R
                floatValues[i * width * 3 + j * 3 + 1] = ((val >> 8) & 0xFF) / 255.0f;  // G
                floatValues[i * width * 3 + j * 3 + 2] = (val & 0xFF) / 255.0f;         // B
            }
        }

        return floatValues;
    }
}