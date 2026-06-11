// OverlayView.java
package app.ij.mlwithtensorflowlite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;

public class OverlayView extends View {
    private Bitmap maskBitmap;

    public OverlayView(Context context) {
        super(context);
    }

    public OverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setMaskBitmap(Bitmap maskBitmap) {
        this.maskBitmap = maskBitmap;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (maskBitmap != null) {
            canvas.drawBitmap(maskBitmap, null, getRect(), null);
        }
    }

    private android.graphics.Rect getRect() {
        return new android.graphics.Rect(0, 0, getWidth(), getHeight());
    }
}