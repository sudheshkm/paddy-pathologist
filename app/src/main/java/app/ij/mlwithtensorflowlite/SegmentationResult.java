package app.ij.mlwithtensorflowlite;

import android.graphics.Bitmap;

public interface SegmentationResult {
    Bitmap getMaskBitmap();
    float getConfidence();
}